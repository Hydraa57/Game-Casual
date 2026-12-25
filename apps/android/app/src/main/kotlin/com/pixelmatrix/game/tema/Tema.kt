package com.pixelmatrix.game.tema

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.pixelmatrix.game.R

/**
 * Satu dunia warna. Enam warna pixel TIDAK termasuk di sini: itu bagian dari
 * aturan main dan sama di semua tema. Yang wajib dijaga tiap tema cuma satu:
 * [papan] cukup gelap supaya semua pixel yang bisa diketuk tetap terbaca.
 */
@Immutable
enum class Tema(
    @StringRes val nama: Int,
    val terang: Boolean,
    val latarAtas: Color,
    val latarBawah: Color,
    /** Warna dasar sel di latar halaman. */
    val sel: Color,
    val papan: Color,
    val selPapan: Color,
    val bingkai: Color,
    val permukaan: Color,
    val permukaanTinggi: Color,
    val bibir: Color,
    val teks: Color,
    val teksRedup: Color,
    val aksen: Color,
    val aksenTeks: Color,
    val kedua: Color,
) {
    NILA(
        R.string.tema_nila, false,
        Color(0xFF3A2284), Color(0xFF140A33), Color(0xFF6A4BD0), Color(0xFF1C1040), Color(0xFF2B1A5C),
        Color(0xFF4A30A0), Color(0xFF2E1C68), Color(0xFF3D2885), Color(0xFF1B0F42),
        Color(0xFFFFFFFF), Color(0xFFC3B5EE), Color(0xFFFFCB3C), Color(0xFF3B2200), Color(0xFF7C5CFF),
    ),
    KREM(
        R.string.tema_krem, true,
        Color(0xFFFFF6E9), Color(0xFFFFE3CB), Color(0xFFFFC58F), Color(0xFF2B1B53), Color(0xFF3A2769),
        Color(0xFF35296B), Color(0xFFFFFFFF), Color(0xFFFFF1DF), Color(0xFFE2CBB6),
        Color(0xFF35296B), Color(0xFF5E5289), Color(0xFFFF8B3D), Color(0xFF3A1600), Color(0xFF7238DD),
    ),
    SAMUDRA(
        R.string.tema_samudra, false,
        Color(0xFF0B5C7A), Color(0xFF021B2B), Color(0xFF2AA3C4), Color(0xFF04202F), Color(0xFF0B3449),
        Color(0xFF14708F), Color(0xFF0B3E55), Color(0xFF125470), Color(0xFF032434),
        Color(0xFFFFFFFF), Color(0xFFA9DCEB), Color(0xFF3BE8C8), Color(0xFF00322A), Color(0xFF1B8FC0),
    ),
    SENJA(
        R.string.tema_senja, false,
        Color(0xFF9A2E63), Color(0xFF260A33), Color(0xFFFF8A5C), Color(0xFF220A2C), Color(0xFF3A1546),
        Color(0xFF9C3A73), Color(0xFF561A4C), Color(0xFF702563), Color(0xFF2B0C31),
        Color(0xFFFFFFFF), Color(0xFFF5BFD3), Color(0xFFFFA63D), Color(0xFF3F1A00), Color(0xFFE0457B),
    ),
    HUTAN(
        R.string.tema_hutan, false,
        Color(0xFF17694A), Color(0xFF041C16), Color(0xFF5CC27F), Color(0xFF06211A), Color(0xFF0E362B),
        Color(0xFF1F7A57), Color(0xFF0F4535), Color(0xFF175C47), Color(0xFF042A1F),
        Color(0xFFFFFFFF), Color(0xFFB4E2CB), Color(0xFFC9F26B), Color(0xFF1E3300), Color(0xFF239A6B),
    ),
    TINTA(
        R.string.tema_tinta, false,
        Color(0xFF1D1D24), Color(0xFF060608), Color(0xFF4C4C5A), Color(0xFF0E0E13), Color(0xFF1C1C24),
        Color(0xFF3C3C49), Color(0xFF1B1B22), Color(0xFF282832), Color(0xFF0B0B0F),
        Color(0xFFFFFFFF), Color(0xFFB9B9C9), Color(0xFFFFFFFF), Color(0xFF101016), Color(0xFF55556A),
    ),
}

/** Warna tulisan untuk kesalahan isian; terbaca di semua tema. */
val Tema.peringatan: Color get() = if (terang) Color(0xFFB3202B) else Color(0xFFFF9AA2)

val LocalTema = staticCompositionLocalOf { Tema.NILA }

val Fredoka = FontFamily(
    Font(R.font.fredoka_medium, FontWeight.Medium),
    Font(R.font.fredoka_semibold, FontWeight.SemiBold),
    Font(R.font.fredoka_bold, FontWeight.Bold),
)

val Nunito = FontFamily(
    Font(R.font.nunito_semibold, FontWeight.SemiBold),
    Font(R.font.nunito_extrabold, FontWeight.ExtraBold),
)

/** Judul, tombol, angka. */
fun judul(ukuran: TextUnit, bobot: FontWeight = FontWeight.SemiBold, warna: Color = Color.Unspecified) =
    TextStyle(fontFamily = Fredoka, fontWeight = bobot, fontSize = ukuran, lineHeight = ukuran * 1.15f, color = warna)

/** Kalimat. */
fun badan(ukuran: TextUnit = 15.sp, tebal: Boolean = false, warna: Color = Color.Unspecified) = TextStyle(
    fontFamily = Nunito,
    fontWeight = if (tebal) FontWeight.ExtraBold else FontWeight.SemiBold,
    fontSize = ukuran,
    lineHeight = ukuran * 1.4f,
    color = warna,
)
