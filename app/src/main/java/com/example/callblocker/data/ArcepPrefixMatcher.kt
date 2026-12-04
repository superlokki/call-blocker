package com.example.callblocker.data

/**
 * Matches French phone numbers against ARCEP-designated commercial prospecting
 * ("numéros polyvalents vérifiés") prefixes (ARCEP decision n° 2022-1583).
 *
 * Pure, stateless, and offline-first: works immediately without any network sync.
 */
object ArcepPrefixMatcher {

    /**
     * Official 12 metropolitan France telemarketing prefixes + 5 overseas (DROM) prefixes.
     * Covers ~13 million numbers reserved for automated calling / telemarketing platforms.
     */
    val BUILTIN_ROOT_PREFIXES: List<String> = listOf(
        // France métropolitaine
        "0162", "0163",
        "0270", "0271",
        "0377", "0378",
        "0424", "0425",
        "0568", "0569",
        "0948", "0949",
        // Outre-mer (Guadeloupe, Guyane, Martinique, Mayotte, La Réunion)
        "09475", "09476", "09477", "09478", "09479"
    )

    private val FORMATTING_CHARS_REGEX = Regex("[\\s\\-.()\\u00A0]")

    // Maps overseas E.164 country codes to their corresponding ARCEP 0947x national suffixes
    private val DROM_COUNTRY_PREFIX_RULES: List<Pair<String, String>> = listOf(
        "590" to "9475", // Guadeloupe, Saint-Martin, Saint-Barthélemy
        "594" to "9476", // Guyane
        "596" to "9477", // Martinique
        "262" to "9478", // Mayotte
        "262" to "9479"  // La Réunion
    )

    /**
     * Normalizes a French phone number into its 10-digit national form (e.g. `0162123456`).
     * Supports national (`0...`), metropolitan international (`+33...`, `0033...`),
     * and overseas ARCEP telemarketing international formats (`+5909475...`, etc.).
     *
     * Returns `null` if [rawNumber] is blank, malformed, a short code, or non-French.
     */
    fun normalizeFrenchNumber(rawNumber: String?): String? {
        if (rawNumber.isNullOrBlank()) return null

        val cleaned = rawNumber.trim().replace(FORMATTING_CHARS_REGEX, "")
        if (cleaned.isEmpty()) return null

        val hasLeadingPlus = cleaned.startsWith("+")
        val digits = if (hasLeadingPlus) cleaned.substring(1) else cleaned
        if (digits.isEmpty() || !digits.all(Char::isDigit)) return null

        // Metropolitan international: +33X... or 0033X... (10-digit national equivalent)
        val metroRemainder = when {
            hasLeadingPlus && digits.startsWith("33") -> digits.substring(2)
            !hasLeadingPlus && digits.startsWith("0033") -> digits.substring(4)
            else -> null
        }
        if (metroRemainder != null) {
            return if (metroRemainder.length == 9 && metroRemainder[0] in '1'..'9') {
                "0$metroRemainder"
            } else {
                null
            }
        }

        // Overseas DROM ARCEP ranges: +590 9475..., +594 9476..., +596 9477..., +262 9478/9479...
        val intlDigits = when {
            hasLeadingPlus -> digits
            digits.startsWith("00") -> digits.substring(2)
            else -> null
        }
        if (intlDigits != null) {
            for ((countryCode, dromSuffix) in DROM_COUNTRY_PREFIX_RULES) {
                if (intlDigits.startsWith(countryCode)) {
                    val remainder = intlDigits.substring(countryCode.length)
                    if (remainder.length == 9 && remainder.startsWith(dromSuffix)) {
                        return "0$remainder"
                    }
                }
            }
            return null
        }

        // National 10-digit format: 0[1-9]XXXXXXXX
        if (digits.length == 10 && digits[0] == '0' && digits[1] in '1'..'9') {
            return digits
        }

        return null
    }

    /**
     * Checks whether a raw prefix (from MAJNUM.csv `EZABPQM`) or normalized 10-digit number
     * falls under any official ARCEP telemarketing root.
     */
    fun isTelemarketingPrefix(prefixOrNormalizedNumber: String): Boolean {
        if (prefixOrNormalizedNumber.isEmpty()) return false
        return BUILTIN_ROOT_PREFIXES.any { root ->
            prefixOrNormalizedNumber.startsWith(root)
        }
    }

    /**
     * Returns `true` if [rawNumber] normalizes to a French number inside the built-in
     * ARCEP telemarketing prefixes.
     */
    fun isBuiltInTelemarketing(rawNumber: String?): Boolean {
        val normalized = normalizeFrenchNumber(rawNumber) ?: return false
        return isTelemarketingPrefix(normalized)
    }
}
