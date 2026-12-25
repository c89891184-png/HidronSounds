package com.nayron.hidronsounds.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.Typeface
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import com.nayron.hidronsounds.data.SoundItem
import com.nayron.hidronsounds.data.StickerItem
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

class AudioEngine(private val context: Context) {
    private var player: MediaPlayer? = null
    private var recorder: MediaRecorder? = null
    private var currentRecordFile: File? = null

    fun playSound(filePath: String, volume: Float = 1f, onCompletion: () -> Unit = {}) {
        stop()
        val file = File(filePath)
        if (!file.exists()) return
        player = MediaPlayer().apply {
            setDataSource(file.absolutePath)
            setVolume(volume.coerceIn(0f, 1f), volume.coerceIn(0f, 1f))
            setOnCompletionListener {
                onCompletion()
                stop()
            }
            prepare()
            start()
        }
    }

    fun stop() {
        runCatching {
            player?.stop()
            player?.release()
        }
        player = null
    }

    fun startRecording(targetDir: File): File {
        stopRecording()
        val outFile = File(targetDir, "rec_${UUID.randomUUID().toString().take(8)}.m4a")
        val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        mr.apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setAudioSamplingRate(48000)
            setAudioEncodingBitRate(64000)
            setOutputFile(outFile.absolutePath)
            prepare()
            start()
        }
        recorder = mr
        currentRecordFile = outFile
        return outFile
    }

    fun stopRecording(): File? {
        val file = currentRecordFile
        runCatching {
            recorder?.stop()
            recorder?.release()
        }
        recorder = null
        currentRecordFile = null
        return file?.takeIf { it.exists() && it.length() > 0 }
    }

    fun importAudio(uri: Uri, targetDir: File, displayName: String? = null): SoundItem? {
        val id = UUID.randomUUID().toString()
        val rawName = displayName?.substringAfterLast('/') ?: "audio_${id.take(6)}"
        val ext = when {
            rawName.endsWith(".ogg", true) -> "ogg"
            rawName.endsWith(".opus", true) -> "opus"
            rawName.endsWith(".wav", true) -> "wav"
            rawName.endsWith(".m4a", true) -> "m4a"
            else -> "mp3"
        }
        val dest = File(targetDir, "$id.$ext")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(dest).use { output -> input.copyTo(output) }
        } ?: return null

        val retriever = MediaMetadataRetriever()
        val durationMs = runCatching {
            retriever.setDataSource(dest.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLong() ?: 3000L
        }.getOrDefault(3000L)
        retriever.release()

        return SoundItem(
            id = id,
            title = rawName.substringBeforeLast('.'),
            filePath = dest.absolutePath,
            mimeType = "audio/$ext",
            durationMs = durationMs,
            sizeBytes = dest.length(),
            trimStartMs = 0L,
            trimEndMs = minOf(durationMs, 10_000L)
        )
    }

    fun prepareWhatsAppCompatibleSound(sound: SoundItem, outDir: File, stickerId: String): File? {
        val src = File(sound.filePath)
        if (!src.exists()) return null
        val maxBytes = 256 * 1024
        val ext = if (src.extension.equals("opus", true)) "opus" else "m4a"
        val out = File(outDir, "$stickerId.$ext")
        src.copyTo(out, overwrite = true)
        return if (out.length() <= maxBytes) out else null
    }
}

object StickerRenderer {

    fun removeUniformBackground(bitmap: Bitmap, tolerance: Int = 34): Bitmap {
        val mutable = bitmap.copy(Bitmap.Config.ARGB_8888, true)
        val w = mutable.width
        val h = mutable.height
        val pixels = IntArray(w * h)
        mutable.getPixels(pixels, 0, w, 0, 0, w, h)
        val bg = pixels[0]
        val bgR = Color.red(bg)
        val bgG = Color.green(bg)
        val bgB = Color.blue(bg)
        for (i in pixels.indices) {
            val p = pixels[i]
            val dist = kotlin.math.abs(Color.red(p) - bgR) +
                kotlin.math.abs(Color.green(p) - bgG) +
                kotlin.math.abs(Color.blue(p) - bgB)
            if (dist <= tolerance * 3) {
                pixels[i] = Color.TRANSPARENT
            }
        }
        mutable.setPixels(pixels, 0, w, 0, 0, w, h)
        return mutable
    }

