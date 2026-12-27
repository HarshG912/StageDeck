package com.stagedeck.controller.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

data class RenderedSlide(
    val index: Int, // 1-indexed
    val file: File,
    val width: Int,
    val height: Int,
)

object PdfConverter {
    private const val MIN_SLIDE_WIDTH_PX = 1920
    private const val MAX_SLIDE_WIDTH_PX = 2560
    private const val WEBP_QUALITY = 82
    private const val SLIDES_CACHE_DIR = "stagedeck_slides"
    private const val SHARED_PDF_CACHE_DIR = "stagedeck_shared"

    suspend fun stageSharedPdf(
        context: Context,
        sourceUri: Uri,
    ): Pair<Uri, String> = withContext(Dispatchers.IO) {
        val displayName = getFileName(context, sourceUri)
        val sharedDir = File(context.cacheDir, SHARED_PDF_CACHE_DIR).apply {
            if (exists()) deleteRecursively()
            mkdirs()
        }
        val localFile = File(sharedDir, "shared_deck.pdf")

        context.contentResolver.openInputStream(sourceUri)?.use { input ->
            FileOutputStream(localFile).use { output ->
                input.copyTo(output)
            }
        } ?: throw IllegalStateException("Cannot read shared PDF file.")

        Uri.fromFile(localFile) to displayName
    }

    fun getFileName(context: Context, uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        return cursor.getString(idx) ?: "presentation.pdf"
                    }
                }
            }
        return uri.lastPathSegment ?: "presentation.pdf"
    }

    fun isPptxSelection(context: Context, uri: Uri): Boolean {
        val mime = context.contentResolver.getType(uri)?.lowercase().orEmpty()
        val name = getFileName(context, uri).lowercase()
        return mime.contains("powerpoint") ||
            mime.contains("presentationml") ||
            name.endsWith(".pptx") ||
            name.endsWith(".ppt")
    }

    suspend fun getPageCount(context: Context, pdfUri: Uri): Int = withContext(Dispatchers.IO) {
        val pfd = context.contentResolver.openFileDescriptor(pdfUri, "r")
            ?: throw IllegalStateException("Cannot open selected PDF file.")
        pfd.use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                renderer.pageCount
            }
        }
    }

    suspend fun convertPdfToWebpSlides(
        context: Context,
        pdfUri: Uri,
        sessionId: String,
        onProgress: (renderedCount: Int, totalCount: Int) -> Unit,
    ): List<RenderedSlide> = withContext(Dispatchers.IO) {
        val sessionDir = File(File(context.cacheDir, SLIDES_CACHE_DIR), sessionId).apply {
            mkdirs()
        }

        val pfd = context.contentResolver.openFileDescriptor(pdfUri, "r")
            ?: throw IllegalStateException("Cannot open selected PDF file.")

        val renderedSlides = mutableListOf<RenderedSlide>()

        pfd.use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                val pageCount = renderer.pageCount
                if (pageCount <= 0) {
                    throw IllegalStateException("The selected PDF has no pages.")
                }

                for (pageIndex in 0 until pageCount) {
                    val oneBasedIndex = pageIndex + 1
                    renderer.openPage(pageIndex).use { page ->
                        val sourceWidth = max(1, page.width)
                        val sourceHeight = max(1, page.height)
                        val targetWidth = sourceWidth.coerceIn(MIN_SLIDE_WIDTH_PX, MAX_SLIDE_WIDTH_PX)
                        val scale = targetWidth.toFloat() / sourceWidth.toFloat()
                        val targetHeight = max(1, (sourceHeight * scale).roundToInt())

                        val bitmap = Bitmap.createBitmap(
                            targetWidth,
                            targetHeight,
                            Bitmap.Config.ARGB_8888,
                        )

                        try {
                            // Render onto opaque white background so transparent PDFs project cleanly
                            val canvas = Canvas(bitmap)
                            canvas.drawColor(Color.WHITE)

                            page.render(
                                bitmap,
                                null,
                                null,
                                PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY,
                            )

                            val outFile = File(sessionDir, "slide_${oneBasedIndex}.webp")
                            FileOutputStream(outFile).use { fos ->
                                val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                    Bitmap.CompressFormat.WEBP_LOSSY
                                } else {
                                    @Suppress("DEPRECATION")
                                    Bitmap.CompressFormat.WEBP
                                }
                                if (!bitmap.compress(format, WEBP_QUALITY, fos)) {
                                    throw IllegalStateException("Failed to compress slide $oneBasedIndex to WebP.")
                                }
                            }

                            renderedSlides.add(
                                RenderedSlide(
                                    index = oneBasedIndex,
                                    file = outFile,
                                    width = targetWidth,
                                    height = targetHeight,
                                ),
                            )
                            onProgress(oneBasedIndex, pageCount)
                        } finally {
                            bitmap.recycle()
                        }
                    }
                }
            }
        }

        renderedSlides
    }

    fun getCachedSlideFile(context: Context, sessionId: String, slideIndex: Int): File {
        return File(File(File(context.cacheDir, SLIDES_CACHE_DIR), sessionId), "slide_${slideIndex}.webp")
    }

    fun clearCachedSlides(context: Context) {
        val rootDir = File(context.cacheDir, SLIDES_CACHE_DIR)
        if (rootDir.exists()) {
            rootDir.deleteRecursively()
        }
        val sharedDir = File(context.cacheDir, SHARED_PDF_CACHE_DIR)
        if (sharedDir.exists()) {
            sharedDir.deleteRecursively()
        }
    }
}
