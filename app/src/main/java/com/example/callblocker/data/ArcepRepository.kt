package com.example.callblocker.data

import android.util.Log
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

data class ArcepSyncResult(
    val rangeCount: Int,
    val syncedAtMillis: Long
)

data class ArcepMatch(
    val normalizedNumber: String,
    val operatorCode: String? = null
)

/**
 * Manages local ARCEP telemarketing range matching and optional on-demand sync
 * from the official French open data portal (`data.gouv.fr` / `arcep.fr`).
 *
 * Privacy guarantee: synchronization only downloads the public `MAJNUM.csv` dataset.
 * No incoming phone numbers or user data are ever transmitted over the network.
 */
class ArcepRepository(
    private val dao: ArcepRangeDao,
    private val settings: SettingsRepository,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val streamProvider: (suspend () -> InputStream)? = null
) {

    companion object {
        private const val TAG = "CallBlocker"

        // Permanent data.gouv.fr resource URL for ARCEP MAJNUM.csv (redirects over HTTPS to arcep.fr)
        const val MAJNUM_URL =
            "https://www.data.gouv.fr/fr/datasets/r/90e8bdd0-0f5c-47ac-bd39-5f46463eb806"

        private const val CONNECT_TIMEOUT_MS = 10_000
        private const val READ_TIMEOUT_MS = 20_000
        private const val MAX_REDIRECTS = 5
        private const val MAX_DOWNLOAD_BYTES = 15L * 1024L * 1024L // 15 MB safety cap
    }

    val syncedRangeCount: Flow<Int> = dao.getCount()

    /**
     * Checks whether [rawNumber] belongs to an ARCEP commercial prospecting range.
     * Built-in official roots are always checked first (zero I/O); synced `MAJNUM.csv`
     * ranges are also queried when available to attach operator metadata or future ranges.
     */
    suspend fun matchTelemarketing(rawNumber: String?): ArcepMatch? {
        val normalized = ArcepPrefixMatcher.normalizeFrenchNumber(rawNumber) ?: return null
        val isBuiltIn = ArcepPrefixMatcher.isTelemarketingPrefix(normalized)

        val syncedRange = try {
            dao.findMatchingRange(normalized)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to query synced ARCEP ranges, falling back to built-in prefixes", e)
            null
        }

        return if (isBuiltIn || syncedRange != null) {
            ArcepMatch(
                normalizedNumber = normalized,
                operatorCode = syncedRange?.operatorCode?.takeIf { it.isNotBlank() }
            )
        } else {
            null
        }
    }

    /**
     * Downloads and parses ARCEP's `MAJNUM.csv`, replacing cached ranges atomically.
     * Never wipes existing ranges if the download fails or parses to an empty list.
     */
    suspend fun syncFromArcep(): ArcepSyncResult = withContext(ioDispatcher) {
        val ranges = if (streamProvider != null) {
            streamProvider.invoke().use { rawStream ->
                parseBoundedStream(rawStream)
            }
        } else {
            downloadAndParse(MAJNUM_URL)
        }

        if (ranges.isEmpty()) {
            throw IOException("No ARCEP telemarketing ranges found in MAJNUM.csv")
        }

        val now = System.currentTimeMillis()
        dao.replaceAll(ranges)
        settings.setArcepLastSyncMillis(now)
        ArcepSyncResult(rangeCount = ranges.size, syncedAtMillis = now)
    }

    private fun downloadAndParse(initialUrl: String): List<ArcepRange> {
        var currentUrl = URL(initialUrl)
        var redirects = 0

        while (true) {
            if (!currentUrl.protocol.equals("https", ignoreCase = true)) {
                throw IOException("Refusing non-HTTPS URL for ARCEP sync: ${currentUrl.protocol}")
            }

            val connection = (currentUrl.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("Accept", "text/csv, text/plain, */*")
                setRequestProperty("User-Agent", "CallBlocker-Android")
            }

            try {
                val status = connection.responseCode
                if (status in listOf(
                        HttpURLConnection.HTTP_MOVED_PERM,
                        HttpURLConnection.HTTP_MOVED_TEMP,
                        HttpURLConnection.HTTP_SEE_OTHER,
                        307,
                        308
                    )
                ) {
                    val location = connection.getHeaderField("Location")
                        ?: throw IOException("Redirect without Location header (HTTP $status)")
                    redirects++
                    if (redirects > MAX_REDIRECTS) {
                        throw IOException("Too many redirects while downloading MAJNUM.csv")
                    }
                    currentUrl = URL(currentUrl, location)
                    continue
                }

                if (status != HttpURLConnection.HTTP_OK) {
                    throw IOException("ARCEP download failed with HTTP $status")
                }

                return connection.inputStream.use { rawStream ->
                    parseBoundedStream(rawStream)
                }
            } finally {
                connection.disconnect()
            }
        }
    }

    private fun parseBoundedStream(rawStream: InputStream): List<ArcepRange> {
        val bounded = BoundedInputStream(rawStream, MAX_DOWNLOAD_BYTES)
        val reader = BufferedReader(InputStreamReader(bounded, Charsets.ISO_8859_1))
        return ArcepCsvParser.parse(reader)
    }

    private class BoundedInputStream(
        input: InputStream,
        private val maxBytes: Long
    ) : FilterInputStream(input) {
        private var bytesRead = 0L

        override fun read(): Int {
            val value = super.read()
            if (value != -1) {
                bytesRead++
                checkLimit()
            }
            return value
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val count = super.read(b, off, len)
            if (count > 0) {
                bytesRead += count
                checkLimit()
            }
            return count
        }

        private fun checkLimit() {
            if (bytesRead > maxBytes) {
                throw IOException("ARCEP file exceeded maximum download size ($maxBytes bytes)")
            }
        }
    }
}
