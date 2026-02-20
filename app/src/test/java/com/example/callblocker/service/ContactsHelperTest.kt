package com.example.callblocker.service

import android.Manifest
import android.content.ContentResolver
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import androidx.core.content.ContextCompat
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ContactsHelperTest {

    private val context: Context = mockk(relaxed = true)
    private val contentResolver: ContentResolver = mockk(relaxed = true)

    @Before
    fun setUp() {
        mockkStatic(ContextCompat::class)
        mockkStatic(Uri::class)
        every { context.contentResolver } returns contentResolver
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    @Test
    fun `null phone number returns false`() {
        assertFalse(ContactsHelper.isContact(context, null))
    }

    @Test
    fun `empty phone number returns false`() {
        assertFalse(ContactsHelper.isContact(context, ""))
    }

    @Test
    fun `blank phone number returns false`() {
        assertFalse(ContactsHelper.isContact(context, "   "))
    }

    @Test
    fun `missing READ_CONTACTS permission returns true as safe default`() {
        every {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS)
        } returns PackageManager.PERMISSION_DENIED

        assertTrue(ContactsHelper.isContact(context, "+33612345678"))
    }

    @Test
    fun `permission granted and contact found returns true`() {
        every {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS)
        } returns PackageManager.PERMISSION_GRANTED

        val mockUri: Uri = mockk()
        every { Uri.withAppendedPath(any(), any()) } returns mockUri
        every { Uri.encode(any()) } answers { firstArg() }

        val cursor: Cursor = mockk()
        every { contentResolver.query(mockUri, any(), any(), any(), any()) } returns cursor
        every { cursor.moveToFirst() } returns true
        every { cursor.close() } returns Unit

        assertTrue(ContactsHelper.isContact(context, "+33612345678"))
    }

    @Test
    fun `permission granted and contact not found returns false`() {
        every {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS)
        } returns PackageManager.PERMISSION_GRANTED

        val mockUri: Uri = mockk()
        every { Uri.withAppendedPath(any(), any()) } returns mockUri
        every { Uri.encode(any()) } answers { firstArg() }

        val cursor: Cursor = mockk()
        every { contentResolver.query(mockUri, any(), any(), any(), any()) } returns cursor
        every { cursor.moveToFirst() } returns false
        every { cursor.close() } returns Unit

        assertFalse(ContactsHelper.isContact(context, "+33612345678"))
    }

    @Test
    fun `permission granted but null cursor returns true as safety measure`() {
        every {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS)
        } returns PackageManager.PERMISSION_GRANTED

        val mockUri: Uri = mockk()
        every { Uri.withAppendedPath(any(), any()) } returns mockUri
        every { Uri.encode(any()) } answers { firstArg() }

        every { contentResolver.query(mockUri, any(), any(), any(), any()) } returns null

        assertTrue(ContactsHelper.isContact(context, "+33612345678"))
    }

    @Test
    fun `SecurityException returns true as safe default`() {
        every {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS)
        } returns PackageManager.PERMISSION_GRANTED

        every { Uri.withAppendedPath(any(), any()) } throws SecurityException("test")
        every { Uri.encode(any()) } answers { firstArg() }

        assertTrue(ContactsHelper.isContact(context, "+33612345678"))
    }

    @Test
    fun `generic Exception returns true as safe default`() {
        every {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS)
        } returns PackageManager.PERMISSION_GRANTED

        every { Uri.withAppendedPath(any(), any()) } throws RuntimeException("test")
        every { Uri.encode(any()) } answers { firstArg() }

        assertTrue(ContactsHelper.isContact(context, "+33612345678"))
    }
}
