/*
 *  Copyright (c) 2004-2025, University of Oslo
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

package org.hisp.dhis.android.core.category.internal

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.hisp.dhis.android.core.arch.repositories.filters.internal.BooleanFilterConnector
import org.hisp.dhis.android.core.arch.repositories.`object`.ReadOnlyOneObjectRepositoryFinalImpl
import org.hisp.dhis.android.core.category.CategoryCombo
import org.hisp.dhis.android.core.category.CategoryComboCollectionRepository
import org.hisp.dhis.android.core.category.CategoryOptionCombo
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.stub
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoMoreInteractions
import org.mockito.kotlin.whenever

class DefaultCategoryComboManagerShould {
    private val categoryComboCollectionRepository: CategoryComboCollectionRepository = mock()
    private val categoryComboRepository: ReadOnlyOneObjectRepositoryFinalImpl<CategoryCombo> = mock()
    private val filterConnector: BooleanFilterConnector<CategoryComboCollectionRepository> = mock()
    private val networkHandler: CategoryComboNetworkHandler = mock()

    private val comboUid = "defaultComboUid"
    private val optionComboUid = "defaultOptionComboUid"

    private val categoryCombo: CategoryCombo = mock()
    private val categoryOptionCombo: CategoryOptionCombo = mock()

    private lateinit var manager: DefaultCategoryComboManager

    @Before
    fun setUp() {
        whenever(categoryCombo.uid()).doReturn(comboUid)
        whenever(categoryOptionCombo.uid()).doReturn(optionComboUid)
        whenever(categoryCombo.categoryOptionCombos()).doReturn(listOf(categoryOptionCombo))
        whenever(categoryComboCollectionRepository.byIsDefault()).doReturn(filterConnector)
        whenever(filterConnector.eq(true)).doReturn(categoryComboCollectionRepository)
        whenever(categoryComboCollectionRepository.withCategoryOptionCombos())
            .doReturn(categoryComboCollectionRepository)
        whenever(categoryComboCollectionRepository.one()).doReturn(categoryComboRepository)
        categoryComboRepository.stub { onBlocking { suspendGet() } doReturn categoryCombo }

        manager = DefaultCategoryComboManager(
            categoryComboCollectionRepository,
            networkHandler,
        )
    }

    @Test
    fun return_cached_value_when_available() = runTest {
        manager.setDefaults(categoryCombo)

        val result = manager.suspendGetDefaultCategoryComboUid()

        assertThat(result).isEqualTo(comboUid)
        verify(categoryComboRepository, never()).suspendGet()
        verifyNoMoreInteractions(networkHandler)
    }

    @Test
    fun return_all_cached_values_when_available() = runTest {
        manager.setDefaults(categoryCombo)

        assertThat(manager.suspendGetDefaultCategoryComboUid()).isEqualTo(comboUid)
        assertThat(manager.suspendGetDefaultCategoryOptionComboUid()).isEqualTo(optionComboUid)

        verify(categoryComboRepository, never()).suspendGet()
        verifyNoMoreInteractions(networkHandler)
    }

    @Test
    fun query_database_when_cache_is_empty() = runTest {
        val result = manager.suspendGetDefaultCategoryComboUid()

        assertThat(result).isEqualTo(comboUid)
        verify(categoryComboRepository).suspendGet()
        verifyNoMoreInteractions(networkHandler)
    }

    /** Cold start without a metadata sync: the default comes from the database, never from the server. */
    @Test
    fun query_database_for_category_option_combo_when_cache_is_empty() = runTest {
        val result = manager.suspendGetDefaultCategoryOptionComboUid()

        assertThat(result).isEqualTo(optionComboUid)
        verify(categoryComboRepository).suspendGet()
        verifyNoMoreInteractions(networkHandler)
    }

    @Test
    fun query_database_only_once() = runTest {
        manager.suspendGetDefaultCategoryComboUid()
        manager.suspendGetDefaultCategoryOptionComboUid()

        verify(categoryComboRepository).suspendGet()
    }

    @Test
    fun return_null_when_not_in_database() = runTest {
        categoryComboRepository.stub { onBlocking { suspendGet() } doReturn null }

        assertThat(manager.suspendGetDefaultCategoryComboUid()).isNull()
        assertThat(manager.suspendGetDefaultCategoryOptionComboUid()).isNull()
        verifyNoMoreInteractions(networkHandler)
    }

    @Test
    fun fetch_defaults_makes_api_call_and_caches_result() = runTest {
        whenever(networkHandler.getDefaultCategoryCombo()).doReturn(categoryCombo)

        manager.fetchDefaults()

        assertThat(manager.suspendGetDefaultCategoryComboUid()).isEqualTo(comboUid)
        verify(networkHandler).getDefaultCategoryCombo()
        verify(categoryComboRepository, never()).suspendGet()
    }

    @Test
    fun clear_cache_clears_all_values() = runTest {
        manager.setDefaults(categoryCombo)

        assertThat(manager.suspendGetDefaultCategoryComboUid()).isEqualTo(comboUid)

        manager.clearCache()

        categoryComboRepository.stub { onBlocking { suspendGet() } doReturn null }

        assertThat(manager.suspendGetDefaultCategoryComboUid()).isNull()
        verify(categoryComboRepository).suspendGet()
    }

    @Test
    fun handle_null_category_option_combos() = runTest {
        whenever(categoryCombo.categoryOptionCombos()).doReturn(null)

        manager.setDefaults(categoryCombo)

        assertThat(manager.suspendGetDefaultCategoryComboUid()).isEqualTo(comboUid)
        assertThat(manager.suspendGetDefaultCategoryOptionComboUid()).isNull()
    }

    @Test
    fun handle_empty_category_option_combos() = runTest {
        whenever(categoryCombo.categoryOptionCombos()).doReturn(emptyList())

        manager.setDefaults(categoryCombo)

        assertThat(manager.suspendGetDefaultCategoryComboUid()).isEqualTo(comboUid)
        assertThat(manager.suspendGetDefaultCategoryOptionComboUid()).isNull()
    }
}
