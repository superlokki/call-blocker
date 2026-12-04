package com.example.callblocker.data

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.IOException

class ArcepRepositoryTest {

    private val dao: ArcepRangeDao = mockk(relaxed = true)
    private val settings: SettingsRepository = mockk(relaxed = true)
    private val testDispatcher = StandardTestDispatcher()

    @Test
    fun `matchTelemarketing detects built-in prefix even when DB returns null`(): Unit = runTest(testDispatcher) {
        every { dao.getCount() } returns flowOf(0)
        coEvery { dao.findMatchingRange("0162123456") } returns null

        val repo = ArcepRepository(dao, settings, testDispatcher)
        val match = repo.matchTelemarketing("+33162123456")

        assertNotNull(match)
        assertEquals("0162123456", match?.normalizedNumber)
        assertNull(match?.operatorCode)
    }

    @Test
    fun `matchTelemarketing enriches match with operator code from synced DB`(): Unit = runTest(testDispatcher) {
        every { dao.getCount() } returns flowOf(1)
        coEvery { dao.findMatchingRange("0162011234") } returns ArcepRange(
            prefix = "016201",
            rangeStart = "0162010000",
            rangeEnd = "0162019999",
            operatorCode = "DIAB",
            territory = "Métropole"
        )

        val repo = ArcepRepository(dao, settings, testDispatcher)
        val match = repo.matchTelemarketing("+33 1 62 01 12 34")

        assertEquals(ArcepMatch("0162011234", "DIAB"), match)
    }

    @Test
    fun `matchTelemarketing falls back to built-in prefix when DB throws`(): Unit = runTest(testDispatcher) {
        every { dao.getCount() } returns flowOf(0)
        coEvery { dao.findMatchingRange(any()) } throws RuntimeException("DB unavailable")

        val repo = ArcepRepository(dao, settings, testDispatcher)
        val match = repo.matchTelemarketing("0948554433")

        assertNotNull(match)
        assertEquals("0948554433", match?.normalizedNumber)
    }

    @Test
    fun `matchTelemarketing returns null for regular French or foreign numbers`(): Unit = runTest(testDispatcher) {
        every { dao.getCount() } returns flowOf(0)
        coEvery { dao.findMatchingRange(any()) } returns null

        val repo = ArcepRepository(dao, settings, testDispatcher)
        assertNull(repo.matchTelemarketing("+33612345678"))
        assertNull(repo.matchTelemarketing("+441621234567"))
        assertNull(repo.matchTelemarketing(null))
    }

    @Test
    fun `syncFromArcep replaces ranges and stores sync timestamp`(): Unit = runTest(testDispatcher) {
        val sampleCsv = """
            EZABPQM;Tranche_Debut;Tranche_Fin;Mnémo;Territoire;Date_Attribution
            016201;0162010000;0162019999;DIAB;Métropole;01/01/2023
            094800;0948000000;0948009999;COLT;Métropole;01/01/2023
        """.trimIndent()

        val repo = ArcepRepository(
            dao = dao,
            settings = settings,
            ioDispatcher = testDispatcher,
            streamProvider = { ByteArrayInputStream(sampleCsv.toByteArray(Charsets.ISO_8859_1)) }
        )

        val result = repo.syncFromArcep()

        assertEquals(2, result.rangeCount)
        coVerify { dao.replaceAll(match { it.size == 2 }) }
        coVerify { settings.setArcepLastSyncMillis(result.syncedAtMillis) }
    }

    @Test
    fun `syncFromArcep does not wipe DB when CSV contains no telemarketing rows`(): Unit = runTest(testDispatcher) {
        val sampleCsv = """
            EZABPQM;Tranche_Debut;Tranche_Fin;Mnémo;Territoire;Date_Attribution
            0142;0142000000;0142999999;FRTE;Métropole;01/01/2017
        """.trimIndent()

        val repo = ArcepRepository(
            dao = dao,
            settings = settings,
            ioDispatcher = testDispatcher,
            streamProvider = { ByteArrayInputStream(sampleCsv.toByteArray(Charsets.ISO_8859_1)) }
        )

        val error = runCatching { repo.syncFromArcep() }.exceptionOrNull()
        assertNotNull(error)
        assertEquals(IOException::class.java, error?.javaClass)
        coVerify(exactly = 0) { dao.replaceAll(any()) }
        coVerify(exactly = 0) { settings.setArcepLastSyncMillis(any()) }
    }
}
