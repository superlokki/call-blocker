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
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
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
    private val testDispatcher = StandardTestDispatcher()

    private lateinit var viewModel: MainViewModel

    private fun advanceViewModel() {
        testDispatcher.scheduler.advanceUntilIdle()
    }

    private suspend fun expectError(action: () -> Unit) {
        viewModel.errorEvent.test {
            action()
            advanceViewModel()
            assertEquals("Error", awaitItem())
        }
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)

        mockkObject(AppDatabase.Companion)
        mockkObject(CallLogHelper)
        every { AppDatabase.getInstance(any()) } returns database
        every { database.blockedCallDao() } returns dao
        every { CallLogHelper.hasCallLogPermissions(any()) } returns true
        every { CallLogHelper.deleteNumbers(any(), any()) } returns 0

        mockkConstructor(SettingsRepository::class)
        every {
            anyConstructed<SettingsRepository>().screeningSettings
        } returns flowOf(ScreeningSettings())
        every { anyConstructed<SettingsRepository>().onboardingCompleted } returns flowOf(false)

        every { dao.getAll() } returns flowOf(emptyList())
        every { dao.getCount() } returns flowOf(0)
        coEvery { dao.getAllNumbers() } returns emptyList()
        coEvery { dao.deleteOlderThan(any()) } returns Unit

        every { application.getString(any<Int>()) } returns "Error"

        viewModel = MainViewModel(application, testDispatcher)
        advanceViewModel()
    }

    @After
    fun tearDown() {
        advanceViewModel()
        Dispatchers.resetMain()
        unmockkAll()
    }

    // --- StateFlow exposure ---

    @Test
    fun `screeningSettings reflects default values`(): Unit = runTest {
        viewModel.screeningSettings.test {
            val settings = awaitItem()
            assertTrue(settings.isBlockingEnabled)
            assertEquals(BlockingAction.NOTIFY, settings.blockingMode)
            assertFalse(settings.allowVerifiedCalls)
        }
    }

    @Test
    fun `blockedCount reflects dao value`(): Unit = runTest {
        viewModel.blockedCount.test {
            assertEquals(0, awaitItem())
        }
    }

    @Test
    fun `blockedCalls reflects dao value`(): Unit = runTest {
        viewModel.blockedCalls.test {
            assertEquals(emptyList<BlockedCall>(), awaitItem())
        }
    }

    @Test
    fun `onboardingCompleted reflects settings value`(): Unit = runTest {
        viewModel.onboardingCompleted.test {
            assertEquals(false, awaitItem())
        }
    }

    // --- Actions ---

    @Test
    fun `setBlockingEnabled calls settings`(): Unit = runTest {
        coEvery { anyConstructed<SettingsRepository>().setBlockingEnabled(any()) } returns Unit

        viewModel.setBlockingEnabled(false)
        advanceViewModel()

        coVerify { anyConstructed<SettingsRepository>().setBlockingEnabled(false) }
    }

    @Test
    fun `setBlockingMode calls settings`(): Unit = runTest {
        coEvery { anyConstructed<SettingsRepository>().setBlockingMode(any()) } returns Unit

        viewModel.setBlockingMode(BlockingAction.SILENT)
        advanceViewModel()

        coVerify { anyConstructed<SettingsRepository>().setBlockingMode(BlockingAction.SILENT) }
    }

    @Test
    fun `setAllowVerifiedCalls calls settings`(): Unit = runTest {
        coEvery { anyConstructed<SettingsRepository>().setAllowVerifiedCalls(any()) } returns Unit

        viewModel.setAllowVerifiedCalls(true)
        advanceViewModel()

        coVerify { anyConstructed<SettingsRepository>().setAllowVerifiedCalls(true) }
    }

    @Test
    fun `completeOnboarding calls settings`(): Unit = runTest {
        coEvery { anyConstructed<SettingsRepository>().setOnboardingCompleted() } returns Unit

        viewModel.completeOnboarding()
        advanceViewModel()

        coVerify { anyConstructed<SettingsRepository>().setOnboardingCompleted() }
    }

    @Test
    fun `clearHistory calls dao deleteAll`(): Unit = runTest {
        coEvery { dao.deleteAll() } returns Unit

        viewModel.clearHistory()
        advanceViewModel()

        coVerify { dao.deleteAll() }
    }

    @Test
    fun `clearHistory fetches numbers and requests system call log cleanup`(): Unit = runTest {
        val numbers = listOf("+33600000001", "+33600000002")
        coEvery { dao.getAllNumbers() } returns numbers
        coEvery { dao.deleteAll() } returns Unit

        viewModel.clearHistory()
        advanceViewModel()

        coVerify(ordering = io.mockk.Ordering.ORDERED) {
            dao.getAllNumbers()
            dao.deleteAll()
        }
        io.mockk.verify { CallLogHelper.deleteNumbers(any(), numbers) }
    }

    @Test
    fun `clearHistory keeps app history when call log permissions are missing`(): Unit = runTest {
        val numbers = listOf("+33600000001")
        coEvery { dao.getAllNumbers() } returns numbers
        every { CallLogHelper.hasCallLogPermissions(any()) } returns false

        expectError { viewModel.clearHistory() }

        coVerify(exactly = 0) { dao.deleteAll() }
        verify(exactly = 0) { CallLogHelper.deleteNumbers(any(), any()) }
    }

    // --- Error propagation ---

    @Test
    fun `setBlockingEnabled emits error on failure`(): Unit = runTest {
        coEvery {
            anyConstructed<SettingsRepository>().setBlockingEnabled(any())
        } throws RuntimeException("fail")

        expectError { viewModel.setBlockingEnabled(true) }
    }

    @Test
    fun `setBlockingMode emits error on failure`(): Unit = runTest {
        coEvery {
            anyConstructed<SettingsRepository>().setBlockingMode(any())
        } throws RuntimeException("fail")

        expectError { viewModel.setBlockingMode(BlockingAction.SILENT) }
    }

    @Test
    fun `setAllowVerifiedCalls emits error on failure`(): Unit = runTest {
        coEvery {
            anyConstructed<SettingsRepository>().setAllowVerifiedCalls(any())
        } throws RuntimeException("fail")

        expectError { viewModel.setAllowVerifiedCalls(true) }
    }

    @Test
    fun `clearHistory emits error when deleteAll fails after init succeeded`(): Unit = runTest {
        coEvery { dao.deleteAll() } throws RuntimeException("DB error")

        expectError { viewModel.clearHistory() }
    }

    // --- Init cleanup ---

    @Test
    fun `init cleans up entries older than 90 days`(): Unit = runTest {
        coVerify { dao.deleteOlderThan(any()) }
    }
}
