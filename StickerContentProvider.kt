package com.nayron.hidronsounds.whatsapp

import android.content.ContentProvider
import android.content.ContentValues
import android.content.UriMatcher
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.nayron.hidronsounds.HidronApplication
import com.nayron.hidronsounds.data.toContentsJson
import java.io.File

class StickerContentProvider : ContentProvider() {

    private lateinit var authority: String
    private val matcher = UriMatcher(UriMatcher.NO_MATCH)

    override fun onCreate(): Boolean {
        val ctx = context ?: return false
        authority = "${ctx.packageName}.stickercontentprovider"
        matcher.addURI(authority, "metadata", METADATA)
        matcher.addURI(authority, "metadata/*", METADATA_ID)
        matcher.addURI(authority, "stickers/*/*", STICKERS)
        return true
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor? {
        val app = context?.applicationContext as? HidronApplication ?: return null
        val state = app.repository.loadState()
        val capability = WhatsAppStickerManager.detectCapability(app)
        val includeSound = state.preferSoundExport && capability.supportsSoundStickers

        return when (matcher.match(uri)) {
            METADATA -> {
                val cursor = MatrixCursor(
                    arrayOf(
                        "sticker_pack_identifier",
                        "sticker_pack_name",
                        "sticker_pack_publisher",
                        "tray_image_file",
                        "image_data_version",
                        "avoid_cache",
                        "animated_sticker_pack"
                    )
                )
                state.packs.filter { it.stickerIds.size in 3..30 }.forEach { pack ->
                    cursor.addRow(
                        arrayOf(
                            pack.identifier,
                            pack.name,
                            pack.publisher,
                            "tray.png",
                            pack.imageDataVersion,
                            0,
                            if (pack.animatedStickerPack) 1 else 0
                        )
                    )
                }
                cursor
            }
            METADATA_ID -> {
                val id = uri.lastPathSegment
                val pack = state.packs.find { it.identifier == id } ?: return null
                val cursor = MatrixCursor(
                    arrayOf(
                        "sticker_pack_identifier",
                        "sticker_pack_name",
                        "sticker_pack_publisher",
                        "tray_image_file",
                        "image_data_version",
                        "avoid_cache",
                        "animated_sticker_pack"
                    )
                )
                cursor.addRow(
                    arrayOf(
                        pack.identifier,
                        pack.name,
                        pack.publisher,
                        "tray.png",
                        pack.imageDataVersion,
                        0,
                        if (pack.animatedStickerPack) 1 else 0
                    )
                )
                cursor
            }
            STICKERS -> {
                val segments = uri.pathSegments
                val identifier = segments.getOrNull(1) ?: return null
                val pack = state.packs.find { it.identifier == identifier } ?: return null
                val json = pack.toContentsJson(state.stickers, state.sounds, includeSound)
                val cursor = MatrixCursor(
                    arrayOf(
                        "sticker_file_name",
                        "sticker_emojis",
                        "sticker_sound_file_name",
                        "contents_json"
                    )
                )
                pack.stickerIds.forEach { sid ->
                    val sticker = state.stickers.find { it.id == sid } ?: return@forEach
                    val sound = sticker.soundId?.let { id -> state.sounds.find { it.id == id } }
                    val soundFile = if (includeSound && sound != null) {
                        val ext = if (sound.filePath.endsWith(".m4a", true)) "m4a" else "opus"
                        "${sticker.id}.$ext"
                    } else null
                    cursor.addRow(
                        arrayOf(
                            "${sticker.id}.webp",
                            sticker.emojis.joinToString(","),
                            soundFile,
                            json.toString()
                        )
                    )
                }
                cursor
            }
            else -> null
        }
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
        val ctx = context ?: return null
        val app = ctx.applicationContext as? HidronApplication ?: return null
        val state = app.repository.loadState()
        val segments = uri.pathSegments
        if (segments.size < 3) return null
        val identifier = segments[1]
        val fileName = segments[2]
        val exportDir = File(app.repository.exportsDir, identifier)
        val target = File(exportDir, fileName)
        if (target.exists()) {
            return ParcelFileDescriptor.open(target, ParcelFileDescriptor.MODE_READ_ONLY)
        }
        val sticker = state.stickers.find { "${it.id}.webp" == fileName }
        if (sticker != null && File(sticker.imagePath).exists()) {
            return ParcelFileDescriptor.open(File(sticker.imagePath), ParcelFileDescriptor.MODE_READ_ONLY)
        }
        return null
    }

    override fun getType(uri: Uri): String? = when (matcher.match(uri)) {
        METADATA, METADATA_ID -> "vnd.android.cursor.dir/vnd.$authority.metadata"
        STICKERS -> "vnd.android.cursor.item/vnd.$authority.sticker"
        else -> null
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

    companion object {
        private const val METADATA = 1
        private const val METADATA_ID = 2
        private const val STICKERS = 3
    }
}
