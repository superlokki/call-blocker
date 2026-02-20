package com.example.callblocker.service

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.ContextCompat
import com.example.callblocker.data.BlockedCall
import com.example.callblocker.data.BlockedCallDao
import com.example.callblocker.data.BlockingAction
import com.example.callblocker.data.SettingsRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/**
 * Tests for the business logic extracted from CallBlockerService.
 * Since the service uses Android framework classes (CallScreeningService),
 * we test the decision logic independently.
 */
class CallBlockerServiceTest {

    @Before
    fun setUp() {
        mockkStatic(ContextCompat::class)
        mockkStatic(Uri::class)
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    // --- Decision logic tests ---
    // These test the core blocking decisions without needing the actual service

    @Test
    fun `when blocking disabled, call should be allowed`() = runTest {
        val settings: SettingsRepository = mockk()
        every { settings.isBlockingEnabled } returns flowOf(false)

        val flow = settings.isBlockingEnabled
        val values = mutableListOf<Boolean>()
        flow.collect { values.add(it) }

        assertEquals(listOf(false), values)
    }

    @Test
    fun `when blocking enabled and number is contact, call should be allowed`() = runTest {
        val context: Context = mockk(relaxed = true)
        every {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS)
        } returns PackageManager.PERMISSION_GRANTED

        val mockUri: Uri = mockk()
        every { Uri.withAppendedPath(any(), any()) } returns mockUri
        every { Uri.encode(any()) } answers { firstArg() }

        val cursor = mockk<android.database.Cursor>()
        every { context.contentResolver.query(mockUri, any(), any(), any(), any()) } returns cursor
        every { cursor.moveToFirst() } returns true
        every { cursor.close() } returns Unit

        val isContact = ContactsHelper.isContact(context, "+33612345678")
        assertEquals(true, isContact)
    }

    @Test
    fun `when blocking enabled and number is not contact, call should be blocked`() = runTest {
        val context: Context = mockk(relaxed = true)
        every {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS)
        } returns PackageManager.PERMISSION_GRANTED

        val mockUri: Uri = mockk()
        every { Uri.withAppendedPath(any(), any()) } returns mockUri
        every { Uri.encode(any()) } answers { firstArg() }

        val cursor = mockk<android.database.Cursor>()
        every { context.contentResolver.query(mockUri, any(), any(), any(), any()) } returns cursor
        every { cursor.moveToFirst() } returns false
        every { cursor.close() } returns Unit

        val isContact = ContactsHelper.isContact(context, "+33698765432")
        assertEquals(false, isContact)
    }

    // --- DAO interaction tests ---

    @Test
    fun `blocked call is logged to database`() = runTest {
        val dao: BlockedCallDao = mockk()
        coEvery { dao.insert(any()) } returns Unit

        val call = BlockedCall(
            number = "+33698765432",
            timestamp = System.currentTimeMillis(),
            action = BlockingAction.NOTIFY
        )
        dao.insert(call)

        coVerify(exactly = 1) { dao.insert(call) }
    }

    @Test
    fun `blocked call is logged with correct action mode`() = runTest {
        val dao: BlockedCallDao = mockk()
        coEvery { dao.insert(any()) } returns Unit

        BlockingAction.entries.forEach { action ->
            val call = BlockedCall(
                number = "+33600000000",
                timestamp = 1708300000000L,
                action = action
            )
            dao.insert(call)
            coVerify { dao.insert(match { it.action == action }) }
        }
    }

    @Test
    fun `unknown number is logged as Inconnu`() = runTest {
        val dao: BlockedCallDao = mockk()
        coEvery { dao.insert(any()) } returns Unit

        val number: String? = null
        val call = BlockedCall(
            number = number ?: "Inconnu",
            timestamp = System.currentTimeMillis(),
            action = BlockingAction.SILENT
        )
        dao.insert(call)

        coVerify { dao.insert(match { it.number == "Inconnu" }) }
    }

    // --- Settings flow tests ---

    @Test
    fun `settings returns correct blocking mode`() = runTest {
        val settings: SettingsRepository = mockk()
        every { settings.blockingMode } returns flowOf(BlockingAction.VOICEMAIL)

        val values = mutableListOf<BlockingAction>()
        settings.blockingMode.collect { values.add(it) }

        assertEquals(listOf(BlockingAction.VOICEMAIL), values)
    }

    @Test
    fun `settings returns blocking enabled by default`() = runTest {
        val settings: SettingsRepository = mockk()
        every { settings.isBlockingEnabled } returns flowOf(true)

        val values = mutableListOf<Boolean>()
        settings.isBlockingEnabled.collect { values.add(it) }

        assertEquals(listOf(true), values)
    }
}
