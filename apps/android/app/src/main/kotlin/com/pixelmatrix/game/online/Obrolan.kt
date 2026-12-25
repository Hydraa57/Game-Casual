package com.pixelmatrix.game.online

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pixelmatrix.game.R
import com.pixelmatrix.game.gambar.Ikon
import com.pixelmatrix.game.komponen.Kartu
import com.pixelmatrix.game.komponen.Teks
import com.pixelmatrix.game.komponen.Tombol
import com.pixelmatrix.game.komponen.TombolIkon
import com.pixelmatrix.game.komponen.TombolLembut
import com.pixelmatrix.game.tema.LocalTema
import com.pixelmatrix.game.tema.badan
import com.pixelmatrix.game.tema.judul
import com.pixelmatrix.game.tema.peringatan

/** Sama dengan `CHAT_MAX_LENGTH` di server. */
private const val PANJANG_PESAN = 120

/**
 * Obrolan selama menunggu di lobby.
 *
 * Hanya di room yang dimasuki lewat kode. Orang asing dari "Cari lawan" tidak
 * punya lobby, dan servernya juga menolak pesan dari room seperti itu.
 */
@Composable
fun KartuObrolan(ruang: RuangOnline, room: KeadaanRoom, onPilih: (PesanChat) -> Unit) {
    val t = LocalTema.current
    val pesan = ruang.chat.filter { it.playerId !in ruang.bisu }
    // Bot tidak membaca apa pun, jadi yang dihitung hanya orang.
    val adaTeman = room.players.count { it.bot == null && it.connected } >= 2
    var tulisan by rememberSaveable { mutableStateOf("") }
    var galat by remember { mutableStateOf<String?>(null) }

    fun kirim() {
        val isi = tulisan.trim()
        if (isi.isEmpty() || !adaTeman) return
        galat = null
        ruang.kirimChat(isi) { kode ->
            galat = kode
            // Yang gagal terkirim tetap di kotaknya, supaya tidak perlu diketik ulang.
            if (kode == null && tulisan.trim() == isi) tulisan = ""
        }
    }

    Kartu(Modifier.fillMaxWidth(), PaddingValues(12.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (pesan.isEmpty()) {
                Teks(stringResource(if (adaTeman) R.string.chat_kosong else R.string.chat_sendiri), badan(14.sp, true), Modifier.fillMaxWidth().padding(vertical = 4.dp), warna = t.teksRedup, rata = TextAlign.Center)
            } else {
                val gulir = rememberScrollState()
                LaunchedEffect(pesan.last().id, gulir.maxValue) { gulir.scrollTo(gulir.maxValue) }
                Column(Modifier.fillMaxWidth().heightIn(max = 210.dp).verticalScroll(gulir), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    pesan.forEachIndexed { i, p -> Gelembung(p, p.playerId == ruang.saya, pesan.getOrNull(i - 1)?.playerId != p.playerId) { onPilih(p) } }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val label = stringResource(R.string.chat_tulis)
                BasicTextField(
                    value = tulisan, onValueChange = { tulisan = it.replace('\n', ' ').take(PANJANG_PESAN); galat = null },
                    modifier = Modifier.weight(1f).semantics { contentDescription = label },
                    enabled = adaTeman, maxLines = 3, textStyle = badan(16.sp, warna = t.teks), cursorBrush = SolidColor(t.aksen),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { kirim() }),
                    decorationBox = { isi ->
                        Box(
                            Modifier.clip(RoundedCornerShape(14.dp)).background(t.bibir).heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 10.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (tulisan.isEmpty()) Teks(label, badan(16.sp), warna = t.teksRedup.copy(alpha = 0.6f), baris = 1)
                            isi()
                        }
                    },
                )
                TombolIkon(Ikon.MAIN, stringResource(R.string.chat_kirim), ::kirim, ukuran = 46.dp, warna = if (adaTeman && tulisan.isNotBlank()) t.teks else t.teksRedup.copy(alpha = 0.5f))
            }
            val kabar = galat
            when {
                kabar != null -> Teks(stringResource(if (kabar == "RATE_LIMITED") R.string.chat_pelan else R.string.chat_gagal), badan(13.sp, true), warna = t.peringatan)
                adaTeman && ruang.chat.none { it.playerId == ruang.saya } -> Teks(stringResource(R.string.chat_aturan), badan(13.sp), warna = t.teksRedup)
            }
            for ((id, nama) in ruang.bisu) {
                Teks(stringResource(R.string.chat_dibisukan, nama), badan(13.sp, true), Modifier.fillMaxWidth().clickable { ruang.bisu.remove(id) }.padding(vertical = 6.dp), warna = t.teksRedup)
            }
        }
    }
}

@Composable
private fun Gelembung(p: PesanChat, milikku: Boolean, denganNama: Boolean, onKetuk: () -> Unit) {
    val t = LocalTema.current
    Column(Modifier.fillMaxWidth(), horizontalAlignment = if (milikku) Alignment.End else Alignment.Start) {
        if (denganNama && !milikku) Teks("${avatar(p.avatar)} ${p.nickname}", badan(13.sp, true), Modifier.padding(start = 4.dp, top = 4.dp, bottom = 2.dp), warna = t.teksRedup, baris = 1)
        val sudut = RoundedCornerShape(14.dp)
        Box(
            Modifier.widthIn(max = 270.dp).clip(sudut).background(if (milikku) t.aksen else t.permukaanTinggi)
                .then(if (milikku) Modifier else Modifier.clickable(onClick = onKetuk)).padding(horizontal = 12.dp, vertical = 7.dp),
        ) { Teks(p.text, badan(15.sp), warna = if (milikku) t.aksenTeks else t.teks) }
    }
}

/** Pilihan untuk pesan orang lain: bisukan orangnya, atau laporkan pesannya. */
@Composable
fun KartuPesan(ruang: RuangOnline, p: PesanChat, onTutup: () -> Unit) {
    val t = LocalTema.current
    var hasil by remember(p.id) { mutableStateOf<Boolean?>(null) }
    Kartu(Modifier.fillMaxWidth(), PaddingValues(20.dp)) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Teks("${avatar(p.avatar)} ${p.nickname}", judul(22.sp), rata = TextAlign.Center)
            Teks(
                when (hasil) { null -> p.text; true -> stringResource(R.string.chat_terlapor); false -> stringResource(R.string.chat_gagal) },
                badan(15.sp), warna = t.teksRedup, rata = TextAlign.Center,
            )
            if (hasil != true) Tombol(stringResource(R.string.chat_laporkan), { ruang.laporkan(p) { hasil = it } }, Modifier.fillMaxWidth(), Color(0xFFD6333F), Color.White, Ikon.BENDERA)
            if (p.playerId !in ruang.bisu) TombolLembut(stringResource(R.string.chat_bisukan, p.nickname), { ruang.bisukan(p.playerId, p.nickname); onTutup() }, Modifier.fillMaxWidth())
            TombolLembut(stringResource(if (hasil == true) R.string.selesai else R.string.batal), onTutup, Modifier.fillMaxWidth())
        }
    }
}
