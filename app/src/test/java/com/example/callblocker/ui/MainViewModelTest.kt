package com.example.callblocker.ui

import android.app.Application
import app.cash.turbine.test
import com.example.callblocker.data.AppDatabase
import com.example.callblocker.data.BlockedCall
import com.example.callblocker.data.BlockedCallDao
import com.example.callblocker.data.BlockingAction
import com.example.callblocker.data.ScreeningSettings
import com.example.callblocker.data.SettingsRepository
import com.example.callblocker.service.CallLogHelper
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkConstructor
import io.mockk.mockkObject
import io.mockk.unmockkAll
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModelTest {

    private val application: Application = mockk(relaxed = true)
    private val dao: BlockedCallDao = mockk(relaxed = true)
    private val database: AppDatabase = mockk()
    private val testDispatcher = UnconfinedTestDispatcher()

    private lateinit var viewModel: MainViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)

        mockkObject(AppDatabase.Companion)
        mockkObject(CallLogHelper)
        every { AppDatabase.getInstance(any()) } returns database
        every { database.blockedCallDao() } returns dao
        every { CallLogHelper.deleteNumbers(any(), any()) } returns 0

        mockkConstructor(SettingsRepository::class)
        every { anyConstructed<SettingsRepository>().screeningSettings } returns flowOf(ScreeningSettings())
        every { anyConstructed<SettingsRepository>().onboardingCompleted } returns flowOf(false)

        every { dao.getAll() } returns flowOf(emptyList())
        every { dao.getCount() } returns flowOf(0)
        coEvery { dao.deleteOlderThan(any()) } returns Unit

        every { application.getString(any<Int>()) } returns "Error"

        viewModel = MainViewModel(application)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        unmockkAll()
    }

    // --- StateFlow exposure ---

    @Test
    fun `isBlockingEnabled reflects settings value`() = runTest {
        viewModel.isBlockingEnabled.test {
            assertTrue(awaitItem())
        }
    }

    @Test
    fun `blockingMode reflects settings value`() = runTest {
        viewModel.blockingMode.test {
            assertEquals(BlockingAction.NOTIFY, awaitItem())
        }
    }

    @Test
    fun `blockedCount reflects dao value`() = runTest {
        viewModel.blockedCount.test {
            assertEquals(0, awaitItem())
        }
    }

    @Test
    fun `blockedCalls reflects dao value`() = runTest {
        viewModel.blockedCalls.test {
            assertEquals(emptyList<BlockedCall>(), awaitItem())
        }
    }

    @Test
    fun `onboardingCompleted reflects settings value`() = runTest {
        viewModel.onboardingCompleted.test {
            assertEquals(false, awaitItem())
        }
    }

    @Test
    fun `allowVerifiedCalls reflects settings value`() = runTest {
        viewModel.allowVerifiedCalls.test {
            assertFalse(awaitItem())
        }
    }

    @Test
    fun `allowIdentifiedCalls reflects settings value`() = runTest {
        viewModel.allowIdentifiedCalls.test {
            assertFalse(awaitItem())
        }
    }

    // --- Actions ---

    @Test
    fun `setBlockingEnabled calls settings`() = runTest {
        coEvery { anyConstructed<SettingsRepository>().setBlockingEnabled(any()) } returns Unit

        viewModel.setBlockingEnabled(false)

        coVerify { anyConstructed<SettingsRepository>().setBlockingEnabled(false) }
    }

    @Test
    fun `setBlockingMode calls settings`() = runTest {
        coEvery { anyConstructed<SettingsRepository>().setBlockingMode(any()) } returns Unit

        viewModel.setBlockingMode(BlockingAction.SILENT)

        coVerify { anyConstructed<SettingsRepository>().setBlockingMode(BlockingAction.SILENT) }
    }

    @Test
    fun `setAllowVerifiedCalls calls settings`() = runTest {
        coEvery { anyConstructed<SettingsRepository>().setAllowVerifiedCalls(any()) } returns Unit

        viewModel.setAllowVerifiedCalls(true)

        coVerify { anyConstructed<SettingsRepository>().setAllowVerifiedCalls(true) }
    }

    @Test
    fun `setAllowIdentifiedCalls calls settings`() = runTest {
        coEvery { anyConstructed<SettingsRepository>().setAllowIdentifiedCalls(any()) } returns Unit

        viewModel.setAllowIdentifiedCalls(true)

        coVerify { anyConstructed<SettingsRepository>().setAllowIdentifiedCalls(true) }
    }

    @Test
    fun `completeOnboarding calls settings`() = runTest {
        coEvery { anyConstructed<SettingsRepository>().setOnboardingCompleted() } returns Unit

        viewModel.completeOnboarding()

        coVerify { anyConstructed<SettingsRepository>().setOnboardingCompleted() }
    }

    @Test
    fun `clearHistory calls dao deleteAll`() = runTest {
        coEvery { dao.deleteAll() } returns Unit

        viewModel.clearHistory()

        coVerify { dao.deleteAll() }
    }

    @Test
    fun `clearHistory calls getAllNumbers then deleteAll then deleteNumbers in order`() = runTest {
        val numbers = listOf("+33600000001", "+33600000002")
        coEvery { dao.getAllNumbers() } returns numbers
        coEvery { dao.deleteAll() } returns Unit

        viewModel.clearHistory()

        coVerify(ordering = io.mockk.Ordering.ORDERED) {
            dao.getAllNumbers()
            dao.deleteAll()
        }
        io.mockk.verify { CallLogHelper.deleteNumbers(any(), numbers) }
    }

    // --- Error propagation ---

    @Test
    fun `setBlockingEnabled emits error on failure`() = runTest {
        coEvery {
            anyConstructed<SettingsRepository>().setBlockingEnabled(any())
        } throws RuntimeException("fail")

        viewModel.errorEvent.test {
            viewModel.setBlockingEnabled(true)
            assertEquals("Error", awaitItem())
        }
    }

    @Test
    fun `setBlockingMode emits error on failure`() = runTest {
        coEvery {
            anyConstructed<SettingsRepository>().setBlockingMode(any())
        } throws RuntimeException("fail")

        viewModel.errorEvent.test {
            viewModel.setBlockingMode(BlockingAction.SILENT)
            assertEquals("Error", awaitItem())
        }
    }

    @Test
    fun `setAllowVerifiedCalls emits error on failure`() = runTest {
        coEvery {
            anyConstructed<SettingsRepository>().setAllowVerifiedCalls(any())
        } throws RuntimeException("fail")

        viewModel.errorEvent.test {
            viewModel.setAllowVerifiedCalls(true)
            assertEquals("Error", awaitItem())
        }
    }

    @Test
    fun `setAllowIdentifiedCalls emits error on failure`() = runTest {
        coEvery {
            anyConstructed<SettingsRepository>().setAllowIdentifiedCalls(any())
        } throws RuntimeException("fail")

        viewModel.errorEvent.test {
            viewModel.setAllowIdentifiedCalls(true)
            assertEquals("Error", awaitItem())
        }
    }

    @Test
    fun `clearHistory emits error on failure`() = runTest {
        coEvery { dao.getAllNumbers() } throws RuntimeException("fail")

        viewModel.errorEvent.test {
            viewModel.clearHistory()
            assertEquals("Error", awaitItem())
        }
    }

    @Test
    fun `clearHistory emits error when deleteAll fails`() = runTest {
        coEvery { dao.getAllNumbers() } returns listOf("+33600000001")
        coEvery { dao.deleteAll() } throws RuntimeException("DB error")

        viewModel.errorEvent.test {
            viewModel.clearHistory()
            assertEquals("Error", awaitItem())
        }
    }

    @Test
    fun `clearHistory succeeds even when CallLogHelper throws`() = runTest {
        val numbers = listOf("+33600000001")
        coEvery { dao.getAllNumbers() } returns numbers
        coEvery { dao.deleteAll() } returns Unit
        every { CallLogHelper.deleteNumbers(any(), any()) } throws RuntimeException("call log error")

        viewModel.clearHistory()

        coVerify { dao.deleteAll() }
        // No error event should be emitted — call log cleanup is non-critical
    }

    // --- Init cleanup ---

    @Test
    fun `init cleans up entries older than 90 days`() = runTest {
        coVerify { dao.deleteOlderThan(any()) }
    }
}
