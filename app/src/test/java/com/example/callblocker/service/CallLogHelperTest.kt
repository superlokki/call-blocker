package com.example.callblocker.service

import android.Manifest
import android.content.ContentResolver
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import io.mockk.verify
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class CallLogHelperTest {

    private val context: Context = mockk(relaxed = true)
    private val contentResolver: ContentResolver = mockk(relaxed = true)

    @Before
    fun setUp() {
        mockkStatic(ContextCompat::class)
        every { context.contentResolver } returns contentResolver
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    @Test
    fun `empty list returns 0 without querying`() {
        val result = CallLogHelper.deleteNumbers(context, emptyList())

        assertEquals(0, result)
        verify(exactly = 0) { contentResolver.delete(any(), any(), any()) }
    }

    @Test
    fun `missing WRITE_CALL_LOG permission returns 0`() {
        every {
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALL_LOG)
        } returns PackageManager.PERMISSION_DENIED

        val result = CallLogHelper.deleteNumbers(context, listOf("+33612345678"))

        assertEquals(0, result)
        verify(exactly = 0) { contentResolver.delete(any(), any(), any()) }
    }

    @Test
    fun `permission granted deletes matching entries`() {
        every {
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALL_LOG)
        } returns PackageManager.PERMISSION_GRANTED
        every {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG)
        } returns PackageManager.PERMISSION_DENIED
        every { contentResolver.delete(any(), any(), any()) } returns 3

        val result = CallLogHelper.deleteNumbers(context, listOf("+33600000001", "+33600000002"))

        assertEquals(3, result)
        verify {
            contentResolver.delete(any(), match { it.contains("IN (?,?)") }, any())
        }
    }

    @Test
    fun `hasCallLogPermissions requires read and write permissions`() {
        every {
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALL_LOG)
        } returns PackageManager.PERMISSION_GRANTED
        every {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG)
        } returns PackageManager.PERMISSION_DENIED

        assertEquals(false, CallLogHelper.hasCallLogPermissions(context))
    }

    @Test
    fun `deleteRecentNumber adds a date lower bound`() {
        every {
            ContextCompat.checkSelfPermission(context, any())
        } returns PackageManager.PERMISSION_GRANTED
        every { contentResolver.delete(any(), match { "date" in it.lowercase() }, any()) } returns 1
        every { contentResolver.query(any(), any(), any(), any(), any()) } returns null

        val result = CallLogHelper.deleteRecentNumber(
            context = context,
            number = "+33612345678",
            blockedAtMillis = 10_000
        )

        assertEquals(1, result)
        verify {
            contentResolver.delete(
                any(),
                match { "date" in it.lowercase() },
                match { it.contentEquals(arrayOf("+33612345678", "-290000")) }
            )
        }
    }

    @Test
    fun `SecurityException returns 0`() {
        every {
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALL_LOG)
        } returns PackageManager.PERMISSION_GRANTED
        every { contentResolver.delete(any(), any(), any()) } throws SecurityException("test")

        val result = CallLogHelper.deleteNumbers(context, listOf("+33612345678"))

        assertEquals(0, result)
    }

    @Test
    fun `exact match returns 0 then normalized match deletes by id`() {
        every {
            ContextCompat.checkSelfPermission(context, any())
        } returns PackageManager.PERMISSION_GRANTED
        every {
            contentResolver.delete(any(), match { "number" in it.lowercase() }, any())
        } returns 0
        every {
            contentResolver.delete(any(), match { "_id" in it.lowercase() }, any())
        } returns 2

        val cursor = mockk<android.database.Cursor>(relaxed = true)
        every { cursor.moveToNext() } returnsMany listOf(true, true, false)
        every { cursor.getString(0) } returnsMany listOf("101", "102")
        every { cursor.getInt(2) } returns android.provider.CallLog.Calls.INCOMING_TYPE
        every { contentResolver.query(any(), any(), any(), any(), any()) } returns cursor

        val result = CallLogHelper.deleteNumbers(context, listOf("+33612345678"))

        assertEquals(2, result)
        verify { contentResolver.query(any(), any(), any(), any(), any()) }
        verify { contentResolver.delete(any(), match { "_id" in it.lowercase() }, any()) }
    }

    @Test
    fun `exact delete selection excludes outgoing calls`() {
        every {
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALL_LOG)
        } returns PackageManager.PERMISSION_GRANTED
        every {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG)
        } returns PackageManager.PERMISSION_DENIED
        every { contentResolver.delete(any(), any(), any()) } returns 1

        CallLogHelper.deleteNumbers(context, listOf("+33612345678"))

        verify {
            contentResolver.delete(
                any(),
                match { it.contains("!= ${android.provider.CallLog.Calls.OUTGOING_TYPE}") },
                any()
            )
        }
    }

    @Test
    fun `normalized match skips outgoing call log entries`() {
        every {
            ContextCompat.checkSelfPermission(context, any())
        } returns PackageManager.PERMISSION_GRANTED
        every {
            contentResolver.delete(any(), match { "number" in it.lowercase() }, any())
        } returns 0
        every {
            contentResolver.delete(any(), match { "_id" in it.lowercase() }, any())
        } returns 1

        val cursor = mockk<android.database.Cursor>(relaxed = true)
        every { cursor.moveToNext() } returnsMany listOf(true, true, false)
        // Row 1 is OUTGOING_TYPE and must be skipped before reading _ID;
        // only row 2 (MISSED_TYPE) should read _ID = "102".
        every { cursor.getString(0) } returns "102"
        every { cursor.getInt(2) } returnsMany listOf(
            android.provider.CallLog.Calls.OUTGOING_TYPE,
            android.provider.CallLog.Calls.MISSED_TYPE
        )
        every { contentResolver.query(any(), any(), any(), any(), any()) } returns cursor

        val result = CallLogHelper.deleteNumbers(context, listOf("+33612345678"))

        assertEquals(1, result)
        verify(exactly = 1) { cursor.getString(0) }
        verify {
            contentResolver.delete(
                any(),
                match { "_id" in it.lowercase() },
                match { it.contentEquals(arrayOf("102")) }
            )
        }
    }
}
