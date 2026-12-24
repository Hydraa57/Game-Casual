package com.pixelmatrix.game.layar

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.pixelmatrix.engine.PixelColor
import com.pixelmatrix.engine.PixelKind
import com.pixelmatrix.game.PixelMatrixApp
import com.pixelmatrix.game.R
import com.pixelmatrix.game.data.Ronde
import com.pixelmatrix.game.gambar.HurufPixel
import com.pixelmatrix.game.gambar.PelukisPiko
import com.pixelmatrix.game.gambar.PelukisPixel
import com.pixelmatrix.game.gambar.Wajah
import com.pixelmatrix.game.gambar.denganAlpha
import com.pixelmatrix.game.tema.Tema
import java.io.File
import kotlin.math.roundToInt

const val TAUTAN_PLAY = "https://play.google.com/store/apps/details?id=com.pixelmatrix.game"

/** Kartu skor 4:5, pas untuk status WhatsApp dan Instagram. */
fun gambarKartuSkor(konteks: Context, r: Ronde, rekor: Boolean, tema: Tema): Bitmap {
    val w = 1080
    val h = 1350
    val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val k = Canvas(b)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    p.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), tema.latarAtas.toArgb(), tema.latarBawah.toArgb(), Shader.TileMode.CLAMP)
    k.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
    p.shader = null
    val s = 90f
    for (y in 0 until 15) for (x in 0 until 12) {
        p.color = denganAlpha(tema.sel.toArgb(), if ((x * 5 + y * 3) % 7 == 0) 0.2f else 0.09f)
        k.drawRoundRect(x * s + 6, y * s + 6, (x + 1) * s - 6, (y + 1) * s - 6, 20f, 20f, p)
    }

    val u = 30f
    fun kata(isi: String, y0: Float, geser: Int) {
        val (kotak, lebar) = HurufPixel.susun(isi)
        val x0 = (w - lebar * u) / 2
        for (q in kotak) {
            PelukisPixel.lukis(k, com.pixelmatrix.game.gambar.Kulit.PERMEN, PixelColor.ALL[(q.urutanHuruf + geser) % 6], PixelKind.NORMAL, x0 + q.x * u, y0 + q.y * u, u * 0.94f, false)
        }
    }
    kata("PIXEL", 92f, 0)
    kata("MATRIX", 272f, 3)

    val tebal = ResourcesCompat.getFont(konteks, R.font.fredoka_bold)
    val sedang = ResourcesCompat.getFont(konteks, R.font.fredoka_semibold)
    val teks = tema.teks.toArgb()
    val redup = tema.teksRedup.toArgb()
    fun tulis(isi: String, x: Float, y: Float, besar: Float, warna: Int, huruf: android.graphics.Typeface?) {
        p.typeface = huruf
        p.textSize = besar
        p.color = warna
        p.textAlign = Paint.Align.CENTER
        k.drawText(isi, x, y, p)
    }

    PelukisPiko.lukis(k, if (rekor) Wajah.GIRANG else Wajah.SENYUM, w / 2f - 115, 490f, 230f)
    val judulnya = konteks.getString(namaMode(r.mode)) + if (rekor) " · " + konteks.getString(R.string.rekor_baru) else ""
    tulis(judulnya, w / 2f, 810f, 54f, redup, sedang)
    tulis("${r.skor}", w / 2f, 1000f, 220f, teks, tebal)

    val angka = listOf(
        "${r.level}" to konteks.getString(R.string.level),
        "${r.combo}" to konteks.getString(R.string.combo),
        "${(r.akurasi * 100).roundToInt()}%" to konteks.getString(R.string.akurasi),
    )
    angka.forEachIndexed { i, (nilai, nama) ->
        val x = w * (i + 0.5f) / 3
        tulis(nilai, x, 1130f, 82f, teks, sedang)
        tulis(nama, x, 1185f, 40f, redup, sedang)
    }
    tulis(konteks.getString(R.string.tantang), w / 2f, 1290f, 46f, tema.aksen.toArgb(), sedang)
    return b
}

fun bagikanSkor(konteks: Context, r: Ronde, rekor: Boolean) {
    val alat = (konteks.applicationContext as PixelMatrixApp).alat
    val folder = File(konteks.cacheDir, "bagikan").apply { mkdirs() }
    val berkas = File(folder, "skor-pixel-matrix.png")
    val gambar = gambarKartuSkor(konteks, r, rekor, alat.gudang.setelan.tema)
    berkas.outputStream().use { gambar.compress(Bitmap.CompressFormat.PNG, 100, it) }
    val uri = FileProvider.getUriForFile(konteks, "${konteks.packageName}.berkas", berkas)
    val kirim = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_TEXT, konteks.getString(R.string.bagikan_teks, r.skor, TAUTAN_PLAY))
        // Tanpa ClipData, pratinjau gambar di lembar berbagi kosong.
        clipData = ClipData.newRawUri(null, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    konteks.startActivity(Intent.createChooser(kirim, null))
}
