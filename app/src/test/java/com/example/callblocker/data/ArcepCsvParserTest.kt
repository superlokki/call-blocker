package com.example.callblocker.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.BufferedReader
import java.io.IOException
import java.io.StringReader

class ArcepCsvParserTest {

    @Test
    fun `parse extracts only ARCEP telemarketing rows and handles quoted territories`() {
        val csv = """
            EZABPQM;Tranche_Debut;Tranche_Fin;Mnémo;Territoire;Date_Attribution
            0142;0142000000;0142999999;FRTE;Métropole;01/01/2017
            016201;0162010000;0162019999;DIAB;Métropole;01/01/2023
            0947500;0947500000;0947500999;DIAB;"Guadeloupe, St Martin et St Barthélemy";01/01/2023
            061234;0612340000;0612349999;FRTE;Métropole;01/01/2017
            3900;3900;3900;FRTE;National;01/01/2017
        """.trimIndent()

        val ranges = ArcepCsvParser.parse(BufferedReader(StringReader(csv)))

        assertEquals(2, ranges.size)
        assertEquals(
            ArcepRange(
                prefix = "016201",
                rangeStart = "0162010000",
                rangeEnd = "0162019999",
                operatorCode = "DIAB",
                territory = "Métropole"
            ),
            ranges[0]
        )
        assertEquals(
            ArcepRange(
                prefix = "0947500",
                rangeStart = "0947500000",
                rangeEnd = "0947500999",
                operatorCode = "DIAB",
                territory = "Guadeloupe, St Martin et St Barthélemy"
            ),
            ranges[1]
        )
    }

    @Test
    fun `parse handles UTF-8 BOM, duplicates, and skips malformed lines`() {
        val csv = "\uFEFFEZABPQM;Tranche_Debut;Tranche_Fin;Mnémo;Territoire;Date_Attribution\n" +
            "016201;0162010000;0162019999;OLD;Métropole;01/01/2023\n" +
            "016201;0162010000;0162019999;NEW;Métropole;01/01/2026\n" +
            "016202;bad;0162029999;COLT;Métropole;01/01/2023\n" +
            "016203;0162039999;0162030000;COLT;Métropole;01/01/2023\n" +
            "incomplete;line\n"

        val ranges = ArcepCsvParser.parse(BufferedReader(StringReader(csv)))

        assertEquals(1, ranges.size)
        assertEquals("NEW", ranges[0].operatorCode)
    }

    @Test
    fun `parse throws IOException on empty file or unexpected header`() {
        assertThrows(IOException::class.java) {
            ArcepCsvParser.parse(BufferedReader(StringReader("")))
        }
        assertThrows(IOException::class.java) {
            ArcepCsvParser.parse(BufferedReader(StringReader("wrong;header;columns;here;now")))
        }
    }
}
