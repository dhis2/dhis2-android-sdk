/*
 *  Copyright (c) 2004-2023, University of Oslo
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
package org.hisp.dhis.android.core.sms.data.smsrepository.internal

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.telephony.SmsManager
import androidx.core.content.ContextCompat
import com.google.common.truth.Truth.assertThat
import io.reactivex.plugins.RxJavaPlugins
import io.reactivex.schedulers.Schedulers
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4
import org.mockito.Answers
import org.mockito.MockedConstruction
import org.mockito.MockedStatic
import org.mockito.Mockito.mockConstruction
import org.mockito.Mockito.mockStatic
import org.mockito.Mockito.withSettings
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.eq
import org.mockito.kotlin.isNull
import org.mockito.kotlin.mock
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

@RunWith(JUnit4::class)
class SmsRepositoryImplShould {

    private val packageName = "org.hisp.dhis.test"
    private val number = "+34600000000"

    private val context: Context = mock()
    private val smsManager: SmsManager = mock()
    private val pendingIntent: PendingIntent = mock()

    private lateinit var intents: MockedConstruction<Intent>
    private lateinit var pendingIntentStatic: MockedStatic<PendingIntent>
    private lateinit var smsManagerStatic: MockedStatic<SmsManager>
    private lateinit var contextCompatStatic: MockedStatic<ContextCompat>

    @Before
    fun setUp() {
        whenever(context.packageName).thenReturn(packageName)

        // Static and construction mocks only apply to the current thread
        RxJavaPlugins.setNewThreadSchedulerHandler { Schedulers.trampoline() }

        intents = mockConstruction(Intent::class.java, withSettings().defaultAnswer(Answers.RETURNS_SELF))
        contextCompatStatic = mockStatic(ContextCompat::class.java)
        smsManagerStatic = mockStatic(SmsManager::class.java)
        smsManagerStatic.`when`<SmsManager> { SmsManager.getDefault() }.thenReturn(smsManager)
        pendingIntentStatic = mockStatic(PendingIntent::class.java)
        pendingIntentStatic.`when`<PendingIntent> {
            PendingIntent.getBroadcast(any(), any(), any(), any())
        }.thenReturn(pendingIntent)
    }

    @After
    fun tearDown() {
        pendingIntentStatic.close()
        smsManagerStatic.close()
        contextCompatStatic.close()
        intents.close()
        RxJavaPlugins.reset()
    }

    @Test
    fun address_sent_intent_to_own_package_in_single_part_message() {
        sendSms(listOf("part"))

        assertSentIntentsAreExplicit(1)
    }

    @Test
    fun address_sent_intent_to_own_package_in_every_part_of_multipart_message() {
        sendSms(listOf("part1", "part2", "part3"))

        assertSentIntentsAreExplicit(3)
    }

    private fun sendSms(parts: List<String>) {
        // With no timeout, it finishes right after handing the message over to the OS
        SmsRepositoryImpl(context).sendSms(number, parts, 0).test()

        verify(smsManager).sendMultipartTextMessage(
            eq(number),
            isNull(),
            eq(ArrayList(parts)),
            eq(ArrayList(parts.map { pendingIntent })),
            isNull(),
        )
    }

    private fun assertSentIntentsAreExplicit(expectedParts: Int) {
        val intentCaptor = argumentCaptor<Intent>()
        pendingIntentStatic.verify(
            {
                PendingIntent.getBroadcast(
                    eq(context),
                    any(),
                    intentCaptor.capture(),
                    eq(PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE),
                )
            },
            times(expectedParts),
        )

        assertThat(intentCaptor.allValues).hasSize(expectedParts)
        assertThat(intentCaptor.allValues).containsExactlyElementsIn(intents.constructed())
        intentCaptor.allValues.forEach { verify(it).setPackage(packageName) }
    }
}
