package com.putzplan.app.net

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.util.Base64
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Off-Main-Thread Bildverarbeitung für vollauflösende Kamera-Aufnahmen (FileProvider + TakePicture)
 * und Galerie-Auswahl: EXIF-Korrektur, speicherschonendes Downsampling bis max. 1280px ohne Upscaling
 * sowie Base64-Data-URL-Erzeugung für Mistral Vision.
 */
object BildKonverter {

    const val MAX_KANTE_PX = 1280
    const val JPEG_QUALITAET = 84

    fun erstelleKameraDateiUri(context: Context): Pair<Uri, File> {
        val ordner = File(context.cacheDir, "camera").apply { mkdirs() }
        val datei = File(ordner, "scan_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            datei
        )
        return uri to datei
    }

    fun bereinigeKameraCache(context: Context, maxAlterMs: Long = 24L * 3600_000L) {
        val ordner = File(context.cacheDir, "camera")
        if (!ordner.isDirectory) return
        val grenze = System.currentTimeMillis() - maxAlterMs
        ordner.listFiles()?.forEach { f ->
            if (f.isFile && f.lastModified() < grenze) {
                try {
                    f.delete()
                } catch (_: SecurityException) {
                    // Cache-Datei konnte nicht gelöscht werden — ignorieren
                }
            }
        }
    }

    suspend fun verarbeiteUri(
        context: Context,
        uri: Uri,
        maxKantePx: Int = MAX_KANTE_PX
    ): ByteArray? = withContext(Dispatchers.IO) {
        val raw = runCatching {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        }.getOrNull() ?: return@withContext null
        normalisiereBildBytes(raw, maxKantePx)
    }

    suspend fun verarbeiteDatei(
        datei: File,
        loeschenDanach: Boolean = true,
        maxKantePx: Int = MAX_KANTE_PX
    ): ByteArray? = withContext(Dispatchers.IO) {
        if (!datei.isFile || datei.length() == 0L) return@withContext null
        val raw = runCatching { datei.readBytes() }.getOrNull()
        if (loeschenDanach) {
            try {
                datei.delete()
            } catch (_: SecurityException) {
                // Temporäre Datei wird später über bereinigeKameraCache entfernt
            }
        }
        raw?.let { normalisiereBildBytes(it, maxKantePx) }
    }

    suspend fun normalisiereBitmap(
        bmp: Bitmap,
        maxKantePx: Int = MAX_KANTE_PX,
        qualitaet: Int = JPEG_QUALITAET
    ): ByteArray = withContext(Dispatchers.Default) {
        val (zielW, zielH) = berechneZielgroesse(bmp.width, bmp.height, maxKantePx)
        val skaliert = if (zielW != bmp.width || zielH != bmp.height) {
            Bitmap.createScaledBitmap(bmp, zielW, zielH, true)
        } else {
            bmp
        }
        try {
            val out = ByteArrayOutputStream()
            skaliert.compress(Bitmap.CompressFormat.JPEG, qualitaet, out)
            out.toByteArray()
        } finally {
            if (skaliert !== bmp) skaliert.recycle()
        }
    }

    suspend fun normalisiereBildBytes(
        bytes: ByteArray,
        maxKantePx: Int = MAX_KANTE_PX,
        qualitaet: Int = JPEG_QUALITAET
    ): ByteArray? = withContext(Dispatchers.Default) {
        if (bytes.isEmpty()) return@withContext null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

        val orientierung = runCatching {
            ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val opts = BitmapFactory.Options().apply {
            inSampleSize = berechneInSampleSize(bounds.outWidth, bounds.outHeight, maxKantePx)
        }
        val dekodiert = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            ?: return@withContext null

        val gedreht = wendeExifOrientierungAn(dekodiert, orientierung)
        if (gedreht !== dekodiert) dekodiert.recycle()

        val (zielW, zielH) = berechneZielgroesse(gedreht.width, gedreht.height, maxKantePx)
        val finalBmp = if (zielW != gedreht.width || zielH != gedreht.height) {
            Bitmap.createScaledBitmap(gedreht, zielW, zielH, true).also {
                if (it !== gedreht) gedreht.recycle()
            }
        } else {
            gedreht
        }

        try {
            val out = ByteArrayOutputStream()
            finalBmp.compress(Bitmap.CompressFormat.JPEG, qualitaet, out)
            out.toByteArray()
        } finally {
            finalBmp.recycle()
        }
    }

    suspend fun zuDataUrl(
        bytes: ByteArray,
        maxKantePx: Int = MAX_KANTE_PX
    ): String = withContext(Dispatchers.Default) {
        val normalisiert = normalisiereBildBytes(bytes, maxKantePx, JPEG_QUALITAET)
            ?: throw IllegalArgumentException("Bild konnte nicht dekodiert werden")
        val b64 = Base64.encodeToString(normalisiert, Base64.NO_WRAP)
        "data:image/jpeg;base64,$b64"
    }

    /** Reine Berechnungsfunktion (JVM-testbar): liefert Zweierpotenz-inSampleSize ohne zu starkes Runterskalieren. */
    fun berechneInSampleSize(srcBreite: Int, srcHoehe: Int, maxKantePx: Int = MAX_KANTE_PX): Int {
        if (srcBreite <= 0 || srcHoehe <= 0 || maxKantePx <= 0) return 1
        var sample = 1
        val maxSrc = max(srcBreite, srcHoehe)
        while (maxSrc / (sample * 2) >= maxKantePx) {
            sample *= 2
        }
        return sample
    }

    /** Reine Berechnungsfunktion (JVM-testbar): verkleinert proportional auf maxKantePx, skaliert niemals hoch. */
    fun berechneZielgroesse(srcBreite: Int, srcHoehe: Int, maxKantePx: Int = MAX_KANTE_PX): Pair<Int, Int> {
        if (srcBreite <= 0 || srcHoehe <= 0) return 1 to 1
        val maxSrc = max(srcBreite, srcHoehe)
        if (maxKantePx <= 0 || maxSrc <= maxKantePx) return srcBreite to srcHoehe
        val faktor = maxKantePx.toDouble() / maxSrc.toDouble()
        val w = (srcBreite * faktor).roundToInt().coerceAtLeast(1)
        val h = (srcHoehe * faktor).roundToInt().coerceAtLeast(1)
        return w to h
    }

    private fun wendeExifOrientierungAn(bmp: Bitmap, orientierung: Int): Bitmap {
        val matrix = Matrix()
        when (orientierung) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bmp
        }
        return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true)
    }
}
