package com.example.callblocker.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Represents a single ARCEP-allocated telemarketing numbering block parsed from `MAJNUM.csv`.
 * [rangeStart] and [rangeEnd] are 10-digit zero-padded national numbers (e.g. `0162000000`),
 * allowing exact lexicographical range queries in SQLite.
 */
@Entity(
    tableName = "arcep_ranges",
    indices = [
        Index(value = ["rangeStart", "rangeEnd"])
    ]
)
data class ArcepRange(
    @PrimaryKey
    val prefix: String,
    val rangeStart: String,
    val rangeEnd: String,
    val operatorCode: String,
    val territory: String
) {
    init {
        require(prefix.isNotBlank()) { "prefix must not be blank" }
        require(rangeStart.length == 10 && rangeStart.all(Char::isDigit)) {
            "rangeStart must be a 10-digit number"
        }
        require(rangeEnd.length == 10 && rangeEnd.all(Char::isDigit)) {
            "rangeEnd must be a 10-digit number"
        }
        require(rangeStart <= rangeEnd) { "rangeStart must be <= rangeEnd" }
    }
}
