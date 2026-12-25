package com.pixelmatrix.game.emot

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PointF
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.result.contract.ActivityResultContract
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import java.io.File
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Letak foto di dalam kotak persegi: titik tengah fotonya ada di ([x], [y]) (0
 * sampai 1), satu pixel fotonya selebar [skala] kotak, diputar [putar] derajat.
 */
data class LetakFoto(val x: Float, val y: Float, val skala: Float, val putar: Float = 0f) {
    fun matriks(foto: Bitmap, sisi: Float) = Matrix().apply {
        postTranslate(-foto.width / 2f, -foto.height / 2f)
        postRotate(putar)
        postScale(skala * sisi, skala * sisi)
        postTranslate(x * sisi, y * sisi)
    }

    /** Geser, cubit, dan putar di sekitar titik ([cx], [cy]) dalam satuan kotak. */
    fun digerakkan(cx: Float, cy: Float, dx: Float, dy: Float, besar: Float, derajat: Float, foto: Bitmap): LetakFoto {
        val terkecil = 0.6f / max(foto.width, foto.height)
        val terbesar = 14f / min(foto.width, foto.height)
        val z = (skala * besar).coerceIn(terkecil, terbesar) / skala
        val r = Math.toRadians(derajat.toDouble())
        val c = Math.cos(r).toFloat() * z
        val s = Math.sin(r).toFloat() * z
        val ox = x - cx
        val oy = y - cy
        return LetakFoto((cx + dx + ox * c - oy * s).coerceIn(-3f, 4f), (cy + dy + ox * s + oy * c).coerceIn(-3f, 4f), skala * z, putar + derajat)
    }

    companion object {
        /** Tebakan kalau mukanya tidak ketemu: di tengah foto, agak ke atas. */
        fun tebakan(foto: Bitmap): LetakFoto { val s = 1.25f / min(foto.width, foto.height); return LetakFoto(0.5f, 0.5f + foto.height * s * 0.06f, s) }

        /** Paskan kedua matanya ke garis mata: jaraknya pas, dan kepala yang miring ditegakkan. */
        fun dariMata(foto: Bitmap, kiri: PointF, kanan: PointF): LetakFoto {
            val dx = kanan.x - kiri.x; val dy = kanan.y - kiri.y
            val s = (MukaPixel.MATA_KANAN - MukaPixel.MATA_KIRI) / max(1f, hypot(dx, dy))
            val a = -atan2(dy, dx)
            val ox = (foto.width / 2f - (kiri.x + kanan.x) / 2) * s
            val oy = (foto.height / 2f - (kiri.y + kanan.y) / 2) * s
            return LetakFoto(0.5f + ox * cos(a) - oy * sin(a), MukaPixel.Y_MATA + ox * sin(a) + oy * cos(a), s, Math.toDegrees(a.toDouble()).toFloat())
        }
    }
}

/** Membaca foto dari galeri atau kamera. Semuanya di HP; tidak ada yang disimpan. */
object Foto {
    private const val TERBESAR = 1280

    fun baca(context: Context, uri: Uri): Bitmap? = try {
        val r = context.contentResolver
        val ukuran = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        r.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, ukuran) }
        val sisi = max(ukuran.outWidth, ukuran.outHeight)
        if (sisi <= 0) null else {
            var kecil = 1
            while (sisi / (kecil * 2) >= TERBESAR) kecil *= 2
            val asli = r.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = kecil }) }
            val arah = runCatching { r.openInputStream(uri)?.use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) } }.getOrNull()
            asli?.let { tegakkan(it, arah ?: ExifInterface.ORIENTATION_NORMAL) }
        }
    } catch (_: Exception) {
        null
    } catch (_: OutOfMemoryError) {
        null
    }

    private fun tegakkan(b: Bitmap, arah: Int): Bitmap {
        val m = Matrix()
        when (arah) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { m.postRotate(90f); m.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> { m.postRotate(-90f); m.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(-90f)
        }
        val s = min(1f, TERBESAR / max(b.width, b.height).toFloat())
        m.postScale(s, s)
        return if (m.isIdentity) b else Bitmap.createBitmap(b, 0, 0, b.width, b.height, m, true)
    }

    // -------------------------------------------------------------- selfie

    private fun berkasSelfie(context: Context) = File(File(context.cacheDir, "foto").apply { mkdirs() }, "selfie.jpg")

    fun alamatSelfie(context: Context): Uri = FileProvider.getUriForFile(context, "${context.packageName}.berkas", berkasSelfie(context))

    /** Dibaca sekali, lalu berkasnya langsung dihapus. */
    fun bacaSelfie(context: Context): Bitmap? = try { baca(context, alamatSelfie(context)) } finally { buangSelfie(context) }

    fun buangSelfie(context: Context) { berkasSelfie(context).delete() }
}

/**
 * Satu foto dan semua muka yang terbaca di dalamnya.
 *
 * Mukanya dicari sekali saja. Sesudah itu titik-titiknya ikut ke mana pun fotonya
 * digeser, jadi matanya tidak harus pas di garis untuk hasil yang benar.
 */
