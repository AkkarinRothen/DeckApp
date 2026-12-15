package com.deckapp.navigation

import com.deckapp.core.model.StartPage

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navDeepLink
import androidx.navigation.toRoute

import com.deckapp.feature.deck.*
import com.deckapp.feature.draw.*
import com.deckapp.feature.encounters.*
import com.deckapp.feature.encounters.EncounterListScreen
import com.deckapp.feature.importdeck.*
import com.deckapp.feature.library.*
import com.deckapp.feature.session.*
import com.deckapp.feature.settings.SettingsScreen
import com.deckapp.feature.npcs.*
import com.deckapp.feature.wiki.*
import com.deckapp.feature.tables.TableEditorScreen
import com.deckapp.feature.reference.*
import com.deckapp.feature.hexploration.*
import com.deckapp.feature.mythic.*
import com.deckapp.feature.dice.DiceRollerBottomSheet
import com.deckapp.core.ui.components.QuickNoteOverlay
import com.deckapp.core.ui.icons.DeckIcons
import com.deckapp.app.QuickNoteViewModel
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import com.deckapp.core.domain.usecase.GlobalSearchResultType

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeckAppNavHost(
    startPage: StartPage = StartPage.SESSIONS,
    startSessionId: Long? = null,
    quickNoteViewModel: QuickNoteViewModel = hiltViewModel()
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val returnSession by quickNoteViewModel.returnSession.collectAsStateWithLifecycle()
    val actionError by quickNoteViewModel.actionError.collectAsStateWithLifecycle()
    val appSnackbar = remember { SnackbarHostState() }
    LaunchedEffect(actionError) { actionError?.let { appSnackbar.showSnackbar(it); quickNoteViewModel.clearActionError() } }
    val returnToSession: (Long) -> Unit = { id ->
        if (!navController.popBackStack(SessionRoute(id), inclusive = false)) {
            navController.navigate(SessionRoute(id)) { launchSingleTop = true; restoreState = true }
        }
    }
    fun openFavorite(favorite: com.deckapp.core.domain.usecase.HomeFavorite, sessionId: Long? = null) {
        when (favorite.kind) {
            com.deckapp.core.domain.usecase.HomeFavoriteKind.DECK -> navController.navigate(DeckDetailRoute(favorite.id))
            com.deckapp.core.domain.usecase.HomeFavoriteKind.RANDOM_TABLE -> navController.navigate(RandomTableReadRoute(favorite.id, sessionId))
            com.deckapp.core.domain.usecase.HomeFavoriteKind.REFERENCE_TABLE -> navController.navigate(ReferenceReadRoute(favorite.id))
            com.deckapp.core.domain.usecase.HomeFavoriteKind.RULE -> navController.navigate(ReferenceReadRoute(favorite.id, isRule = true))
        }
    }
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val useNavigationRail = configuration.screenWidthDp >= 840 && configuration.screenHeightDp >= 480
    var showMoreNavigation by remember { mutableStateOf(false) }
    val hidePrimaryNavigation = currentDestination?.hasRoute(ImportRoute::class) == true ||
        currentDestination?.hasRoute(TableImportRoute::class) == true ||
        currentDestination?.hasRoute(SessionRoute::class) == true ||
        (!useNavigationRail && currentDestination?.hasRoute(CardViewRoute::class) == true)
    val selectedPrimary = when {
        currentDestination?.hasRoute(SessionListRoute::class) == true ||
            currentDestination?.hasRoute(SessionSetupRoute::class) == true ||
            currentDestination?.hasRoute(SessionHistoryRoute::class) == true ||
            currentDestination?.hasRoute(SessionPlannerRoute::class) == true ||
            currentDestination?.hasRoute(GlobalAnalyticsRoute::class) == true -> 0
        currentDestination?.hasRoute(LibraryRoute::class) == true ||
            currentDestination?.hasRoute(DeckDetailRoute::class) == true ||
            currentDestination?.hasRoute(CardEditorRoute::class) == true ||
            currentDestination?.hasRoute(CardViewRoute::class) == true -> 1
        currentDestination?.hasRoute(TablesListRoute::class) == true || currentDestination?.hasRoute(TableEditorRoute::class) == true || currentDestination?.hasRoute(RandomTableReadRoute::class) == true -> 2
        else -> 3
    }
    val onPrimarySelected: (Int) -> Unit = { index ->
        if (index == 3) showMoreNavigation = true
        else {
            val target: Any = when (index) { 0 -> SessionListRoute; 1 -> LibraryRoute; else -> TablesListRoute }
            navController.navigate(target) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    var showDiceRoller by remember { mutableStateOf(false) }
    val diceRollerSheetState = rememberModalBottomSheetState()

    var showMythicOracle by remember { mutableStateOf(false) }
    val mythicOracleSheetState = rememberModalBottomSheetState()
    var activeMythicSessionId by remember { mutableStateOf<Long?>(null) }

    var showGlobalSearch by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val globalSearchSheetState = rememberModalBottomSheetState()

    var showQuickNote by remember { mutableStateOf(false) }

    if (showMoreNavigation) AppMoreSheet(
        onDismiss = { showMoreNavigation = false },
        onSelect = { destination ->
            when (destination) {
                MoreDestination.SEARCH -> showGlobalSearch = true
                MoreDestination.DICE -> showDiceRoller = true
                MoreDestination.NOTE -> showQuickNote = true
                else -> {
                    val target: Any = when (destination) {
                        MoreDestination.HELP -> HelpRoute
                        MoreDestination.REFERENCES -> ReferenceListRoute
                        MoreDestination.NPCS -> NpcListRoute
                        MoreDestination.WIKI -> WikiRoute
                        MoreDestination.MAPS -> HexMapListRoute
                        MoreDestination.ENCOUNTERS -> EncounterListRoute
                        MoreDestination.MYTHIC -> MythicListRoute
                        MoreDestination.IMPORT -> ImportRoute
                        else -> SettingsRoute
                    }
                    navController.navigate(target) { launchSingleTop = true }
                }
            }
        }
    )

    if (showDiceRoller) {
        ModalBottomSheet(onDismissRequest = { showDiceRoller = false }, sheetState = diceRollerSheetState) {
            DiceRollerBottomSheet(onDismiss = { showDiceRoller = false })
        }
    }

    if (showMythicOracle) {
        // MythicOracleOverlay no existe
    }

    if (showGlobalSearch) {
        ModalBottomSheet(onDismissRequest = { showGlobalSearch = false }, sheetState = globalSearchSheetState) {
            GlobalSearchOverlay(
                onNavigateToResult = { result ->
                    when (result.type) {
                        GlobalSearchResultType.CARD -> navController.navigate(CardViewRoute(cardId = result.id))
                        GlobalSearchResultType.TABLE -> navController.navigate(ReferenceReadRoute(result.id))
                        GlobalSearchResultType.RANDOM_TABLE -> navController.navigate(RandomTableReadRoute(result.id, returnSession?.id))
                        GlobalSearchResultType.RULE -> navController.navigate(ReferenceReadRoute(result.id, isRule = true))
                        GlobalSearchResultType.MANUAL -> navController.navigate(ManualViewerRoute(manualId = result.id))
                        GlobalSearchResultType.NPC -> navController.navigate(NpcEditorRoute(npcId = result.id))
                        GlobalSearchResultType.WIKI -> navController.navigate(WikiEntryRoute(entryId = result.id))
                    }
                    showGlobalSearch = false
                },
                onDismiss = { showGlobalSearch = false }
            )
        }
    }

    if (showQuickNote) {
        QuickNoteOverlay(
            onDismiss = { showQuickNote = false },
            onSave = { content -> 
                val currentMythicId = if (currentDestination?.hasRoute(MythicSessionRoute::class) == true) {
                    backStackEntry?.toRoute<MythicSessionRoute>()?.sessionId
                } else activeMythicSessionId

                quickNoteViewModel.saveNote(content, mythicSessionId = currentMythicId)
                showQuickNote = false
            }
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(appSnackbar) },
        bottomBar = {
            Column {
                val consulting = currentDestination?.let { destination ->
                    destination.hasRoute(LibraryRoute::class) || destination.hasRoute(DeckDetailRoute::class) ||
                        destination.hasRoute(CardViewRoute::class) || destination.hasRoute(TablesListRoute::class) ||
                        destination.hasRoute(ReferenceListRoute::class) || destination.hasRoute(ReferenceReadRoute::class) ||
                        destination.hasRoute(RandomTableReadRoute::class) || destination.hasRoute(ManualViewerRoute::class)
                } == true
                if (consulting) returnSession?.let { session ->
                    Surface(tonalElevation = 3.dp) {
                        TextButton(onClick = { returnToSession(session.id) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                            Icon(Icons.Default.PlayArrow, null)
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text("Volver a mi partida", style = MaterialTheme.typography.labelLarge)
                                Text(session.name, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                            }
                        }
                    }
                }
                if (!hidePrimaryNavigation && !useNavigationRail) {
                    PrimaryNavigation(if (showMoreNavigation) 3 else selectedPrimary, false, onPrimarySelected)
                }
            }
        }
    ) { innerPadding ->
        // consumeWindowInsets: las pantallas hijas no deben volver a aplicar las barras del sistema.
        Box(Modifier.fillMaxSize().padding(innerPadding).consumeWindowInsets(innerPadding)) {
        if (!hidePrimaryNavigation && useNavigationRail) {
            PrimaryNavigation(if (showMoreNavigation) 3 else selectedPrimary, true, onPrimarySelected)
        }
        NavHost(
            navController = navController,
            startDestination = startSessionId?.let(::SessionRoute) ?: when (startPage) {
                StartPage.LIBRARY -> LibraryRoute
                StartPage.SESSIONS -> SessionListRoute
                StartPage.REFERENCES -> ReferenceListRoute
            },
            modifier = Modifier.fillMaxSize().padding(start = if (!hidePrimaryNavigation && useNavigationRail) 96.dp else 0.dp)
        ) {
            composable<LibraryRoute> {
                LibraryScreen(
                    onDeckClick = { id -> navController.navigate(DeckDetailRoute(deckId = id)) },
                    onImportClick = { navController.navigate(ImportRoute) },
                    onManageTags = { navController.navigate(TagManagerRoute) },
                    onAddToSession = { id -> navController.navigate(SessionSetupRoute(preselectedDeckId = id)) },
                    onEncounterLibrary = { navController.navigate(EncounterListRoute) },
                    onNpcLibrary = { navController.navigate(NpcListRoute) },
                    onWikiClick = { navController.navigate(WikiRoute) },
                    onReferenceClick = { navController.navigate(ReferenceListRoute) },
                    onHexplorationClick = { navController.navigate(HexMapListRoute) },
                    onShowDiceRoller = { showDiceRoller = true }
                )
            }

            composable<ImportRoute> {
                ImportScreen(
                    onBack = { navController.popBackStack() },
                    onImportSuccess = { id -> navController.navigate(DeckDetailRoute(id)) }
                )
            }

            composable<TagManagerRoute> {
                TagManagerScreen(onBack = { navController.popBackStack() })
            }

            composable<DeckDetailRoute> {
                val args = it.toRoute<DeckDetailRoute>()
                DeckDetailScreen(
                    onBack = { navController.popBackStack() },
                    onCardClick = { cardId -> navController.navigate(CardViewRoute(cardId = cardId)) },
                    onEditCard = { cardId -> navController.navigate(CardEditorRoute(cardId = cardId, deckId = args.deckId)) },
                    onAddCard = { deckId -> navController.navigate(CardEditorRoute(deckId = deckId)) }
                )
            }

            composable<SessionListRoute> {
                SessionListScreen(
                    onSessionClick = { id -> navController.navigate(SessionRoute(sessionId = id)) },
                    onNewSession = { navController.navigate(SessionSetupRoute()) },
                    onPlannerClick = { id -> navController.navigate(SessionPlannerRoute(sessionId = id)) },
                    onHistoryClick = { id -> navController.navigate(SessionHistoryRoute(sessionId = id)) },
                    onAnalyticsClick = { navController.navigate(GlobalAnalyticsRoute) },
                    onBrowseDecks = { onPrimarySelected(1) },
                    onImportContent = { navController.navigate(ImportRoute) },
                    onFavoriteOpen = { favorite -> openFavorite(favorite) },
                    onFavoriteUse = { favorite, sessionId ->
                        if (favorite.kind == com.deckapp.core.domain.usecase.HomeFavoriteKind.DECK) {
                            quickNoteViewModel.addDeckToSession(favorite.id, sessionId) { returnToSession(sessionId) }
                        } else openFavorite(favorite, sessionId)
                    }
                )
            }

            composable<TablesListRoute> {
                Column(Modifier.fillMaxSize()) {
                    TopAppBar(title = { Text("Tablas") })
                    com.deckapp.feature.tables.TablesTab(
                        sessionId = null,
                        onCreateTable = { navController.navigate(TableEditorRoute()) },
                        onEditTable = { id -> navController.navigate(TableEditorRoute(tableId = id)) },
                        onImportTable = { navController.navigate(TableImportRoute()) }
                    )
                }
            }

            composable<SessionHistoryRoute> {
                SessionHistoryScreen(
                    onBack = { navController.popBackStack() }
                )
            }

            composable<GlobalAnalyticsRoute> {
                GlobalAnalyticsScreen(
                    onBack = { navController.popBackStack() }
                )
            }

            composable<SessionRoute> {
                val args = it.toRoute<SessionRoute>()
                val sessionContext = androidx.compose.ui.platform.LocalContext.current
                LaunchedEffect(args.sessionId) { SessionLaunchHistory.record(sessionContext, args.sessionId) }
                SessionScreen(
                    onCardClick = { cardId, sessionId -> navController.navigate(CardViewRoute(cardId = cardId, sessionId = sessionId)) },
                    onSessionEnd = { navController.popBackStack() },
                    onNavigateTo = { route -> navController.navigate(route) },
                    onBrowseDeck = { deckId -> navController.navigate(DeckDetailRoute(deckId = deckId)) },
                    onCreateTable = { sessionId -> navController.navigate(TableEditorRoute(sessionId = sessionId)) },
                    onImportTable = { sessionId -> navController.navigate(TableImportRoute(sessionId = sessionId)) },
                    onEditTable = { id -> navController.navigate(TableEditorRoute(tableId = id)) },
                    onEditReferenceTable = { id -> navController.navigate(ReferenceTableEditorRoute(tableId = id)) },
                    onEditSystemRule = { id -> navController.navigate(RuleEditorRoute(ruleId = id)) },
                    onNewReferenceTable = { sys -> navController.navigate(ReferenceTableEditorRoute(prefilledSystem = sys)) },
                    onNewSystemRule = { sys -> navController.navigate(RuleEditorRoute(prefilledSystem = sys)) },
                    onShowDiceRoller = { showDiceRoller = true },
                    onShowMythicOracle = { showMythicOracle = true },
                    onHistoryClick = { id -> navController.navigate(SessionHistoryRoute(sessionId = id)) }
                )
            }
            
            composable<EncounterListRoute> {
                EncounterListScreen(
                    onEncounterClick = { id -> navController.navigate(EncounterEditorRoute(encounterId = id)) },
                    onStartEncounter = {},
                    onBack = { navController.popBackStack() }
                )
            }
            
            composable<EncounterEditorRoute> {
                val args = it.toRoute<EncounterEditorRoute>()
                EncounterEditorScreen(
                    onBack = { navController.popBackStack() }
                )
            }
            
            composable<NpcListRoute> {
                NpcListScreen(
                    onBack = { navController.popBackStack() },
                    onEditNpc = { id -> navController.navigate(NpcEditorRoute(npcId = id)) },
                    onAddNpc = { navController.navigate(NpcEditorRoute(npcId = 0L)) }
                )
            }
            
            composable<NpcEditorRoute> {
                NpcEditorScreen(
                    onBack = { navController.popBackStack() }
                )
            }
            
            composable<WikiRoute> {
                WikiHomeScreen(
                    onBack = { navController.popBackStack() },
                    onEntryClick = { id -> navController.navigate(WikiEntryRoute(entryId = id)) },
                    onAddEntry = { catId -> navController.navigate(WikiEntryRoute(categoryId = catId)) }
                )
            }
            
            composable<WikiEntryRoute> {
                WikiEntryEditorScreen(
                    onBack = { navController.popBackStack() }
                )
            }

            composable<TableImportRoute>(
                deepLinks = listOf(
                    navDeepLink { uriPattern = "deckapp://import/table?data={importData}" }
                )
            ) {
                val args = it.toRoute<TableImportRoute>()
                com.deckapp.feature.importdeck.table.TableImportScreen(
                    sessionId = args.sessionId,
                    importData = args.importData,
                    onBack = { navController.popBackStack() },
                    onNavigateToTable = { id -> navController.navigate(TableEditorRoute(tableId = id)) }
                )
            }

            composable<ReferenceListRoute> {
                ReferenceListScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onOpenTable = { id -> navController.navigate(ReferenceReadRoute(id)) },
                    onOpenRule = { id -> navController.navigate(ReferenceReadRoute(id, isRule = true)) },
                    onEditTable = { id -> navController.navigate(ReferenceTableEditorRoute(tableId = id)) },
                    onEditRule = { id -> navController.navigate(RuleEditorRoute(ruleId = id)) },
                    onOpenManual = { id -> navController.navigate(ManualViewerRoute(manualId = id)) },
                    onNewTable = { navController.navigate(ReferenceTableEditorRoute()) },
                    onNewRule = { navController.navigate(RuleEditorRoute()) }
                )
            }

            composable<ReferenceTableEditorRoute> {
                val args = it.toRoute<ReferenceTableEditorRoute>()
                ReferenceTableEditorScreen(
                    tableId = args.tableId, prefilledSystem = args.prefilledSystem,
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            composable<ReferenceReadRoute> {
                val args = it.toRoute<ReferenceReadRoute>()
                ReferenceReaderScreen(args.id, args.isRule, onBack = { navController.popBackStack() }, onEdit = {
                    if (args.isRule) navController.navigate(RuleEditorRoute(args.id))
                    else navController.navigate(ReferenceTableEditorRoute(args.id))
                })
            }

            composable<RandomTableReadRoute> {
                val args = it.toRoute<RandomTableReadRoute>()
                com.deckapp.feature.tables.TableReaderScreen(args.tableId, args.sessionId,
                    onBack = { navController.popBackStack() }, onEdit = { navController.navigate(TableEditorRoute(args.tableId, args.sessionId)) })
            }

            composable<TableEditorRoute> {
                TableEditorScreen(
                    onBack = { navController.popBackStack() }
                )
            }

            composable<RuleEditorRoute> {
                val args = it.toRoute<RuleEditorRoute>()
                RuleEditorScreen(
                    ruleId = args.ruleId,
                    prefilledSystem = args.prefilledSystem,
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            composable<ManualViewerRoute> {
                val args = it.toRoute<ManualViewerRoute>()
                ManualViewerScreen(
                    manualId = args.manualId,
                    onBack = { navController.popBackStack() }
                )
            }

            composable<HexMapListRoute> {
                HexMapListScreen(
                    onBack = { navController.popBackStack() },
                    onMapClick = { id -> navController.navigate(HexMapSessionRoute(mapId = id)) }
                )
            }

            composable<HexMapSessionRoute> {
                val args = it.toRoute<HexMapSessionRoute>()
                HexMapSessionScreen(
                    onBack = { navController.popBackStack() },
                    onNavigateToEncounter = { id -> navController.navigate(EncounterEditorRoute(encounterId = id)) },
                    onNavigateToEncounterList = { navController.navigate(EncounterListRoute) },
                    onShowMythicOracle = { 
                        activeMythicSessionId = null
                        showMythicOracle = true 
                    }
                )
            }

            composable<MythicListRoute> {
                MythicSessionListScreen(
                    onNavigateToSession = { id -> navController.navigate(MythicSessionRoute(sessionId = id)) }
                )
            }

            composable<MythicSessionRoute> {
                val args = it.toRoute<MythicSessionRoute>()
                MythicSessionScreen(
                    onBack = { navController.popBackStack() },
                    onShowDiceRoller = { showDiceRoller = true },
                    onNavigateToHelp = { /* TODO */ }
                )
            }

            composable<HelpRoute> { AppHelpScreen(onBack = { navController.popBackStack() }) }

            composable<SettingsRoute> {
                SettingsScreen()
            }

            // Rutas adicionales
            composable<CardViewRoute> {
                CardViewScreen(
                    onBack = { navController.popBackStack() },
                    onEdit = { id -> navController.navigate(CardEditorRoute(cardId = id, deckId = 0L)) }
                )
            }

            composable<CardEditorRoute> {
                CardEditorScreen(
                    onBack = { navController.popBackStack() },
                    onSaved = { navController.popBackStack() }
                )
            }

            composable<SessionSetupRoute> {
                SessionSetupScreen(
                    onBack = { navController.popBackStack() },
                    onSessionCreated = { id -> navController.navigate(SessionRoute(id)) }
                )
            }

            composable<SessionPlannerRoute> {
                SessionPlannerScreen(
                    onBack = { navController.popBackStack() }
                )
            }
        }
        }
    }
}
