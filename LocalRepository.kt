package com.nayron.hidronsounds.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class LocalRepository(private val context: Context) {

    private val rootDir: File by lazy {
        File(context.filesDir, "hidron_data").apply { mkdirs() }
    }
    val stickersDir: File by lazy { File(rootDir, "stickers").apply { mkdirs() } }
    val soundsDir: File by lazy { File(rootDir, "sounds").apply { mkdirs() } }
    val exportsDir: File by lazy { File(context.filesDir, "exports").apply { mkdirs() } }
    private val stateFile: File by lazy { File(rootDir, "state.json") }

    fun loadState(): AppState {
        if (!stateFile.exists()) return AppState()
        return runCatching {
            val json = JSONObject(stateFile.readText())
            val soundsJson = json.optJSONArray("sounds") ?: JSONArray()
            val sounds = (0 until soundsJson.length()).map { i ->
                val o = soundsJson.getJSONObject(i)
                SoundItem(
                    id = o.getString("id"),
                    title = o.getString("title"),
                    filePath = o.getString("filePath"),
                    mimeType = o.optString("mimeType", "audio/ogg"),
                    durationMs = o.optLong("durationMs", 0L),
                    sizeBytes = o.optLong("sizeBytes", 0L),
                    volume = o.optDouble("volume", 1.0).toFloat(),
                    trimStartMs = o.optLong("trimStartMs", 0L),
                    trimEndMs = o.optLong("trimEndMs", 10_000L)
                )
            }
            val stickersJson = json.optJSONArray("stickers") ?: JSONArray()
            val stickers = (0 until stickersJson.length()).map { i ->
                val o = stickersJson.getJSONObject(i)
                val emArr = o.optJSONArray("emojis") ?: JSONArray()
                val emojis = (0 until emArr.length()).map { emArr.getString(it) }
                StickerItem(
                    id = o.getString("id"),
                    name = o.getString("name"),
                    imagePath = o.getString("imagePath"),
                    soundId = o.optString("soundId").takeIf { it.isNotBlank() && it != "null" },
                    emojis = emojis.ifEmpty { listOf("🔊") },
                    overlayText = o.optString("overlayText", ""),
                    borderWidthPx = o.optDouble("borderWidthPx", 8.0).toFloat(),
                    borderColorHex = o.optLong("borderColorHex", 0xFFFFFFFF),
                    scale = o.optDouble("scale", 1.0).toFloat(),
                    offsetX = o.optDouble("offsetX", 0.0).toFloat(),
                    offsetY = o.optDouble("offsetY", 0.0).toFloat(),
                    effect = o.optString("effect", "NONE")
                )
            }
            val packsJson = json.optJSONArray("packs") ?: JSONArray()
            val packs = (0 until packsJson.length()).map { i ->
                val o = packsJson.getJSONObject(i)
                val idArr = o.optJSONArray("stickerIds") ?: JSONArray()
                StickerPack(
                    identifier = o.getString("identifier"),
                    name = o.getString("name"),
                    publisher = o.optString("publisher", "nayron"),
                    trayImagePath = o.optString("trayImagePath", ""),
                    stickerIds = (0 until idArr.length()).map { idArr.getString(it) },
                    imageDataVersion = o.optString("imageDataVersion", "1"),
                    animatedStickerPack = o.optBoolean("animatedStickerPack", false),
                    exportedToWhatsApp = o.optBoolean("exportedToWhatsApp", false)
                )
            }
            AppState(
                stickers = stickers,
                sounds = sounds,
                packs = packs,
                preferSoundExport = json.optBoolean("preferSoundExport", true),
                autoWhiteStroke = json.optBoolean("autoWhiteStroke", true),
                defaultPublisher = json.optString("defaultPublisher", "nayron")
            )
        }.getOrElse { AppState() }
    }

    fun saveState(state: AppState) {
        val root = JSONObject().apply {
            put("preferSoundExport", state.preferSoundExport)
            put("autoWhiteStroke", state.autoWhiteStroke)
            put("defaultPublisher", state.defaultPublisher)
            put("sounds", JSONArray().apply {
                state.sounds.forEach { s ->
                    put(JSONObject().apply {
                        put("id", s.id)
                        put("title", s.title)
                        put("filePath", s.filePath)
                        put("mimeType", s.mimeType)
                        put("durationMs", s.durationMs)
                        put("sizeBytes", s.sizeBytes)
                        put("volume", s.volume)
                        put("trimStartMs", s.trimStartMs)
                        put("trimEndMs", s.trimEndMs)
                    })
                }
            })
            put("stickers", JSONArray().apply {
                state.stickers.forEach { st ->
                    put(JSONObject().apply {
                        put("id", st.id)
                        put("name", st.name)
                        put("imagePath", st.imagePath)
                        put("soundId", st.soundId ?: JSONObject.NULL)
                        put("emojis", JSONArray(st.emojis))
                        put("overlayText", st.overlayText)
                        put("borderWidthPx", st.borderWidthPx)
                        put("borderColorHex", st.borderColorHex)
                        put("scale", st.scale)
                        put("offsetX", st.offsetX)
                        put("offsetY", st.offsetY)
                        put("effect", st.effect)
                    })
                }
            })
            put("packs", JSONArray().apply {
                state.packs.forEach { p ->
                    put(JSONObject().apply {
                        put("identifier", p.identifier)
                        put("name", p.name)
                        put("publisher", p.publisher)
                        put("trayImagePath", p.trayImagePath)
                        put("stickerIds", JSONArray(p.stickerIds))
                        put("imageDataVersion", p.imageDataVersion)
                        put("animatedStickerPack", p.animatedStickerPack)
                        put("exportedToWhatsApp", p.exportedToWhatsApp)
                    })
                }
            })
        }
        stateFile.writeText(root.toString())
    }
}
