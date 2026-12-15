/*
 *  Copyright (c) 2004-2026, University of Oslo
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

import com.google.common.truth.Truth.assertThat
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.get
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4

@RunWith(JUnit4::class)
class ServerURLVersionRedirectionPluginShould {

    @Before
    fun setUp() {
        ServerURLWrapper.setServerUrl(SERVER_URL)
    }

    @Test
    fun not_follow_redirection_from_https_to_http() = runTest {
        val engine = redirectingEngine("http://server.org/api/me")

        val response = client(engine).get(ORIGIN)

        assertThat(response.status).isEqualTo(HttpStatusCode.Found)
        assertThat(engine.requestHistory).hasSize(1)
        assertThat(ServerURLWrapper.serverUrl).isEqualTo(SERVER_URL)
    }

    @Test
    fun follow_redirection_from_https_to_https() = runTest {
        val engine = redirectingEngine("https://other.org/api/me")

        val response = client(engine).get(ORIGIN)

        assertThat(response.status).isEqualTo(HttpStatusCode.OK)
        assertThat(engine.requestHistory.last().url.toString()).isEqualTo("https://other.org/api/me")
        assertThat(ServerURLWrapper.serverUrl).isEqualTo("https://other.org")
    }

    @Test
    fun follow_relative_redirection_from_https() = runTest {
        val engine = redirectingEngine("/dhis/api/me")

        val response = client(engine).get(ORIGIN)

        assertThat(response.status).isEqualTo(HttpStatusCode.OK)
        assertThat(engine.requestHistory.last().url.toString()).isEqualTo("https://server.org/dhis/api/me")
    }

    private fun client(engine: MockEngine) = HttpClient(engine) {
        followRedirects = false
        install(ServerURLVersionRedirectionPlugin.instance)
    }

    private fun redirectingEngine(location: String) = MockEngine { request ->
        if (request.url.toString() == ORIGIN) {
            respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, location))
        } else {
            respond("", HttpStatusCode.OK)
        }
    }

    private companion object {
        const val SERVER_URL = "https://server.org"
        const val ORIGIN = "$SERVER_URL/api/me"
    }
}
