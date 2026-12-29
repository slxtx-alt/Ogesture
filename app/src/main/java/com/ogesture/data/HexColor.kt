package com.ogesture.data

/** "4C8DF6" or "#4c8df6" as an opaque ARGB colour, or null if it isn't six hex digits. */
fun parseHexColor(text: String): Int? {
    val digits = text.trim().removePrefix("#")
    if (digits.length != 6 || digits.any { it.digitToIntOrNull(16) == null }) return null
    return digits.toInt(16) or 0xFF000000.toInt()
}

fun formatHexColor(argb: Int): String =
    (argb and 0xFFFFFF).toString(16).padStart(6, '0').uppercase()
