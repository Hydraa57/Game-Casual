package com.pixelmatrix.game

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.pixelmatrix.game.akun.LayarAkun
import com.pixelmatrix.game.akun.LayarPeringkat
import com.pixelmatrix.game.data.Mode
import com.pixelmatrix.game.duel.LayarDuel
import com.pixelmatrix.game.komponen.LatarMatriks
import com.pixelmatrix.game.layar.LayarBeranda
import com.pixelmatrix.game.layar.LayarCaraMain
import com.pixelmatrix.game.layar.LayarDukung
import com.pixelmatrix.game.layar.LayarKoleksi
import com.pixelmatrix.game.layar.LayarMisi
import com.pixelmatrix.game.layar.LayarPengaturan
import com.pixelmatrix.game.layar.LayarStatistik
import com.pixelmatrix.game.layar.LayarTentang
import com.pixelmatrix.game.layar.LayarWajah
import com.pixelmatrix.game.layar.TabKoleksi
import com.pixelmatrix.game.online.LayarOnline
import com.pixelmatrix.game.solo.LayarSolo
import com.pixelmatrix.game.suara.Suasana
import com.pixelmatrix.game.tema.LocalTema

enum class Rute {
    BERANDA, KLASIK, HARIAN, KILAT, DUEL, ONLINE, MISI, KOLEKSI, STATISTIK, PENGATURAN, AKUN, PERINGKAT, CARA_MAIN, TENTANG, DUKUNG, WAJAH;

    /** Layar bermain mengurus musik dan tombol kembalinya sendiri. */
    val bermain: Boolean get() = this == KLASIK || this == HARIAN || this == KILAT || this == DUEL || this == ONLINE
}

@Composable
fun Aplikasi(
    alat: Alat,
    tujuanAwal: Rute? = null,
    onTujuanDipakai: () -> Unit = {},
    undangan: String? = null,
    onUndanganDipakai: () -> Unit = {},
    onGantiBahasa: () -> Unit = {},
) {
    val tumpukan = rememberSaveable(
        saver = listSaver(
            save = { it.map(Rute::name) },
            restore = { simpan -> mutableStateListOf<Rute>().apply { addAll(simpan.map(Rute::valueOf)) } },
        ),
    ) {
        mutableStateListOf(Rute.BERANDA).apply { if (!alat.gudang.progres.sudahCaraMain) add(Rute.CARA_MAIN) }
    }
    fun buka(r: Rute) { if (tumpukan.last() != r) tumpukan.add(r) }
    fun kembali() { if (tumpukan.size > 1) tumpukan.removeAt(tumpukan.lastIndex) }
    fun keBeranda() { while (tumpukan.size > 1) tumpukan.removeAt(tumpukan.lastIndex) }

    LaunchedEffect(tujuanAwal) {
        if (tujuanAwal != null) { keBeranda(); buka(tujuanAwal); onTujuanDipakai() }
    }

    var papanAwal by rememberSaveable { mutableStateOf(Mode.KLASIK) }
    fun peringkat(m: Mode) { papanAwal = m; keBeranda(); buka(Rute.PERINGKAT) }
    fun main(m: Mode) {
        keBeranda()
        buka(when (m) { Mode.HARIAN -> Rute.HARIAN; Mode.KILAT -> Rute.KILAT; Mode.ONLINE -> Rute.ONLINE; else -> Rute.KLASIK })
    }

    // Dari pembuat muka, kembalinya ke tab emot lagi.
    var tabKoleksi by rememberSaveable { mutableStateOf(TabKoleksi.BENTUK) }

    val rute = tumpukan.last()
    LaunchedEffect(rute) { if (!rute.bermain) { alat.suara.redam(false); alat.suara.irama(0, 0.0); alat.suara.suasana(Suasana.MENU) } }

    CompositionLocalProvider(LocalAlat provides alat, LocalTema provides alat.gudang.setelan.tema) {
        BackHandler(enabled = tumpukan.size > 1 && !rute.bermain, onBack = ::kembali)
        LatarMatriks(tenang = rute.bermain) {
            AnimatedContent(
                targetState = rute,
                transitionSpec = {
                    if (alat.kurangiGerak) fadeIn(tween(90)) togetherWith fadeOut(tween(90))
                    else (fadeIn(tween(200, 40)) + scaleIn(tween(240), 0.96f)) togetherWith (fadeOut(tween(110)) + scaleOut(tween(140), 1.03f))
                },
                label = "rute",
            ) { r ->
                when (r) {
                    Rute.BERANDA -> LayarBeranda { if (it == Rute.PERINGKAT) peringkat(papanAwal) else buka(it) }
                    Rute.KLASIK -> LayarSolo(Mode.KLASIK, ::keBeranda) { peringkat(Mode.KLASIK) }
                    Rute.HARIAN -> LayarSolo(Mode.HARIAN, ::keBeranda) { peringkat(Mode.HARIAN) }
                    Rute.KILAT -> LayarSolo(Mode.KILAT, ::keBeranda) { peringkat(Mode.KILAT) }
                    Rute.DUEL -> LayarDuel(::keBeranda)
                    Rute.ONLINE -> LayarOnline(::keBeranda, { keBeranda(); buka(Rute.KILAT) }, { keBeranda(); buka(Rute.AKUN) }, undangan, onUndanganDipakai)
                    Rute.MISI -> LayarMisi(::kembali)
                    Rute.KOLEKSI -> LayarKoleksi({ buka(Rute.DUKUNG) }, { tabKoleksi = TabKoleksi.EMOT; buka(Rute.WAJAH) }, tabKoleksi, ::kembali)
                    Rute.WAJAH -> LayarWajah(::kembali)
                    Rute.STATISTIK -> LayarStatistik({ buka(Rute.AKUN) }, ::kembali)
                    Rute.PENGATURAN -> LayarPengaturan(::kembali, ::buka, onGantiBahasa)
                    // Yang datang dari papan peringkat dikembalikan ke sana begitu akunnya jadi.
                    Rute.AKUN -> LayarAkun(::kembali) { if (tumpukan.getOrNull(tumpukan.lastIndex - 1) == Rute.PERINGKAT) kembali() }
                    Rute.PERINGKAT -> LayarPeringkat(papanAwal, ::kembali, { buka(Rute.AKUN) }, ::main)
                    Rute.CARA_MAIN -> LayarCaraMain(::kembali)
                    Rute.TENTANG -> LayarTentang(::kembali)
                    Rute.DUKUNG -> LayarDukung(::kembali)
                }
            }
        }
    }
}