class FotoMuka(private val foto: Bitmap, private val pembaca: PembacaMuka) {
    /** Titik tiap muka dalam pixel fotonya, yang paling besar dulu. */
    private val muka: List<Jala> by lazy {
        val isi = IntArray(foto.width * foto.height).also { foto.getPixels(it, 0, foto.width, 0, 0, foto.width, foto.height) }
        pembaca.temukan(isi, foto.width, foto.height).mapNotNull { t ->
            val l = LetakFoto.dariMata(foto, PointF(t.xKiri, t.yKiri), PointF(t.xKanan, t.yKanan))
            pembaca.jala(potong(l), POTONGAN)?.lewat(balik(l))
        }
    }

    private fun balik(l: LetakFoto) = Matrix().also { l.matriks(foto, 1f).invert(it) }

    private fun Jala.lewat(m: Matrix) = Jala(isi.copyOf().also(m::mapPoints))

    /** Letak yang pas untuk muka terbesarnya; `null` kalau tidak ada muka yang terbaca. */
    fun letak(): LetakFoto? = muka.firstOrNull()?.let { j ->
        val (a, b) = j.mataKiri; val (c, d) = j.mataKanan
        val pas = LetakFoto.dariMata(foto, PointF(a, b), PointF(c, d))
        // Rambut atau hijab yang menjulang diberi tempat, asal fotonya memang sampai ke sana.
        generateSequence(pas) { it.digerakkan(0.5f, MukaPixel.Y_MATA, 0f, 0.02f, 0.93f, 0f, foto) }.take(4).firstOrNull { !terpotong(it) } ?: pas
    }

    /** Kepalanya masih berlanjut di atas tepi kotaknya. */
    private fun terpotong(l: LetakFoto): Boolean {
        val m = 24
        val potongan = potong(l)
        val u = pembaca.orang(potongan, POTONGAN, m)
        return (m / 4 until m * 3 / 4).count { u[it] > 0.5f && potongan[(it * 2 + 1) * POTONGAN / (m * 2)] ushr 24 == 255 } >= 3
    }

    /** Titik muka yang sedang di dalam kotak, dalam satuan kotak; `null` kalau tidak ada. */
    fun jala(l: LetakFoto): Jala? = muka.map { it.lewat(l.matriks(foto, 1f)) }.filter { j ->
        val (a, b) = j.mataKiri; val (c, d) = j.mataKanan
        hypot((a + c) / 2 - 0.5f, (b + d) / 2 - MukaPixel.Y_MATA) < 0.24f && c - a in 0.1f..0.5f
    }.minByOrNull { j -> val (a, b) = j.mataKiri; val (c, d) = j.mataKanan; hypot((a + c) / 2 - 0.5f, (b + d) / 2 - MukaPixel.Y_MATA) }

    /** [mulut] adalah tinggi mulutnya (0 sampai 1), hanya dipakai kalau titik mukanya tidak terbaca. */
    fun ubah(l: LetakFoto, suara: SuaraMuka, lonjong: Boolean, mulut: Float = MULUT): MukaPixel {
        val potongan = potong(l)
        val orang = if (lonjong) null else pembaca.orang(potongan, POTONGAN, MukaPixel.SISI)
        return PengubahMuka.ubah(potongan, POTONGAN, jala(l) ?: tebakan(mulut), orang, suara)
    }

    /** Muka rata-rata, ditarik supaya mulutnya di [mulut]. */
    private fun tebakan(mulut: Float): Jala {
        val y = MukaPixel.Y_MATA
        val kali = (mulut - y) / (pembaca.rata.y(Jala.BIBIR) - y)
        return pembaca.rata.ubah { a, b -> a to if (b > y) y + (b - y) * kali else b }
    }

    private fun potong(l: LetakFoto): IntArray {
        val b = Bitmap.createBitmap(POTONGAN, POTONGAN, Bitmap.Config.ARGB_8888)
        Canvas(b).drawBitmap(foto, l.matriks(foto, POTONGAN.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG))
        val isi = IntArray(POTONGAN * POTONGAN)
        b.getPixels(isi, 0, POTONGAN, 0, 0, POTONGAN, POTONGAN)
        b.recycle()
        return isi
    }

    companion object {
        private const val POTONGAN = 384
        const val MULUT = 0.76f
        const val MULUT_TERATAS = 0.66f
        const val MULUT_TERBAWAH = 0.86f
    }
}

/** Kamera bawaan HP, diminta membuka kamera depan. Game ini sendiri tidak memegang izin kamera. */
class AmbilSelfie : ActivityResultContract<Uri, Boolean>() {
    override fun createIntent(context: Context, input: Uri): Intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE)
        .putExtra(MediaStore.EXTRA_OUTPUT, input)
        .putExtra("android.intent.extras.CAMERA_FACING", 1)
        .putExtra("android.intent.extras.LENS_FACING_FRONT", 1)
        .putExtra("android.intent.extra.USE_FRONT_CAMERA", true)
        .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)

    override fun parseResult(resultCode: Int, intent: Intent?): Boolean = resultCode == android.app.Activity.RESULT_OK
}
