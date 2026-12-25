package com.nayron.hidronsounds

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.nayron.hidronsounds.ui.navigation.Routes
import com.nayron.hidronsounds.ui.screens.*
import com.nayron.hidronsounds.ui.theme.HidronSoundsTheme
import com.nayron.hidronsounds.ui.viewmodels.HidronViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            HidronSoundsTheme {
                val nav = rememberNavController()
                val vm: HidronViewModel = viewModel()
                val state by vm.state.collectAsState()
                val capability by vm.capability.collectAsState()
                val draft by vm.draftSticker.collectAsState()
                val isRecording by vm.isRecording.collectAsState()

                NavHost(navController = nav, startDestination = Routes.SPLASH) {
                    composable(Routes.SPLASH) {
                        SplashScreen {
                            nav.navigate(Routes.HOME) {
                                popUpTo(Routes.SPLASH) { inclusive = true }
                            }
                        }
                    }
                    composable(Routes.HOME) {
                        HomeScreen(
                            stickerCount = state.stickers.size,
                            packCount = state.packs.size,
                            soundCount = state.sounds.size,
                            capability = capability,
                            statusMessage = state.statusMessage,
                            onClearMessage = { vm.setMessage(null) },
                            onCreateSticker = { nav.navigate(Routes.CREATE_STICKER) },
                            onMyStickers = { nav.navigate(Routes.MY_STICKERS) },
                            onMyPacks = { nav.navigate(Routes.MY_PACKS) },
                            onMySounds = { nav.navigate(Routes.MY_SOUNDS) },
                            onExportWhatsApp = { nav.navigate(Routes.EXPORT_WHATSAPP) },
                            onSettings = { nav.navigate(Routes.SETTINGS) }
                        )
                    }
                    composable(Routes.CREATE_STICKER) {
                        CreateStickerScreen(
                            draft = draft,
                            sounds = state.sounds,
                            onBack = { nav.popBackStack() },
                            onPickImage = { uri -> vm.setDraftUri(uri) },
                            onNameChange = { n -> vm.updateDraft { it.copy(name = n) } },
                            onOpenImageEditor = { nav.navigate(Routes.IMAGE_EDITOR) },
                            onOpenAudioEditor = { nav.navigate(Routes.AUDIO_EDITOR) },
                            onSelectSound = { sid -> vm.attachSoundToDraft(sid) },
                            onSaveSticker = { remBg ->
                                vm.saveDraftSticker(remBg)
                                nav.navigate(Routes.MY_STICKERS)
                            }
                        )
                    }
                    composable(Routes.IMAGE_EDITOR) {
                        ImageEditorScreen(
                            draft = draft,
                            onBack = { nav.popBackStack() },
                            onChange = { updated -> vm.updateDraft { updated } },
                            onApplySave = {
                                vm.saveDraftSticker(false)
                                nav.popBackStack()
                            }
                        )
                    }
                    composable(Routes.AUDIO_EDITOR) {
                        AudioEditorScreen(
                            sounds = state.sounds,
                            isRecording = isRecording,
                            onBack = { nav.popBackStack() },
                            onImportAudio = { uri -> vm.importSound(uri) },
                            onToggleRecord = { vm.toggleRecording() },
                            onPlay = { s -> vm.playSound(s) },
                            onAttachToDraft = { sid ->
                                vm.attachSoundToDraft(sid)
                                nav.popBackStack()
                            }
                        )
                    }
                    composable(Routes.MY_STICKERS) {
                        MyStickersScreen(
                            stickers = state.stickers,
                            onBack = { nav.popBackStack() },
                            onPlaySound = { s -> vm.playStickerSound(s) },
                            onEdit = { s ->
                                vm.loadStickerForEdit(s)
                                nav.navigate(Routes.IMAGE_EDITOR)
                            },
                            onDuplicate = { s -> vm.duplicateSticker(s) },
                            onDelete = { id -> vm.deleteSticker(id) }
                        )
                    }
                    composable(Routes.MY_PACKS) {
                        MyPacksScreen(
                            packs = state.packs,
                            onBack = { nav.popBackStack() },
                            onCreatePack = { name -> vm.createPack(name) },
                            onOpenPack = { id -> nav.navigate(Routes.packPreview(id)) }
                        )
                    }
                    composable(Routes.MY_SOUNDS) {
                        MySoundsScreen(
                            sounds = state.sounds,
                            onBack = { nav.popBackStack() },
                            onPlay = { s -> vm.playSound(s) },
                            onOpenAudioEditor = { nav.navigate(Routes.AUDIO_EDITOR) }
                        )
                    }
                    composable(
                        route = Routes.PACK_PREVIEW,
                        arguments = listOf(navArgument("packId") { type = NavType.StringType })
                    ) { backStack ->
                        val packId = backStack.arguments?.getString("packId").orEmpty()
                        val pack = state.packs.find { it.identifier == packId }
                        PackPreviewScreen(
                            pack = pack,
                            stickers = state.stickers,
                            onBack = { nav.popBackStack() },
                            onRename = { newName -> vm.renamePack(packId, newName) },
                            onToggleSticker = { sid -> vm.toggleStickerInPack(packId, sid) },
                            onMoveSticker = { idx, delta -> vm.moveStickerInPack(packId, idx, delta) },
                            onExport = { p -> vm.exportPackToWhatsApp(this@MainActivity, p) }
                        )
                    }
                    composable(Routes.EXPORT_WHATSAPP) {
                        ExportWhatsAppScreen(
                            packs = state.packs,
                            capability = capability,
                            onBack = { nav.popBackStack() },
                            onExportPack = { act, p, forceNoSound ->
                                vm.exportPackToWhatsApp(act, p, forceNoSound)
                            }
                        )
                    }
                    composable(Routes.SETTINGS) {
                        SettingsScreen(
                            preferSound = state.preferSoundExport,
                            autoStroke = state.autoWhiteStroke,
                            publisher = state.defaultPublisher,
                            capability = capability,
                            onBack = { nav.popBackStack() },
                            onSave = { s, st, pub -> vm.updateSettings(s, st, pub) }
                        )
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val vm = androidx.lifecycle.ViewModelProvider(this)[HidronViewModel::class.java]
        vm.refreshCapability()
    }
}
