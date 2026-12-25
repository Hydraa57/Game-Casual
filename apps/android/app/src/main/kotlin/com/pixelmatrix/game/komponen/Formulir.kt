package com.pixelmatrix.game.komponen

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pixelmatrix.game.online.AVATAR
import com.pixelmatrix.game.online.avatar
import com.pixelmatrix.game.tema.LocalTema
import com.pixelmatrix.game.tema.badan
import com.pixelmatrix.game.tema.judul

enum class JenisIsian { NAMA, KODE, NAMA_AKUN, SANDI, SANDI_BARU }

@Composable
fun Isian(nilai: String, onUbah: (String) -> Unit, label: String, contoh: String, jenis: JenisIsian = JenisIsian.NAMA, onSelesai: () -> Unit = {}) {
    val t = LocalTema.current
    val kode = jenis == JenisIsian.KODE
    val sandi = jenis == JenisIsian.SANDI || jenis == JenisIsian.SANDI_BARU
    Column {
        Teks(label, badan(14.sp, true), Modifier.padding(bottom = 6.dp), warna = t.teksRedup)
        val gaya = judul(if (kode) 28.sp else 19.sp, warna = t.teks).copy(
            letterSpacing = if (kode) 7.sp else 0.sp, textAlign = if (kode) TextAlign.Center else TextAlign.Start,
        )
        BasicTextField(
            value = nilai, onValueChange = onUbah, singleLine = true, textStyle = gaya, cursorBrush = SolidColor(t.aksen),
            visualTransformation = if (sandi) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(
                capitalization = when (jenis) {
                    JenisIsian.KODE -> KeyboardCapitalization.Characters
                    JenisIsian.NAMA -> KeyboardCapitalization.Words
                    else -> KeyboardCapitalization.None
                },
                autoCorrectEnabled = false, imeAction = ImeAction.Done,
                keyboardType = if (sandi) KeyboardType.Password else KeyboardType.Text,
            ),
            keyboardActions = KeyboardActions(onDone = { defaultKeyboardAction(ImeAction.Done); onSelesai() }),
            modifier = Modifier.fillMaxWidth().semantics {
                contentDescription = label
                // Supaya pengelola sandi HP-nya bisa menawarkan mengisi dan menyimpan.
                when (jenis) {
                    JenisIsian.NAMA_AKUN -> contentType = ContentType.Username
                    JenisIsian.SANDI -> contentType = ContentType.Password
                    JenisIsian.SANDI_BARU -> contentType = ContentType.NewPassword
                    else -> Unit
                }
            },
            decorationBox = { isi ->
                Box(
                    Modifier.clip(RoundedCornerShape(16.dp)).background(t.bibir).border(2.dp, t.permukaanTinggi, RoundedCornerShape(16.dp))
                        .heightIn(min = 54.dp).padding(horizontal = 16.dp, vertical = 10.dp),
                    contentAlignment = if (kode) Alignment.Center else Alignment.CenterStart,
                ) {
                    if (nilai.isEmpty()) Teks(contoh, gaya.copy(color = t.teksRedup.copy(alpha = 0.45f)), rata = gaya.textAlign)
                    isi()
                }
            },
        )
    }
}

@Composable
fun PilihAvatar(dipilih: String, onPilih: (String) -> Unit) {
    val t = LocalTema.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (baris in AVATAR.keys.chunked(8)) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (id in baris) {
                val ya = id == dipilih
                Box(
                    Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(12.dp))
                        .background(if (ya) t.aksen else t.permukaanTinggi)
                        .clickable(role = Role.RadioButton) { onPilih(id) }
                        .semantics { selected = ya; contentDescription = id },
                    contentAlignment = Alignment.Center,
                ) { Teks(avatar(id), badan(22.sp)) }
            }
        }
    }
}

/** Deretan pilihan; hanya satu yang menyala. [halus] untuk pilihan kedua di bawah deretan utama. */
@Composable
fun <T> Tab(isi: List<Pair<T, String>>, dipilih: T, modifier: Modifier = Modifier, halus: Boolean = false, onPilih: (T) -> Unit) {
    val t = LocalTema.current
    val nyala = if (halus) t.permukaanTinggi else t.aksen
    val tinta = if (halus) t.teks else t.aksenTeks
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for ((x, nama) in isi) {
            val ya = x == dipilih
            Box(
                Modifier.weight(1f).heightIn(min = if (halus) 44.dp else 46.dp).clip(RoundedCornerShape(14.dp)).background(if (ya) nyala else if (halus) Color.Transparent else t.permukaan)
                    .clickable(enabled = !ya, role = Role.Tab) { onPilih(x) }.semantics { selected = ya }.padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) { Teks(nama, judul(15.sp), warna = if (ya) tinta else if (halus) t.teksRedup else t.teks, rata = TextAlign.Center, baris = 1) }
        }
    }
}
