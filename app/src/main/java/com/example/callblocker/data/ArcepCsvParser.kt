package com.example.callblocker.data

import java.io.BufferedReader
import java.io.IOException

/**
 * Streaming parser for ARCEP's official `MAJNUM.csv` numbering allocation file.
 *
 * Expected semicolon-separated header:
 * `EZABPQM;Tranche_Debut;Tranche_Fin;Mnémo;Territoire;Date_Attribution`
 *
 * Extracts only allocations matching official ARCEP telemarketing prefixes so the local
 * database stays compact (~1,000 rows instead of ~21,000).
 */
object ArcepCsvParser {

    private const val MAX_LINES = 200_000

    fun parse(reader: BufferedReader): List<ArcepRange> {
        val headerLine = reader.readLine()
            ?: throw IOException("Empty MAJNUM.csv file")
        val headerFields = parseSemicolonLine(headerLine.removePrefix("\uFEFF"))
        if (headerFields.size < 5 ||
            !headerFields[0].equals("EZABPQM", ignoreCase = true) ||
            !headerFields[1].equals("Tranche_Debut", ignoreCase = true) ||
            !headerFields[2].equals("Tranche_Fin", ignoreCase = true)
        ) {
            throw IOException("Unexpected MAJNUM.csv header: $headerLine")
        }

        val rangesByPrefix = LinkedHashMap<String, ArcepRange>()
        var lineCount = 0

        while (true) {
            val line = reader.readLine() ?: break
            lineCount++
            if (lineCount > MAX_LINES) {
                throw IOException("MAJNUM.csv exceeded maximum supported line count ($MAX_LINES)")
            }
            if (line.isBlank()) continue

            val fields = parseSemicolonLine(line)
            if (fields.size < 5) continue

            val prefix = fields[0].trim()
            if (!ArcepPrefixMatcher.isTelemarketingPrefix(prefix)) continue

            val rangeStart = fields[1].trim()
            val rangeEnd = fields[2].trim()
            if (!isValidRange(rangeStart, rangeEnd)) continue

            val operatorCode = fields[3].trim()
            val territory = fields[4].trim()

            rangesByPrefix[prefix] = ArcepRange(
                prefix = prefix,
                rangeStart = rangeStart,
                rangeEnd = rangeEnd,
                operatorCode = operatorCode,
                territory = territory
            )
        }

        return rangesByPrefix.values.toList()
    }

    private fun isValidRange(start: String, end: String): Boolean =
        start.length == 10 &&
            end.length == 10 &&
            start.all(Char::isDigit) &&
            end.all(Char::isDigit) &&
            start <= end

    /**
     * Parses a semicolon-separated CSV line with basic RFC-4180 quote handling
     * (e.g. `"Guadeloupe, St Martin et St Barthélemy"`).
     */
    internal fun parseSemicolonLine(line: String): List<String> {
        val fields = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0

        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        current.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }

                ch == ';' && !inQuotes -> {
                    fields.add(current.toString())
                    current.setLength(0)
                }

                else -> current.append(ch)
            }
            i++
        }
        fields.add(current.toString())
        return fields
    }
}
