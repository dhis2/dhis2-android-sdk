/*
 *  Copyright (c) 2004-2024, University of Oslo
 *  All rights reserved.
 *
 *  Redistribution and use in source and binary forms, with or without
 *  modification, are permitted provided that the following conditions are met:
 *  Redistributions of source code must retain the above copyright notice, this
 *  list of conditions and the following disclaimer.
 *
 *  Redistributions in binary form must reproduce the above copyright notice,
 *  this list of conditions and the following disclaimer in the documentation
 *  and/or other materials provided with the distribution.
 *  Neither the name of the HISP project nor the names of its contributors may
 *  be used to endorse or promote products derived from this software without
 *  specific prior written permission.
 *
 *  THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND
 *  ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED
 *  WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
 *  DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT OWNER OR CONTRIBUTORS BE LIABLE FOR
 *  ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES
 *  (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES;
 *  LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON
 *  ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
 *  (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS
 *  SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */

package org.hisp.dhis.android.core.arch.api.internal

import io.ktor.client.call.HttpClientCall
import io.ktor.client.plugins.api.Send
import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.takeFrom
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpHeaders
import io.ktor.http.URLBuilder
import io.ktor.http.isSecure
import io.ktor.http.takeFrom
import org.hisp.dhis.android.core.arch.api.HttpServiceClient.Companion.IS_ABSOLUTE_URL_ATTRIBUTE_KEY

internal object ServerURLVersionRedirectionPlugin {
    private const val MAX_REDIRECTS = 20
    private var redirects = 0

    val instance = createClientPlugin(name = "ServerURLVersionRedirectionPlugin") {
        on(Send) { request ->
            var call = proceed(request)

            while (call.response.status.isRedirection() && redirects <= MAX_REDIRECTS && !isHttpsDowngrade(call)) {
                redirects++
                if (isInternal(request)) {
                    updateServerUrl(call.response)
                }
                call = buildRedirectRequest(this, call)
            }
            redirects = 0
            call
        }
    }

    private fun isInternal(request: HttpRequestBuilder): Boolean {
        return !request.attributes.contains(IS_ABSOLUTE_URL_ATTRIBUTE_KEY)
    }

    /**
     * A redirection from https to http is not followed, and the redirection response is returned instead.
     */
    private fun isHttpsDowngrade(call: HttpClientCall): Boolean {
        val location = call.response.headers[HttpHeaders.Location] ?: return false
        val target = URLBuilder(call.request.url).takeFrom(location)
        return call.request.url.protocol.isSecure() && !target.protocol.isSecure()
    }

    private fun updateServerUrl(response: HttpResponse) {
        val location = response.headers[HttpHeaders.Location]
        location?.let {
            ServerURLWrapper.setServerUrl(it)
        }
    }

    private suspend fun buildRedirectRequest(sender: Send.Sender, call: HttpClientCall): HttpClientCall {
        val redirectRequest = HttpRequestBuilder().apply {
            takeFrom(call.request)
        }
        val originalUrlBuilder = redirectRequest.url
        originalUrlBuilder.parameters.clear()
        originalUrlBuilder.takeFrom(call.response.headers[HttpHeaders.Location]!!)
        return sender.proceed(redirectRequest)
    }
}
