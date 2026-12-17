package com.thousandlabs.sunnydeck.keyboard

data class KeyboardTheme(
    val id: String,
    val name: String,
    val background: Int,
    val key: Int,
    val special: Int,
    val text: Int,
    val accent: Int,
    val pressed: Int,
)

object KeyboardThemes {
    val all = listOf(
        KeyboardTheme("luffy", "Luffy", 0xFF7A0A14.toInt(), 0xFFB0121F.toInt(), 0xFF5C0710.toInt(), 0xFFFFF4D6.toInt(), 0xFFF6C744.toInt(), 0xFFF6C744.toInt()),
        KeyboardTheme("gear5", "Gear 5", 0xFFEDEAF5.toInt(), 0xFFFFFFFF.toInt(), 0xFFD9D2EC.toInt(), 0xFF2B2140.toInt(), 0xFF8E6CD8.toInt(), 0xFFC9B8F2.toInt()),
        KeyboardTheme("zoro", "Zoro", 0xFF0D1A12.toInt(), 0xFF1F3A27.toInt(), 0xFF132519.toInt(), 0xFFE9F2EA.toInt(), 0xFF5FBF6B.toInt(), 0xFF3E7B4A.toInt()),
        KeyboardTheme("sanji", "Sanji", 0xFF0A0F1C.toInt(), 0xFF1B2A4A.toInt(), 0xFF111B33.toInt(), 0xFFF3EEDC.toInt(), 0xFFE8C25A.toInt(), 0xFF2F4A80.toInt()),
        KeyboardTheme("shanks", "Shanks", 0xFF141012.toInt(), 0xFF2A2024.toInt(), 0xFF1E1719.toInt(), 0xFFF2E9E4.toInt(), 0xFFC8102E.toInt(), 0xFF5A1A24.toInt()),
    )

    fun byId(id: String?): KeyboardTheme = all.firstOrNull { it.id == id } ?: all.first()

    fun next(id: String?): KeyboardTheme {
        val i = all.indexOfFirst { it.id == id }
        return all[(i + 1).mod(all.size)]
    }
}
