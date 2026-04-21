package com.example.callblocker.ui

import android.app.Application
import app.cash.turbine.test
import com.example.callblocker.data.AppDatabase
import com.example.callblocker.data.BlockedCall
import com.example.callblocker.data.BlockedCallDao
import com.example.callblocker.data.BlockingAction
import com.example.callblocker.data.ScreeningSettings
import com.example.callblocker.data.SettingsRepository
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

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)

        mockkObject(AppDatabase.Companion)
        every { AppDatabase.getInstance(any()) } returns database
        every { database.blockedCallDao() } returns dao

        mockkConstructor(SettingsRepository::class)
        every { anyConstructed<SettingsRepository>().screeningSettings } returns flowOf(ScreeningSettings())
        every { anyConstructed<SettingsRepository>().onboardingCompleted } returns flowOf(false)

        every { dao.getAll() } returns flowOf(emptyList())
        every { dao.getCount() } returns flowOf(0)
        coEvery { dao.deleteOlderThan(any()) } returns Unit

        every { application.getString(any<Int>()) } returns "Error"

        viewModel = MainViewModel(application)
        testDispatcher.scheduler.advanceUntilIdle()
    }

    @After
    fun tearDown() {
        testDispatcher.scheduler.advanceUntilIdle()
        Dispatchers.resetMain()
        unmockkAll()
    }

    // --- StateFlow exposure ---

    @Test
    fun `screeningSettings reflects default values`() = runTest {
        viewModel.screeningSettings.test {
            val settings = awaitItem()
            assertTrue(settings.isBlockingEnabled)
            assertEquals(BlockingAction.NOTIFY, settings.blockingMode)
            assertFalse(settings.allowVerifiedCalls)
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

    // --- Actions ---

    @Test
    fun `setBlockingEnabled calls settings`() = runTest {
        coEvery { anyConstructed<SettingsRepository>().setBlockingEnabled(any()) } returns Unit

        viewModel.setBlockingEnabled(false)
        testDispatcher.scheduler.advanceUntilIdle()

        coVerify { anyConstructed<SettingsRepository>().setBlockingEnabled(false) }
    }

    @Test
    fun `setBlockingMode calls settings`() = runTest {
        coEvery { anyConstructed<SettingsRepository>().setBlockingMode(any()) } returns Unit

        viewModel.setBlockingMode(BlockingAction.SILENT)
        testDispatcher.scheduler.advanceUntilIdle()

        coVerify { anyConstructed<SettingsRepository>().setBlockingMode(BlockingAction.SILENT) }
    }

    @Test
    fun `setAllowVerifiedCalls calls settings`() = runTest {
        coEvery { anyConstructed<SettingsRepository>().setAllowVerifiedCalls(any()) } returns Unit

        viewModel.setAllowVerifiedCalls(true)
        testDispatcher.scheduler.advanceUntilIdle()

        coVerify { anyConstructed<SettingsRepository>().setAllowVerifiedCalls(true) }
    }

    @Test
    fun `completeOnboarding calls settings`() = runTest {
        coEvery { anyConstructed<SettingsRepository>().setOnboardingCompleted() } returns Unit

        viewModel.completeOnboarding()
        testDispatcher.scheduler.advanceUntilIdle()

        coVerify { anyConstructed<SettingsRepository>().setOnboardingCompleted() }
    }

    @Test
    fun `clearHistory calls dao deleteAll`() = runTest {
        coEvery { dao.deleteAll() } returns Unit

        viewModel.clearHistory()
        testDispatcher.scheduler.advanceUntilIdle()

        coVerify { dao.deleteAll() }
    }

    // --- Error propagation ---

    @Test
    fun `setBlockingEnabled emits error on failure`() = runTest {
        coEvery {
            anyConstructed<SettingsRepository>().setBlockingEnabled(any())
        } throws RuntimeException("fail")

        viewModel.errorEvent.test {
            viewModel.setBlockingEnabled(true)
            testDispatcher.scheduler.advanceUntilIdle()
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
            testDispatcher.scheduler.advanceUntilIdle()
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
            testDispatcher.scheduler.advanceUntilIdle()
            assertEquals("Error", awaitItem())
        }
    }

    @Test
    fun `clearHistory emits error when deleteAll fails after init succeeded`() = runTest {
        coEvery { dao.deleteAll() } throws RuntimeException("DB error")

        viewModel.errorEvent.test {
            viewModel.clearHistory()
            testDispatcher.scheduler.advanceUntilIdle()
            assertEquals("Error", awaitItem())
        }
    }

    // --- Init cleanup ---

    @Test
    fun `init cleans up entries older than 90 days`() = runTest {
        coVerify { dao.deleteOlderThan(any()) }
    }
}
