package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.ai.configureAppCheck
import com.example.projets.EditorScreen
import com.example.projets.EditorViewModel
import com.example.projets.HelpScreen
import com.example.projets.HomeScreen
import com.example.projets.LibraryScreen
import com.example.projets.VerifyLegendsScreen
import com.example.ui.theme.QuranCutTheme

object AppRoutes {
    const val HOME = "home"
    const val EDITOR = "editor"
    const val VERIFY = "verify"
    const val LIBRARY = "library"
    const val HELP = "help"
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // OBLIGATOIRE : configurer App Check avec l'Intent de lancement avant setContent et tout ViewModel
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            QuranCutTheme {
                QuranCutApp()
            }
        }
    }
}

@Composable
fun QuranCutApp(viewModel: EditorViewModel = viewModel()) {
    val navController = rememberNavController()
    val context = LocalContext.current

    val projects by viewModel.projects.collectAsStateWithLifecycle()
    val libraryItems by viewModel.libraryItems.collectAsStateWithLifecycle()
    val currentProject by viewModel.currentProject.collectAsStateWithLifecycle()
    val wordGroups by viewModel.wordGroupsByEvent.collectAsStateWithLifecycle()
    val playheadSec by viewModel.playheadSec.collectAsStateWithLifecycle()
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    val selection by viewModel.selection.collectAsStateWithLifecycle()
    val canUndo by viewModel.canUndo.collectAsStateWithLifecycle()
    val canRedo by viewModel.canRedo.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val exportState by viewModel.exportState.collectAsStateWithLifecycle()
    val aiState by viewModel.aiState.collectAsStateWithLifecycle()
    val isFetchingVerse by viewModel.isFetchingVerse.collectAsStateWithLifecycle()

    NavHost(navController = navController, startDestination = AppRoutes.HOME) {
        composable(AppRoutes.HOME) {
            HomeScreen(
                projects = projects,
                statusBanner = statusBanner,
                onClearBanner = { viewModel.clearBanner() },
                onCreateProject = { name ->
                    viewModel.createAndOpenProject(name) {
                        navController.navigate(AppRoutes.EDITOR)
                    }
                },
                onOpenProject = { id ->
                    viewModel.openProject(id) {
                        navController.navigate(AppRoutes.EDITOR)
                    }
                },
                onRenameProject = { id, newName -> viewModel.renameProject(id, newName) },
                onDeleteProject = { id -> viewModel.deleteProject(id) },
                onImportBackup = { uri -> viewModel.importProjectBackupUri(uri) },
                onShareBackup = { doc ->
                    context.startActivity(viewModel.buildProjectBackupShareIntent(doc))
                },
                onOpenLibrary = { navController.navigate(AppRoutes.LIBRARY) },
                onOpenHelp = { navController.navigate(AppRoutes.HELP) }
            )
        }

        composable(AppRoutes.EDITOR) {
            val activeDoc = currentProject
            if (activeDoc != null) {
                EditorScreen(
                    project = activeDoc,
                    libraryItems = libraryItems,
                    wordGroupsByEvent = wordGroups,
                    playheadSec = playheadSec,
                    isPlaying = isPlaying,
                    selection = selection,
                    canUndo = canUndo,
                    canRedo = canRedo,
                    statusBanner = statusBanner,
                    exportState = exportState,
                    aiState = aiState,
                    renderer = viewModel.renderer,
                    frameProvider = viewModel.frameProvider,
                    viewModel = viewModel,
                    onBackToHome = { navController.popBackStack(AppRoutes.HOME, inclusive = false) },
                    onOpenVerify = { navController.navigate(AppRoutes.VERIFY) }
                )
            }
        }

        composable(AppRoutes.VERIFY) {
            val activeDoc = currentProject
            VerifyLegendsScreen(
                events = activeDoc?.quranEvents.orEmpty(),
                isFetchingVerse = isFetchingVerse,
                isPlaying = isPlaying,
                statusBanner = statusBanner,
                onClearBanner = { viewModel.clearBanner() },
                onTogglePlayPause = { viewModel.togglePlayback() },
                onBack = { navController.popBackStack() },
                onAuditionEvent = { ev -> viewModel.auditionEvent(ev) },
                onShiftTiming = { id, ds, de -> viewModel.shiftEventTiming(id, ds, de) },
                onReloadFromAlQuran = { id, s, a -> viewModel.reloadEventFromAlQuranCloud(id, s, a) },
                onDeleteEvent = { id -> viewModel.deleteQuranEvent(id) },
                onMarkValidated = { id -> viewModel.markEventValidated(id) },
                onValidateAll = { viewModel.validateAllEvents() }
            )
        }

        composable(AppRoutes.LIBRARY) {
            LibraryScreen(
                items = libraryItems,
                onBack = { navController.popBackStack() },
                onAddItem = { uri, cat -> viewModel.addToPersonalLibrary(uri, cat) },
                onToggleFavorite = { item -> viewModel.toggleLibraryFavorite(item) },
                onDeleteItem = { id -> viewModel.deleteLibraryItem(id) }
            )
        }

        composable(AppRoutes.HELP) {
            HelpScreen(onBack = { navController.popBackStack() })
        }
    }
}
