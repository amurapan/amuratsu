package org.skepsun.kototoro.main.ui

import org.skepsun.kototoro.search.discovery.libraryContent
import org.skepsun.kototoro.parsers.util.runCatchingCancellable
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.withResumed
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.skepsun.kototoro.R
import org.skepsun.kototoro.backups.domain.BackupStartupCoordinator
import org.skepsun.kototoro.browser.AdListUpdateWorker
import org.skepsun.kototoro.core.nav.router
import org.skepsun.kototoro.core.nav.SystemInstallLauncherHost
import org.skepsun.kototoro.core.os.VoiceInputContract
import org.skepsun.kototoro.core.parser.ContentDataRepository
import org.skepsun.kototoro.core.parser.ContentLinkResolver
import org.skepsun.kototoro.core.prefs.AppSettings
import org.skepsun.kototoro.core.prefs.observeAsFlow
import org.skepsun.kototoro.core.ui.BaseComposeActivity
import org.skepsun.kototoro.core.ui.widgets.BottomNavState
import org.skepsun.kototoro.core.util.FoldableUtils
import org.skepsun.kototoro.core.util.ext.animatorDurationScale
import org.skepsun.kototoro.core.util.ext.observe
import org.skepsun.kototoro.core.util.ext.observeEvent
import org.skepsun.kototoro.details.service.ContentPrefetchService
import org.skepsun.kototoro.tracking.discovery.domain.EntityType
import org.skepsun.kototoro.explore.data.SourcePresetsRepository
import org.skepsun.kototoro.explore.ui.model.BrowseGroupTab
import org.skepsun.kototoro.explore.ui.model.SourceTag
import org.skepsun.kototoro.extensions.install.ExtensionInstallService
import org.skepsun.kototoro.history.data.HistoryRepository
import org.skepsun.kototoro.home.ui.compose.homeMediaKind
import org.skepsun.kototoro.reader.ui.ReaderState
import org.skepsun.kototoro.local.ui.LocalIndexUpdateWorker
import org.skepsun.kototoro.local.ui.LocalStorageCleanupWorker
import org.skepsun.kototoro.main.ui.compose.ComposeAppNavBarDelegator
import org.skepsun.kototoro.main.ui.compose.KototoroApp
import org.skepsun.kototoro.main.ui.compose.MainAppState
import org.skepsun.kototoro.parsers.model.Content
import org.skepsun.kototoro.parsers.model.ContentType
import org.skepsun.kototoro.search.domain.ALL_SEARCH_CONTENT_KINDS
import org.skepsun.kototoro.search.domain.ALL_SOURCE_TYPES
import org.skepsun.kototoro.search.domain.AdvancedSearchParams
import org.skepsun.kototoro.search.domain.SearchContentKind
import org.skepsun.kototoro.search.domain.SearchKind
import org.skepsun.kototoro.search.domain.sourceTypesFromTags
import org.skepsun.kototoro.search.ui.compose.SearchNavigationRequest
import org.skepsun.kototoro.search.ui.suggestion.SearchSuggestionViewModel
import org.skepsun.kototoro.search.ui.suggestion.SearchSuggestionState
import org.skepsun.kototoro.space.ui.SpaceViewModel
import org.skepsun.kototoro.space.ui.SpaceNavigationSessionUiState
import org.skepsun.kototoro.space.ui.SpaceNavigationSessionViewModel
import org.skepsun.kototoro.space.ui.ImmersiveSpaceSessionRegistry
import org.skepsun.kototoro.space.ui.SpaceAction
import org.skepsun.kototoro.space.ui.SpaceResumeUiState
import org.skepsun.kototoro.space.ui.SpaceResumeViewModel
import org.skepsun.kototoro.space.ui.SpaceUiState
import org.skepsun.kototoro.space.ui.SpaceTransitionCurtainController
import org.skepsun.kototoro.space.domain.SpaceFeatureFlagsRepository
import org.skepsun.kototoro.space.domain.SpaceId
import org.skepsun.kototoro.space.domain.SpaceSessionSnapshot
import org.skepsun.kototoro.space.domain.SpaceRepository
import org.skepsun.kototoro.space.data.SpaceRoutePreferencesController
import org.skepsun.kototoro.space.data.SpaceSourcePresetController
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : BaseComposeActivity(), SystemInstallLauncherHost {

    companion object {
        const val EXTRA_RESUME_SPACE_ID = "main_activity.resume_space_id"
        const val EXTRA_RESTORE_IMMERSIVE_SPACE_ID = "main_activity.restore_immersive_space_id"
        internal const val EXTRA_WIDGET_RESUME = "main_activity.widget_resume"
    }

    @Inject
    lateinit var installService: ExtensionInstallService

    private val systemInstallLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        if (::installService.isInitialized) {
            installService.onInstallerActivityReturned()
        }
    }

    override fun launchSystemInstall(intent: Intent) {
        runCatching { systemInstallLauncher.launch(intent) }.onFailure { error ->
            if (::installService.isInitialized) {
                installService.onInstallerActivityReturned()
            }
            Toast.makeText(
                this,
                getString(R.string.welcome_install_system_launch_failed, error.message.orEmpty()),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    @Inject
    lateinit var spaceRoutePreferencesController: SpaceRoutePreferencesController

    @Inject
    lateinit var spaceSourcePresetController: SpaceSourcePresetController

    @Inject
    lateinit var spaceRepository: SpaceRepository

    @Inject
    lateinit var immersiveSpaceSessionRegistry: ImmersiveSpaceSessionRegistry

    @Inject
    lateinit var spaceFeatureFlagsRepository: SpaceFeatureFlagsRepository

    @Inject
    lateinit var spaceTransitionCurtainController: SpaceTransitionCurtainController

    @Inject
    lateinit var settings: AppSettings

    @Inject
    lateinit var backupStartupCoordinator: BackupStartupCoordinator

    @Inject
    lateinit var sourcePresetsRepository: SourcePresetsRepository

    @Inject
    lateinit var contentDataRepository: ContentDataRepository

    @Inject
    lateinit var historyRepository: HistoryRepository

    @Inject
    lateinit var librarySearchQueries: org.skepsun.kototoro.search.domain.LibrarySearchQueries

    private val spaceViewModel by viewModels<SpaceViewModel>()
    private val spaceNavigationSessionViewModel by viewModels<SpaceNavigationSessionViewModel>()
    private val spaceResumeViewModel by viewModels<SpaceResumeViewModel>()

    @Inject
    lateinit var pageSaveHelperFactory: org.skepsun.kototoro.reader.ui.PageSaveHelper.Factory

    private val viewModel by viewModels<MainViewModel>()
    private val searchSuggestionViewModel by viewModels<SearchSuggestionViewModel>()
    private lateinit var pageSaveHelper: org.skepsun.kototoro.reader.ui.PageSaveHelper
    private val voiceInputLauncher = registerForActivityResult(VoiceInputContract()) { result ->
        val query = result?.trim().orEmpty()
        if (query.isNotEmpty()) {
            topBarController.updateSearchQuery(query)
        }
    }

    private var isFoldUnfolded = false
    private var spaceResumeObserverInstalled = false
    private val navStateFlow = MutableStateFlow(BottomNavState())
    private lateinit var composeNavBarDelegator: ComposeAppNavBarDelegator

    private lateinit var topBarController: MainChromeController


    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        syncSpaceRuntime()
        pageSaveHelper = pageSaveHelperFactory.create(this)
        topBarController = MainChromeController(
            settings = settings,
            searchSuggestionViewModel = searchSuggestionViewModel,
            decorViewProvider = { window.decorView },
        )
        topBarController.restoreSearchQuery(savedInstanceState?.getString(STATE_TOP_BAR_QUERY).orEmpty())
        topBarController.applyConfiguredLanguagePreset()

        composeNavBarDelegator = ComposeAppNavBarDelegator(navStateFlow)

        lifecycleScope.launch {
            viewModel.navigationItems
                .collect { items ->
                    composeNavBarDelegator.setupMenu(items)
                }
        }
        lifecycleScope.launch {
            settings.observeAsFlow(AppSettings.KEY_NAV_LABELS) { isNavLabelsVisible }
                .collect { isVisible ->
                    composeNavBarDelegator.showLabels = isVisible
                }
        }

        viewModel.feedCounter.observe(this) { count ->
            if (count > 0) {
                composeNavBarDelegator.setBadgeNumber(R.id.nav_feed, count)
            } else {
                composeNavBarDelegator.clearBadge(R.id.nav_feed)
            }
        }

        setComposeContent {
            val suggestionState by searchSuggestionViewModel.suggestionState.collectAsStateWithLifecycle(
                initialValue = SearchSuggestionState(),
            )
            val searchLanguagePresetId by searchSuggestionViewModel.languagePresetId.collectAsStateWithLifecycle()
            val appUpdate by viewModel.appUpdate.collectAsStateWithLifecycle(initialValue = null)
            val isIncognitoModeEnabled by viewModel.isIncognitoModeEnabled.collectAsStateWithLifecycle()
            val isResumeEnabled by viewModel.isResumeEnabled.collectAsStateWithLifecycle()
            val sourcePresets by sourcePresetsRepository.observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
            val lastReadContent by viewModel.lastReadContent.collectAsStateWithLifecycle()
            val backgroundArtwork by viewModel.backgroundArtwork.collectAsStateWithLifecycle()
            val spaceFlags by spaceFeatureFlagsRepository.flags.collectAsStateWithLifecycle()
            val spaceEnabled = spaceFlags.entitySpaceEnabled
            val spaceUiState by if (spaceEnabled) {
                spaceViewModel.uiState.collectAsStateWithLifecycle()
            } else {
                remember { mutableStateOf(SpaceUiState()) }
            }
            val spaceNavigationSessionUiState by if (spaceEnabled) {
                spaceNavigationSessionViewModel.uiState.collectAsStateWithLifecycle()
            } else {
                remember {
                    mutableStateOf(SpaceNavigationSessionUiState())
                }
            }
            val spaceResumeUiState by if (spaceEnabled) {
                spaceResumeViewModel.uiState.collectAsStateWithLifecycle()
            } else {
                remember { mutableStateOf(SpaceResumeUiState()) }
            }
            // This state bridges tasks and must remain current while MainActivity is stopped;
            // lifecycle-gated collection would expose a stale IDLE frame when the task returns.
            val spaceTransitionState by spaceTransitionCurtainController.state.collectAsStateWithLifecycle()
            val mainTransitionSuppressionTarget by immersiveSpaceSessionRegistry
                .mainTransitionSuppressionTarget
                .collectAsStateWithLifecycle()
            CompositionLocalProvider(LocalMainChromeController provides topBarController) {
            KototoroApp(
                mainAppState = MainAppState(
                    appSettings = settings,
                    navStateFlow = navStateFlow,
                    pageSaveHelper = pageSaveHelper,
                    lastReadContent = lastReadContent,
                    backgroundArtwork = backgroundArtwork,
                    searchSuggestionState = suggestionState,
                    onRetrySearchSuggestions = searchSuggestionViewModel::retrySuggestions,
                    onSearchSourceToggle = searchSuggestionViewModel::onSourceToggle,
                    librarySearchQueries = librarySearchQueries,
                    onSearchLibraryScopeChange = searchSuggestionViewModel::setLibraryScope,
                    onApplyLibrarySearch = { scope, query ->
                        librarySearchQueries.set(scope, query)
                        if (query.isNotBlank()) {
                            searchSuggestionViewModel.saveQuery(query.trim())
                        }
                    },
                    onQueryChanged = topBarController::updateSearchQuery,
                    onSearch = { query -> submitSearch(query) },
                    initialSearchKind = SearchKind.SIMPLE,
                    initialSearchSourceTypes = searchSuggestionViewModel.getSourceTypes(),
                    initialSearchContentKinds = searchSuggestionViewModel.getContentKinds(),
                    searchLanguagePresetId = searchLanguagePresetId,
                    onSearchLanguagePresetSelected = searchSuggestionViewModel::setLanguagePresetId,
                    onSearchWithOptions = ::submitSearchWithOptions,
                    onSearchOverlaySourceTypesChange = searchSuggestionViewModel::setSourceTypes,
                    onSearchOverlayContentKindsChange = searchSuggestionViewModel::setContentKinds,
                    onSearchOverlayDismiss = topBarController::syncSearchSuggestionFilters,
                    query = topBarController.searchQuery,
                    isResumeEnabled = isResumeEnabled,
                    onResumeClick = viewModel::openLastReader,
                    spaceUiState = spaceUiState,
                    spaceTransitionState = spaceTransitionState,
                    onSpaceTransitionCovered = spaceTransitionCurtainController::reveal,
                    onSpaceCurtainCoverFinished = spaceTransitionCurtainController::markCovered,
                    onSpaceCurtainRevealFinished = spaceTransitionCurtainController::markRevealFinished,
                    onSpaceAction = if (spaceEnabled) {
                        { action ->
                            when (action) {
                                SpaceAction.OpenSwitcher,
                                SpaceAction.DismissSwitcher -> spaceViewModel.onAction(action)
                                is SpaceAction.SelectSpace -> {
                                    selectSpaceAndRestoreImmersiveSession(action.spaceId)
                                }
                            }
                        }
                    } else {
                        {}
                    },
                    spaceNavigationSessionUiState = spaceNavigationSessionUiState,
                    onSpaceSessionChanged = if (spaceEnabled) {
                        { snapshot: SpaceSessionSnapshot -> spaceNavigationSessionViewModel.save(snapshot) }
                    } else {
                        { _: SpaceSessionSnapshot -> }
                    },
                    spaceTransitionSuppressionTarget = mainTransitionSuppressionTarget,
                    onSpaceTransitionSuppressionConsumed =
                        immersiveSpaceSessionRegistry::completeMainTransitionSuppression,
                    spaceResumeUiState = spaceResumeUiState,
                    onSpaceResume = if (spaceEnabled) {
                        { spaceId ->
                            spaceViewModel.onAction(SpaceAction.DismissSwitcher)
                            if (immersiveSpaceSessionRegistry.hasActiveSession(spaceId)) {
                                selectSpaceAndRestoreImmersiveSession(spaceId)
                            } else {
                                spaceResumeViewModel.resume(spaceId)
                            }
                        }
                    } else {
                        {}
                    },
                    onContentSuggestionClick = { content ->
                        router.openResolvedDetails(content)
                    },
                    onLocalEntitySuggestionClick = { suggestion ->
                        router.openResolvedDetails(suggestion.representative)
                    },
                    onTrackingEntitySuggestionClick = { entity ->
                        when (entity.entityType) {
                            EntityType.WORK -> router.openTrackingSiteDetails(
                                service = entity.service,
                                remoteId = entity.remoteId,
                                url = entity.url,
                            )
                            EntityType.PERSON,
                            EntityType.CHARACTER,
                            EntityType.ORGANIZATION,
                            -> router.openTrackingEntityDetails(
                                service = entity.service,
                                entityType = entity.entityType,
                                remoteId = entity.remoteId,
                                name = entity.name,
                                altName = entity.altName,
                                coverUrl = entity.coverUrl,
                                url = entity.url,
                            )
                        }
                    },
                    onTagSuggestionClick = { tag ->
                        submitSearch(tag.title, SearchKind.TAG)
                    },
                    onSourceSuggestionClick = { source ->
                        this.router.openList(source, null, null)
                    },
                    onAuthorSuggestionClick = { author ->
                        submitSearch(author, SearchKind.AUTHOR)
                    },
                    onDeleteQuery = searchSuggestionViewModel::deleteQuery,
                    onVoiceInput = {
                        try {
                            voiceInputLauncher.launch(null)
                        } catch (e: Exception) {
                            android.widget.Toast.makeText(this@MainActivity, R.string.voice_search, android.widget.Toast.LENGTH_SHORT).show()
                            e.printStackTrace()
                        }
                    },
                    onOpenListOptions = {
                        this.router.showListConfigSheet(org.skepsun.kototoro.list.ui.config.ListConfigSection.General)
                    },
                    onHomeDisplayOptionsClick = {
                        this.router.showHomeSectionsConfigSheet()
                    },
                    onSettingsClick = {
                        this.router.openSettings()
                    },
                    onHelpClick = {
                        this.router.openAbout()
                    },
                    onSourceSettingsClick = {
                        this.router.openSourcesSettings()
                    },
                    onManageSourcesClick = {
                        this.router.openManageSources()
                    },
                    onGlobalTagBlacklistClick = {
                        this.router.openGlobalTagBlacklist()
                    },
                    onTrackingAccountsClick = {
                        this.router.openTrackingAccountsSettings()
                    },
                    isAppUpdateAvailable = appUpdate != null,
                    onAppUpdateClick = {
                        this.router.openAppUpdate()
                    },
                    isIncognitoModeEnabled = isIncognitoModeEnabled,
                    onIncognitoToggle = {
                        viewModel.setIncognitoMode(!isIncognitoModeEnabled)
                    },
                    onTopBarHeightChanged = { height ->
                        if (topBarController.topBarHeightPx != height) {
                            topBarController.topBarHeightPx = height
                            viewModel.setTopBarHeightPx(height)
                        }
                    },
                    onBottomNavHeightChanged = { height ->
                        if (topBarController.bottomNavHeightPx != height) {
                            topBarController.bottomNavHeightPx = height
                            viewModel.setBottomNavHeightPx(height)
                        }
                    },
                    onContentInsetsChanged = { topInset, bottomInset ->
                        if (topBarController.containerTopInsetPx != topInset || topBarController.containerBottomInsetPx != bottomInset) {
                            topBarController.containerTopInsetPx = topInset
                            topBarController.containerBottomInsetPx = bottomInset
                            viewModel.setContentInsetsPx(topInset, bottomInset)
                        }
                    },
                    onNavDestinationChanged = { itemId ->
                        composeNavBarDelegator.syncSelectedItem(itemId)
                    },
                    pendingSearchNavigation = topBarController.searchNavigationRequest,
                    onSearchNavigationHandled = topBarController::consumeSearchNavigation,
                    isLanguagePresetFilterVisible = topBarController.isLanguagePresetFilterVisible,
                    languagePresetEntries = sourcePresets,
                    onLanguagePresetSelected = { presetId ->
                        settings.activeSourcePresetId = presetId
                    },
                    onManageLanguagePresets = router::openSourcePresets,
                    selectedContentType = topBarController.activeFilterContentType,
                    enabledContentTypes = topBarController.enabledContentTypes,
                    isContentTypeFilterVisible = topBarController.isContentTypeFilterVisible,
                    onContentTypeSelected = { type ->
                        if (type == null || type in topBarController.enabledContentTypes) {
                            val tab = when (type) {
                                ContentType.NOVEL -> BrowseGroupTab.Novel
                                ContentType.VIDEO -> BrowseGroupTab.Video
                                ContentType.MANGA -> BrowseGroupTab.Content
                                else -> BrowseGroupTab.All
                            }
                            topBarController.currentFilterCallback?.onContentTypeSelected(tab)
                            topBarController.refreshFilters()
                        }
                    },
                    selectedSourceTags = topBarController.activeFilterSourceTags,
                    sourceTagEntries = topBarController.availableSourceTags,
                    enabledSourceTags = topBarController.enabledSourceTags,
                    isSourceTagFilterVisible = topBarController.isSourceTagFilterVisible,
                    onSourceTagFilterClick = topBarController::onSourceTagFilterClick,
                    onSourceTagSelected = { tag ->
                        if (tag == null || tag in topBarController.enabledSourceTags) {
                            topBarController.currentFilterCallback?.onSourceTagSelected(tag)
                            topBarController.refreshFilters()
                        }
                    },
                    sourceTagCustomMenuContent = topBarController.filterPanelContent,
                ),
            )
            }
        }

        installSpaceResumeObserverIfEnabled()
        viewModel.onOpenReader.observeEvent(this) { request ->
            router.openReader(
                manga = request.content,
                state = request.state,
            )
        }
        viewModel.isBottomNavPinned.observe(this, ::setNavbarPinned)

        if (savedInstanceState == null) {
            onFirstStart()
        }

        consumeResumeSpaceIntent(intent)
        consumeSharedText(intent)
        consumeWidgetResume(intent)
        consumeDesktopPosition(intent)
        observeFoldableState()

    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeResumeSpaceIntent(intent)
        consumeSharedText(intent)
        consumeWidgetResume(intent)
        consumeDesktopPosition(intent)
    }

    @javax.inject.Inject lateinit var sharedLinkResolver: ContentLinkResolver

    @javax.inject.Inject lateinit var sharedCatalog: org.skepsun.kototoro.search.discovery.DiscoveryCatalog

    private fun consumeSharedText(intent: Intent) {
        if (intent.action != Intent.ACTION_SEND || intent.type != "text/plain") return
        val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        intent.removeExtra(Intent.EXTRA_TEXT)
        if (text.isBlank()) return
        val link = SHARED_CONTENT_URL.find(text)?.value?.trimEnd('.', ',', ')', ']')
            ?.takeIf(ContentLinkResolver::isValidLink)
        val uri = link?.toUri()
        val known = uri?.takeIf { it.host?.lowercase() in setOf("shikimori.io", "shikimori.one", "shikimori.me") }
        val native = known?.path?.let { Regex("^/(animes|mangas|ranobe)/[a-z]?([0-9]+)(?:-|/|$)").find(it) }
        if (native != null) {
            val id = native.groupValues[2].toLongOrNull() ?: return
            router.openTrackingSiteDetails(org.skepsun.kototoro.scrobbling.common.domain.model.ScrobblerService.SHIKIMORI,
                id, link, popularCatalog = native.groupValues[1] != "ranobe")
        } else {
            val sharedTitle = (if (link == null) text else text.replace(link, "")).trim().lineSequence().first().take(256)
            if (uri == null) {
                openSearchInMain(sharedTitle, SearchKind.SIMPLE, ALL_SOURCE_TYPES, ALL_SEARCH_CONTENT_KINDS, catalogFirst = true)
                searchSuggestionViewModel.saveQuery(sharedTitle)
            } else lifecycleScope.launch {
                val work = kotlinx.coroutines.withTimeoutOrNull(4_500L) {
                    runCatchingCancellable { sharedCatalog.sharedTitle(uri.toString()) }.getOrNull()
                }
                if (work != null && router.showSavedDiscovery(work.libraryContent())) return@launch
                val content = withContext(Dispatchers.IO) {
                    kotlinx.coroutines.withTimeoutOrNull(6_000L) {
                        runCatchingCancellable { sharedLinkResolver.resolve(uri) }.getOrNull()
                    }
                }
                if (content != null) router.openResolvedDetails(content) else {
                    val query = sharedTitle.ifBlank {
                        uri.lastPathSegment.orEmpty().replace(Regex("^\\d+[-_]"), "").replace('-', ' ').replace('_', ' ').trim()
                    }.ifBlank { uri.host.orEmpty() }
                    if (query.isNotEmpty()) openSearchInMain(query, SearchKind.SIMPLE, ALL_SOURCE_TYPES, ALL_SEARCH_CONTENT_KINDS, catalogFirst = true)
                }
            }
        }
    }

    @javax.inject.Inject lateinit var handoffRepos: org.skepsun.kototoro.core.parser.ContentRepository.Factory

    private fun consumeDesktopPosition(intent: Intent) {
        val uri = intent.data ?: return
        if (intent.action != Intent.ACTION_VIEW || uri.scheme != "amuratsu" || uri.host != "continue" || uri.path != "/open") return
        intent.data = null
        val title = uri.getQueryParameter("title")?.take(180)?.takeIf(String::isNotBlank) ?: return
        val link = uri.getQueryParameter("work").orEmpty().takeIf { it.isEmpty() || (it.length <= 2048 && it.startsWith("https://")) } ?: return
        val chapter = uri.getQueryParameter("chapter")?.toLongOrNull() ?: return
        val position = uri.getQueryParameter("position")?.toIntOrNull()?.coerceAtLeast(0) ?: return
        val key = "continue-desktop"
        showComposeModal(key) {
            androidx.compose.material3.AlertDialog(onDismissRequest = { dismissComposeModal(key) },
                title = { androidx.compose.material3.Text(getString(R.string.continue_phone)) }, text = { androidx.compose.material3.Text(title) },
                confirmButton = { androidx.compose.material3.TextButton(onClick = {
                    dismissComposeModal(key)
                    lifecycleScope.launch {
                        val content = withContext(Dispatchers.IO) { kotlinx.coroutines.withTimeoutOrNull(14_000L) {
                            runCatchingCancellable {
                                val id = uri.getQueryParameter("id")?.toLongOrNull()
                                val cached = id?.let { contentDataRepository.findContentById(it, withChapters = true) }
                                    ?.takeIf { (link.isEmpty() || it.publicUrl == link) && it.source.name == uri.getQueryParameter("source") }
                                val work = cached ?: link.takeIf { it.isNotEmpty() }?.let { sharedLinkResolver.resolve(it.toUri()) } ?: return@runCatchingCancellable null
                                if (work.chapters.isNullOrEmpty()) handoffRepos.create(work.source).getDetails(work) else work
                            }.getOrNull()
                        } }
                        val chapters = content?.chapters.orEmpty()
                        val exact = chapters.firstOrNull { it.id == chapter && content?.source?.name == uri.getQueryParameter("source") }
                            ?: chapters.singleOrNull { it.number > 0 && it.number == uri.getQueryParameter("number")?.toFloatOrNull() &&
                                it.volume == uri.getQueryParameter("volume")?.toIntOrNull() }
                        if (content != null && exact != null) router.openReader(content,
                            state = org.skepsun.kototoro.reader.ui.ReaderState(exact.id, position, 0))
                        else if (content != null) router.openResolvedDetails(content)
                        else openSearchInMain(title, SearchKind.SIMPLE, ALL_SOURCE_TYPES, ALL_SEARCH_CONTENT_KINDS, catalogFirst = true)
                    }
                }) { androidx.compose.material3.Text(getString(R.string.resume)) } },
                dismissButton = { androidx.compose.material3.TextButton(onClick = { dismissComposeModal(key) }) {
                    androidx.compose.material3.Text(getString(R.string.cancel))
                } })
        }
    }

    private fun consumeWidgetResume(intent: Intent) {
        if (!intent.hasExtra(EXTRA_WIDGET_RESUME)) return
        val id = intent.getLongExtra(EXTRA_WIDGET_RESUME, 0L)
        intent.removeExtra(EXTRA_WIDGET_RESUME)
        if (id == 0L || !settings.appPassword.isNullOrEmpty() || settings.isIncognitoModeEnabled) return
        lifecycleScope.launch {
            val content = contentDataRepository.findContentById(id, withChapters = false) ?: return@launch
            val history = historyRepository.observeOne(id).first() ?: return@launch
            if (content.homeMediaKind().isVideo) {
                router.openVideo(content, chapterId = history.chapterId, positionMs = history.page.toLong())
            } else {
                router.openReader(content, state = ReaderState(history))
            }
        }
    }

    private fun consumeResumeSpaceIntent(intent: Intent) {
        if (!settings.isEntitySpaceEnabled) {
            intent.removeExtra(EXTRA_RESTORE_IMMERSIVE_SPACE_ID)
            intent.removeExtra(EXTRA_RESUME_SPACE_ID)
            return
        }
        intent.getStringExtra(EXTRA_RESTORE_IMMERSIVE_SPACE_ID)?.let { rawSpaceId ->
            intent.removeExtra(EXTRA_RESTORE_IMMERSIVE_SPACE_ID)
            val spaceId = SpaceId(rawSpaceId)
            if (immersiveSpaceSessionRegistry.hasActiveSession(spaceId)) {
                restoreActiveImmersiveSession(spaceId)
                intent.removeExtra(EXTRA_RESUME_SPACE_ID)
                return
            }
        }
        val rawSpaceId = intent.getStringExtra(EXTRA_RESUME_SPACE_ID) ?: return
        intent.removeExtra(EXTRA_RESUME_SPACE_ID)
        spaceResumeViewModel.resume(SpaceId(rawSpaceId))
    }

    private fun restoreActiveImmersiveSession(spaceId: SpaceId) {
        if (!immersiveSpaceSessionRegistry.hasActiveSession(spaceId)) return
        lifecycleScope.launch {
            spaceRepository.activeSpace.first { it == spaceId }
            immersiveSpaceSessionRegistry.restore(spaceId, this@MainActivity)
        }
    }

    private fun selectSpaceAndRestoreImmersiveSession(spaceId: SpaceId) {
        if (immersiveSpaceSessionRegistry.hasActiveSession(spaceId)) {
            immersiveSpaceSessionRegistry.suppressMainTransitionTo(spaceId)
            lifecycleScope.launch {
                try {
                    if (!coverSpaceTransition(spaceId, showOnTarget = false)) {
                        immersiveSpaceSessionRegistry.completeMainTransitionSuppression(spaceId)
                        return@launch
                    }
                    if (immersiveSpaceSessionRegistry.restore(
                        spaceId,
                        this@MainActivity,
                        suppressAnimation = true,
                    )) {
                        lifecycle.currentStateFlow.first { state ->
                            !state.isAtLeast(Lifecycle.State.RESUMED)
                        }
                        if (!spaceViewModel.selectSpaceAndAwait(spaceId)) {
                            immersiveSpaceSessionRegistry.completeMainTransitionSuppression(spaceId)
                            spaceTransitionCurtainController.reveal(spaceId)
                        }
                    } else {
                        immersiveSpaceSessionRegistry.completeMainTransitionSuppression(spaceId)
                        if (!spaceViewModel.selectSpaceAndAwait(spaceId)) {
                            spaceTransitionCurtainController.reveal(spaceId)
                        }
                    }
                } catch (error: CancellationException) {
                    immersiveSpaceSessionRegistry.completeMainTransitionSuppression(spaceId)
                    spaceTransitionCurtainController.cancel(spaceId)
                    throw error
                }
            }
            return
        }
        lifecycleScope.launch {
            try {
                if (!coverSpaceTransition(spaceId)) return@launch
                if (spaceViewModel.selectSpaceAndAwait(spaceId)) {
                    immersiveSpaceSessionRegistry.restore(
                        spaceId,
                        this@MainActivity,
                        suppressAnimation = true,
                    )
                } else {
                    spaceTransitionCurtainController.reveal(spaceId)
                }
            } catch (error: CancellationException) {
                spaceTransitionCurtainController.cancel(spaceId)
                throw error
            }
        }
    }

    private suspend fun coverSpaceTransition(
        spaceId: SpaceId,
        showOnTarget: Boolean = true,
    ): Boolean {
        val activeSpaceId = spaceRepository.activeSpace.value
        if (activeSpaceId == spaceId) return true
        return spaceTransitionCurtainController.cover(
            from = activeSpaceId,
            target = spaceId,
            animated = !settings.isReducedVisualEffectsEnabled && animatorDurationScale > 0f,
            showOnTarget = showOnTarget,
        )
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_TOP_BAR_QUERY, topBarController.searchQuery)
    }

    override fun onResume() {
        super.onResume()
        syncSpaceRuntime()
        if (topBarController.currentFilterCallback != null) {
            topBarController.refreshFilters()
        } else {
            topBarController.clearActiveFilters()
        }
    }

    private fun syncSpaceRuntime() {
        if (settings.isEntitySpaceEnabled) {
            spaceRoutePreferencesController.start()
            spaceSourcePresetController.start()
            installSpaceResumeObserverIfEnabled()
        } else {
            spaceRoutePreferencesController.stop()
            spaceSourcePresetController.stop()
        }
    }

    private fun installSpaceResumeObserverIfEnabled() {
        if (spaceResumeObserverInstalled || !settings.isEntitySpaceEnabled) return
        spaceResumeObserverInstalled = true
        spaceResumeViewModel.onOpenReader.observeEvent(this) { request ->
            router.openReader(
                manga = request.content,
                contentTypeOverride = request.contentType,
                state = request.state,
            )
        }
    }

    override fun onPostResume() {
        super.onPostResume()
        val activeSpaceId = spaceRepository.activeSpace.value
        val shouldRestore = shouldRestoreImmersiveSessionFromMain(
            immersiveSwitchEnabled = spaceFeatureFlagsRepository.flags.value.effectiveImmersiveSwitchEnabled,
            hasActiveSession = immersiveSpaceSessionRegistry.hasActiveSession(activeSpaceId),
            transitionSuppressionTarget = immersiveSpaceSessionRegistry.mainTransitionSuppressionTarget.value,
        )
        if (shouldRestore) {
            immersiveSpaceSessionRegistry.restore(activeSpaceId, this)
        }
    }

    private fun submitSearch(query: String, kind: SearchKind = SearchKind.SIMPLE) {
        val trimmedQuery = query.trim()
        if (trimmedQuery.isEmpty()) {
            return
        }
        if (kind == SearchKind.SIMPLE && ContentLinkResolver.isValidLink(trimmedQuery)) {
            topBarController.clearSearchQuery()
            this.router.openDetails(trimmedQuery.toUri())
            return
        }
        openSearchInMain(
            query = trimmedQuery,
            kind = kind,
            sourceTypes = searchSuggestionViewModel.getSourceTypes(),
            contentKinds = searchSuggestionViewModel.getContentKinds(),
            catalogFirst = kind == SearchKind.SIMPLE && searchSuggestionViewModel.getSourceTypes() == ALL_SOURCE_TYPES,
        )
        if (kind != SearchKind.TAG) {
            searchSuggestionViewModel.saveQuery(trimmedQuery)
        }
    }

    private fun submitSearchWithOptions(
        query: String,
        kind: SearchKind,
        sourceTypes: Set<org.skepsun.kototoro.core.jsonsource.SourceType>,
        contentKinds: Set<SearchContentKind>,
        advancedQuery: AdvancedSearchParams?,
        pinnedOnly: Boolean,
        hideEmpty: Boolean,
    ) {
        val resolvedKind = if (
            !advancedQuery?.title.isNullOrBlank() ||
            !advancedQuery?.tags.isNullOrBlank() ||
            !advancedQuery?.author.isNullOrBlank()
        ) {
            SearchKind.ADVANCED
        } else {
            kind
        }
        val trimmedQuery = query.trim()
        if (trimmedQuery.isEmpty() && advancedQuery == null) {
            return
        }
        openSearchInMain(
            query = trimmedQuery,
            kind = resolvedKind,
            sourceTypes = sourceTypes,
            contentKinds = contentKinds,
            advancedTitle = advancedQuery?.title?.takeIf { it.isNotBlank() },
            advancedTags = advancedQuery?.tags?.takeIf { it.isNotBlank() },
            advancedAuthor = advancedQuery?.author?.takeIf { it.isNotBlank() },
            pinnedOnly = pinnedOnly,
            hideEmpty = hideEmpty,
            catalogFirst = resolvedKind == SearchKind.SIMPLE && sourceTypes == ALL_SOURCE_TYPES && !pinnedOnly,
        )
        if (resolvedKind != SearchKind.TAG && trimmedQuery.isNotBlank()) {
            searchSuggestionViewModel.saveQuery(trimmedQuery)
        }
    }

    private fun openSearchInMain(
        query: String,
        kind: SearchKind,
        sourceTypes: Set<org.skepsun.kototoro.core.jsonsource.SourceType>,
        contentKinds: Set<SearchContentKind>,
        advancedTitle: String? = null,
        advancedTags: String? = null,
        advancedAuthor: String? = null,
        pinnedOnly: Boolean = false,
        hideEmpty: Boolean = false,
        catalogFirst: Boolean = false,
    ) {
        topBarController.requestSearchNavigation(
            SearchNavigationRequest(
                query = query,
                kind = kind,
                sourceTypes = sourceTypes,
                contentKinds = contentKinds,
                advancedQuery = AdvancedSearchParams(
                    query = query,
                    title = advancedTitle.orEmpty(),
                    tags = advancedTags.orEmpty(),
                    author = advancedAuthor.orEmpty(),
                ).takeIf {
                    it.title.isNotBlank() || it.tags.isNotBlank() || it.author.isNotBlank()
                },
                pinnedOnly = pinnedOnly,
                hideEmpty = hideEmpty,
                requestId = 0L,
                languagePresetId = searchSuggestionViewModel.languagePresetId.value,
                catalogFirst = catalogFirst,
            ),
        )
    }

    private fun onFirstStart() = try {
        lifecycleScope.launch(Dispatchers.Main) {
            withContext(Dispatchers.Default) {
                LocalStorageCleanupWorker.enqueue(applicationContext)
                // Local index / ad list refresh moved off direct startService: a service
                // started from the ON_RESUME dispatch can be rejected with
                // BackgroundServiceStartNotAllowedException when the uid record still
                // carries a stale background procstate (process restart after idle),
                // which crashed startup. WorkManager has no such restriction.
                LocalIndexUpdateWorker.enqueue(applicationContext)
                if (settings.isAdBlockEnabled) {
                    AdListUpdateWorker.enqueue(applicationContext)
                }
            }
            lifecycle.withResumed {
                ContentPrefetchService.prefetchLast(this@MainActivity)
                backupStartupCoordinator.startOnFirstLaunch(lifecycleScope)
            }
        }
    } catch (e: IllegalStateException) {
        e.printStackTrace()
    }

    private fun setNavbarPinned(isPinned: Boolean) = Unit


    private fun observeFoldableState() {
        val foldableState = FoldableUtils.observeFoldableState(this, this)

        lifecycleScope.launch {
            foldableState.collect { unfolded ->
                if (unfolded != isFoldUnfolded) {
                    isFoldUnfolded = unfolded
                    adjustLayoutForFoldableState()
                }
            }
        }
    }

    private fun adjustLayoutForFoldableState() { }
}

internal fun shouldRestoreImmersiveSessionFromMain(
    immersiveSwitchEnabled: Boolean,
    hasActiveSession: Boolean,
    transitionSuppressionTarget: SpaceId?,
): Boolean = immersiveSwitchEnabled && hasActiveSession && transitionSuppressionTarget == null

private const val STATE_TOP_BAR_QUERY = "main_activity.top_bar_query"
private val SHARED_CONTENT_URL = Regex("(?:https?://|amuratsu://|kototoro://)[^\\s<>]+", RegexOption.IGNORE_CASE)
