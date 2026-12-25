package com.nayron.hidronsounds.whatsapp

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.nayron.hidronsounds.data.SoundItem
import com.nayron.hidronsounds.data.StickerItem
import com.nayron.hidronsounds.data.StickerPack
import com.nayron.hidronsounds.data.WhatsAppCapability
import com.nayron.hidronsounds.data.toContentsJson
import com.nayron.hidronsounds.media.AudioEngine
import com.nayron.hidronsounds.media.StickerRenderer
import java.io.File

object WhatsAppStickerManager {

    const val ACTION_ENABLE_STICKER_PACK = "com.whatsapp.intent.action.ENABLE_STICKER_PACK"
    const val EXTRA_STICKER_PACK_ID = "sticker_pack_id"
    const val EXTRA_STICKER_PACK_AUTHORITY = "sticker_pack_authority"
    const val EXTRA_STICKER_PACK_NAME = "sticker_pack_name"
    const val REQUEST_CODE_ENABLE_PACK = 2026

    private val candidatePackages = listOf("com.whatsapp", "com.whatsapp.w4b")

    fun detectCapability(context: Context): WhatsAppCapability {
        val pm = context.packageManager
        val pkg = candidatePackages.firstOrNull { isPackageInstalled(pm, it) }
            ?: return WhatsAppCapability(
                isInstalled = false,
                packageName = null,
                versionName = null,
                supportsSoundStickers = false,
                summary = "WhatsApp no está instalado. Instala WhatsApp para importar paquetes."
            )
        val info = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(pkg, 0)
            }
        }.getOrNull()
        val versionName = info?.versionName ?: "desconocida"
        val supportsSound = isVersionAtLeast2_26_48_10(versionName)
        return WhatsAppCapability(
            isInstalled = true,
            packageName = pkg,
            versionName = versionName,
            supportsSoundStickers = supportsSound,
            summary = if (supportsSound) {
                "WhatsApp $versionName compatible con exportación de stickers y sonidos."
            } else {
                "WhatsApp $versionName: exportación estándar de stickers; comparte audios por separado."
            }
        )
    }

    private fun isPackageInstalled(pm: PackageManager, pkg: String): Boolean =
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(pkg, 0)
            }
            true
        }.getOrDefault(false)

    private fun isVersionAtLeast2_26_48_10(version: String): Boolean {
        val parts = version.split('.').mapNotNull { it.filter(Char::isDigit).toIntOrNull() }
        val min = listOf(2, 26, 48, 10)
        for (i in min.indices) {
            val cur = parts.getOrElse(i) { 0 }
            if (cur > min[i]) return true
            if (cur < min[i]) return false
        }
        return true
    }

    fun prepareExportBundle(
        context: Context,
        pack: StickerPack,
        allStickers: List<StickerItem>,
        allSounds: List<SoundItem>,
        exportsRoot: File,
        includeSoundField: Boolean
    ): Result<File> {
        val selected = pack.stickerIds.mapNotNull { id -> allStickers.find { it.id == id } }
        if (selected.size !in 3..30) {
            return Result.failure(
                IllegalArgumentException("WhatsApp exige entre 3 y 30 stickers por paquete (actual: ${selected.size}).")
            )
        }
        val bundleDir = File(exportsRoot, pack.identifier).apply {
            deleteRecursively()
            mkdirs()
        }
        val audioEngine = AudioEngine(context)

        selected.forEach { sticker ->
            val srcFile = File(sticker.imagePath)
            val destWebp = File(bundleDir, "${sticker.id}.webp")
            if (!StickerRenderer.renderSticker512WebP(null, context, sticker, destWebp, false)) {
                if (srcFile.exists()) srcFile.copyTo(destWebp, overwrite = true)
            }
            if (includeSoundField && sticker.soundId != null) {
                val sound = allSounds.find { it.id == sticker.soundId }
                if (sound != null) {
                    val prepared = audioEngine.prepareWhatsAppCompatibleSound(sound, bundleDir, sticker.id)
                    if (prepared == null) {
                        return Result.failure(
                            IllegalStateException("El audio '${sound.title}' excede 256 KB o no es compatible.")
                        )
                    }
                }
            }
        }

        val traySource = File(pack.trayImagePath).takeIf { it.exists() }
            ?: File(bundleDir, "${selected.first().id}.webp")
        val trayOut = File(bundleDir, "tray.png")
        if (!StickerRenderer.renderTray96Png(traySource, trayOut)) {
            return Result.failure(IllegalStateException("No se pudo generar tray.png (96×96)."))
        }

        val contentsJson = pack.toContentsJson(allStickers, allSounds, includeSoundField)
        File(bundleDir, "contents.json").writeText(contentsJson.toString(2))
        return Result.success(bundleDir)
    }

    fun launchAddStickerPackIntent(activity: Activity, pack: StickerPack, capability: WhatsAppCapability): Result<Unit> {
        val pkg = capability.packageName
            ?: return Result.failure(IllegalStateException("WhatsApp no está instalado."))
        val authority = "${activity.packageName}.stickercontentprovider"
        val intent = Intent(ACTION_ENABLE_STICKER_PACK).apply {
            setPackage(pkg)
            putExtra(EXTRA_STICKER_PACK_ID, pack.identifier)
            putExtra(EXTRA_STICKER_PACK_AUTHORITY, authority)
            putExtra(EXTRA_STICKER_PACK_NAME, pack.name)
        }
        return runCatching {
            @Suppress("DEPRECATION")
            activity.startActivityForResult(intent, REQUEST_CODE_ENABLE_PACK)
        }
    }
}
