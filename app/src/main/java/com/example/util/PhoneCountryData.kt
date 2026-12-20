package com.example.util

import java.security.MessageDigest

data class CountryCode(
    val iso: String,
    val name: String,
    val dialCode: String,
    val flag: String,
    val example: String,
)

object PhoneCountryData {
    val countries = listOf(
        CountryCode("TJ", "Тоҷикистон / Tajikistan", "+992", "🇹🇯", "900 12 34 56"),
        CountryCode("RU", "Россия / Russia", "+7", "🇷🇺", "912 345 67 89"),
        CountryCode("UZ", "Ўзбекистон / Uzbekistan", "+998", "🇺🇿", "90 123 45 67"),
        CountryCode("KZ", "Қазақстан / Kazakhstan", "+7", "🇰🇿", "701 123 45 67"),
        CountryCode("KG", "Кыргызстан / Kyrgyzstan", "+996", "🇰🇬", "700 123 456"),
        CountryCode("TR", "Türkiye / Turkey", "+90", "🇹🇷", "532 123 45 67"),
        CountryCode("AE", "UAE / ОАЭ", "+971", "🇦🇪", "50 123 4567"),
        CountryCode("DE", "Deutschland / Germany", "+49", "🇩🇪", "151 23456789"),
        CountryCode("GB", "United Kingdom", "+44", "🇬🇧", "7400 123456"),
        CountryCode("US", "United States", "+1", "🇺🇸", "415 555 0199"),
        CountryCode("IR", "Iran / Иран", "+98", "🇮🇷", "912 123 4567"),
        CountryCode("AF", "Afghanistan / Афғонистон", "+93", "🇦🇫", "70 123 4567"),
        CountryCode("CN", "China / Китай", "+86", "🇨🇳", "138 0013 8000"),
        CountryCode("IN", "India", "+91", "🇮🇳", "98100 12345"),
        CountryCode("KR", "South Korea", "+82", "🇰🇷", "10 1234 5678"),
    )

    val defaultCountry: CountryCode = countries.first() // Tajikistan +992

    fun normalizeE164(dialCode: String, rawNumber: String): String {
        val trimmed = rawNumber.trim()
        if (trimmed.startsWith("+")) {
            return "+" + trimmed.drop(1).filter { it.isDigit() }
        }
        val digits = trimmed.filter { it.isDigit() }
        val cleanDial = "+" + dialCode.filter { it.isDigit() }
        return if (digits.isBlank()) "" else "$cleanDial$digits"
    }

    fun isValidE164(e164: String): Boolean {
        return e164.startsWith("+") && e164.drop(1).all { it.isDigit() } && e164.length in 8..16
    }

    fun sha256PhoneHash(e164Phone: String): String {
        val normalized = e164Phone.trim().filter { it == '+' || it.isDigit() }
        if (normalized.isBlank()) return ""
        val digest = MessageDigest.getInstance("SHA-256").digest(normalized.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
