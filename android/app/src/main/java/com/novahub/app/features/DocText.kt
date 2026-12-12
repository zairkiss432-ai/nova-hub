package com.novahub.app.features

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Extrae texto de .txt, imágenes (OCR) y PDF (texto vía OCR de las primeras páginas). */
object DocText {
    suspend fun ocr(bitmap: Bitmap): String = suspendCancellableCoroutine { cont ->
        val rec = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        rec.process(InputImage.fromBitmap(bitmap, 0))
            .addOnSuccessListener { if (cont.isActive) cont.resume(it.text) }
            .addOnFailureListener { if (cont.isActive) cont.resumeWithException(Exception("No se pudo reconocer el texto")) }
    }

    suspend fun read(ctx: Context, uri: Uri, maxPages: Int = 8): String {
        val mime = ctx.contentResolver.getType(uri) ?: ""
        return when {
            mime == "application/pdf" -> readPdf(ctx, uri, maxPages)
            mime.startsWith("image/") -> {
                val bmp = withContext(Dispatchers.IO) {
                    ctx.contentResolver.openInputStream(uri)!!.use { android.graphics.BitmapFactory.decodeStream(it) }
                } ?: throw Exception("No se pudo abrir la imagen")
                ocr(bmp)
            }
            else -> withContext(Dispatchers.IO) {
                ctx.contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() }.take(200000)
            }
        }
    }

    private suspend fun readPdf(ctx: Context, uri: Uri, maxPages: Int): String {
        val pfd = withContext(Dispatchers.IO) { ctx.contentResolver.openFileDescriptor(uri, "r") }
            ?: throw Exception("No se pudo abrir el PDF")
        val sb = StringBuilder()
        pfd.use {
            PdfRenderer(it).use { r ->
                for (i in 0 until minOf(r.pageCount, maxPages)) {
                    val bmp = withContext(Dispatchers.IO) {
                        r.openPage(i).use { p ->
                            val scale = 1.6f
                            val b = Bitmap.createBitmap((p.width * scale).toInt(), (p.height * scale).toInt(), Bitmap.Config.ARGB_8888)
                            b.eraseColor(Color.WHITE)
                            p.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            b
                        }
                    }
                    sb.append(ocr(bmp)).append("\n\n")
                    bmp.recycle()
                }
            }
        }
        return sb.toString().trim().ifEmpty { throw Exception("No se encontró texto en el documento") }
    }
}
