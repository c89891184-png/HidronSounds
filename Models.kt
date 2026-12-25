package com.nayron.hidronsounds.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class StickerItem(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val imagePath: String,
    val soundId: String? = null,
    val emojis: List<String> = listOf("🔊"),
    val overlayText: String = "",
    val borderWidthPx: Float = 8f,
    val borderColorHex: Long = 0xFFFFFFFF,
    val scale: Float = 1f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val effect: String = "NONE"
)

data class SoundItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val filePath: String,
    val mimeType: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val volume: Float = 1.0f,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = 10_000L
)

data class StickerPack(
    val identifier: String = "hidron_${UUID.randomUUID().toString().take(8)}",
    val name: String,
    val publisher: String = "nayron",
    val trayImagePath: String = "",
    val stickerIds: List<String> = emptyList(),
    val imageDataVersion: String = "1",
    val animatedStickerPack: Boolean = false,
    val exportedToWhatsApp: Boolean = false
)

data class WhatsAppCapability(
    val isInstalled: Boolean,
    val packageName: String?,
    val versionName: String?,
    val supportsSoundStickers: Boolean,
    val summary: String
)

data class AppState(
    val stickers: List<StickerItem> = emptyList(),
    val sounds: List<SoundItem> = emptyList(),
    val packs: List<StickerPack> = emptyList(),
    val preferSoundExport: Boolean = true,
    val autoWhiteStroke: Boolean = true,
    val defaultPublisher: String = "nayron",
    val statusMessage: String? = null
)

fun StickerPack.toContentsJson(
    stickers: List<StickerItem>,
    sounds: List<SoundItem>,
    includeSoundField: Boolean
): JSONObject {
    val packStickers = stickerIds.mapNotNull { id -> stickers.find { it.id == id } }
    val arr = JSONArray()
    packStickers.forEach { s ->
        val obj = JSONObject()
        obj.put("image_file", "${s.id}.webp")
        obj.put("emojis", JSONArray(s.emojis.ifEmpty { listOf("🔊") }))
        if (includeSoundField && s.soundId != null) {
            val snd = sounds.find { it.id == s.soundId }
            if (snd != null) {
                val ext = if (snd.filePath.endsWith(".m4a", true)) "m4a" else "opus"
                obj.put("sound_file", "${s.id}.$ext")
            }
        }
        arr.put(obj)
    }
    return JSONObject().apply {
        put("identifier", identifier)
        put("name", name.take(128))
        put("publisher", publisher.take(128))
        put("tray_image_file", "tray.png")
        put("image_data_version", imageDataVersion)
        put("avoid_cache", false)
        put("animated_sticker_pack", animatedStickerPack)
        put("stickers", arr)
    }
}
