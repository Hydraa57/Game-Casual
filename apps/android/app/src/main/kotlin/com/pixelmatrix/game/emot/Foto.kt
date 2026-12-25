package com.pixelmatrix.game.emot

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PointF
import android.media.FaceDetector
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.result.contract.ActivityResultContract
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import java.io.File
import kotlin.math.max
import kotlin.math.min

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

        /** Paskan titik di antara kedua mata ke garis mata, dan jaraknya ke jarak di kisi. */
        fun dariMata(foto: Bitmap, tengah: PointF, jarak: Float): LetakFoto {
            val s = (MukaPixel.MATA_KANAN - MukaPixel.MATA_KIRI) / MukaPixel.SISI / jarak
            return LetakFoto(0.5f + (foto.width / 2f - tengah.x) * s, MukaPixel.Y_MATA / MukaPixel.SISI + (foto.height / 2f - tengah.y) * s, s)
        }
    }
}

/** Membaca dan memotong foto. Semuanya di HP; tidak ada yang disimpan. */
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

    /** Cari mukanya dengan pendeteksi bawaan Android; `null` kalau tidak ketemu. */
    fun cariMuka(foto: Bitmap): LetakFoto? = runCatching {
        val s = min(1f, 480f / max(foto.width, foto.height))
        // Pendeteksinya menuntut lebar genap dan warna 16 bit.
        val w = max(2, (foto.width * s).toInt() and 1.inv())
        val h = max(2, (foto.height * s).toInt())
        val kecil = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565)
        Canvas(kecil).drawBitmap(foto, null, android.graphics.Rect(0, 0, w, h), Paint(Paint.FILTER_BITMAP_FLAG))
        val muka = arrayOfNulls<FaceDetector.Face>(4)
        FaceDetector(w, h, muka.size).findFaces(kecil, muka)
        kecil.recycle()
        val m = muka.filterNotNull().filter { it.confidence() > 0.3f }.maxByOrNull { it.eyesDistance() } ?: return null
        val tengah = PointF().also(m::getMidPoint)
        LetakFoto.dariMata(foto, PointF(tengah.x * foto.width / w, tengah.y * foto.height / h), m.eyesDistance() * foto.width / w)
    }.getOrNull()

    private const val POTONGAN = 256

    /** Potong sesuai letaknya, lalu ubah jadi muka pixel. */
    fun ubah(foto: Bitmap, letak: LetakFoto, suara: SuaraMuka, lonjong: Boolean, mulut: Int? = null): MukaPixel {
        val b = Bitmap.createBitmap(POTONGAN, POTONGAN, Bitmap.Config.ARGB_8888)
        val k = Canvas(b)
        // Yang di luar foto diberi warna rata supaya dikenali sebagai latar.
        k.drawColor(0xFF9A9AA2.toInt())
        k.drawBitmap(foto, letak.matriks(foto, POTONGAN.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        val isi = IntArray(POTONGAN * POTONGAN)
        b.getPixels(isi, 0, POTONGAN, 0, 0, POTONGAN, POTONGAN)
        b.recycle()
        return PengubahMuka.ubah(isi, POTONGAN, suara, lonjong, mulut)
    }

    // -------------------------------------------------------------- selfie

    private fun berkasSelfie(context: Context) = File(File(context.cacheDir, "foto").apply { mkdirs() }, "selfie.jpg")

    fun alamatSelfie(context: Context): Uri = FileProvider.getUriForFile(context, "${context.packageName}.berkas", berkasSelfie(context))

    /** Dibaca sekali, lalu berkasnya langsung dihapus. */
    fun bacaSelfie(context: Context): Bitmap? = try { baca(context, alamatSelfie(context)) } finally { buangSelfie(context) }

    fun buangSelfie(context: Context) { berkasSelfie(context).delete() }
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