    fun renderSticker512WebP(
        sourceUri: Uri?,
        context: Context,
        sticker: StickerItem,
        outFile: File,
        removeBg: Boolean = false
    ): Boolean {
        val rawBitmap = sourceUri?.let { uri ->
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
        } ?: BitmapFactory.decodeFile(sticker.imagePath) ?: return false

        var working = if (removeBg) removeUniformBackground(rawBitmap) else rawBitmap.copy(Bitmap.Config.ARGB_8888, true)
        if (sticker.effect != "NONE") {
            val filtered = Bitmap.createBitmap(working.width, working.height, Bitmap.Config.ARGB_8888)
            val c = Canvas(filtered)
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            val cm = ColorMatrix()
            when (sticker.effect) {
                "GRAYSCALE" -> cm.setSaturation(0f)
                "VIVID" -> cm.setSaturation(1.7f)
                "CONTRAST" -> cm.set(
                    floatArrayOf(
                        1.4f, 0f, 0f, 0f, -30f,
                        0f, 1.4f, 0f, 0f, -30f,
                        0f, 0f, 1.4f, 0f, -30f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            }
            p.colorFilter = ColorMatrixColorFilter(cm)
            c.drawBitmap(working, 0f, 0f, p)
            working = filtered
        }

        val canvasBitmap = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(canvasBitmap)
        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)

        val targetSize = (390 * sticker.scale).toInt().coerceIn(120, 480)
        val scaled = Bitmap.createScaledBitmap(working, targetSize, targetSize, true)

        if (sticker.borderWidthPx > 0f) {
            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                colorFilter = PorterDuffColorFilter(sticker.borderColorHex.toInt(), PorterDuff.Mode.SRC_IN)
            }
            val r = sticker.borderWidthPx
            val cx = (512 - targetSize) / 2f + sticker.offsetX
            val cy = (512 - targetSize) / 2f + sticker.offsetY
            val offsets = listOf(-r to 0f, r to 0f, 0f to -r, 0f to r)
            offsets.forEach { (dx, dy) -> canvas.drawBitmap(scaled, cx + dx, cy + dy, strokePaint) }
        }

        val left = (512 - targetSize) / 2f + sticker.offsetX
        val top = (512 - targetSize) / 2f + sticker.offsetY
        canvas.drawBitmap(scaled, left, top, null)

        if (sticker.overlayText.isNotBlank()) {
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 44f
                typeface = Typeface.DEFAULT_BOLD
                textAlign = Paint.Align.CENTER
                setShadowLayer(8f, 0f, 3f, Color.BLACK)
            }
            canvas.drawText(sticker.overlayText.take(24), 256f, 476f, textPaint)
        }

        var quality = 90
        var bytes: ByteArray
        do {
            val baos = ByteArrayOutputStream()
            @Suppress("DEPRECATION")
            val fmt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                Bitmap.CompressFormat.WEBP
            }
            canvasBitmap.compress(fmt, quality, baos)
            bytes = baos.toByteArray()
            quality -= 10
        } while (bytes.size > 100 * 1024 && quality >= 30)

        outFile.parentFile?.mkdirs()
        FileOutputStream(outFile).use { it.write(bytes) }
        return outFile.exists()
    }

    fun renderTray96Png(sourceFile: File, outFile: File): Boolean {
        val bmp = BitmapFactory.decodeFile(sourceFile.absolutePath) ?: return false
        val tray = Bitmap.createScaledBitmap(bmp, 96, 96, true)
        outFile.parentFile?.mkdirs()
        FileOutputStream(outFile).use { out ->
            tray.compress(Bitmap.CompressFormat.PNG, 90, out)
        }
        return outFile.exists()
    }
}
