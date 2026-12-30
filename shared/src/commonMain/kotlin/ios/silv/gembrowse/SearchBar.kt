@file:OptIn(ExperimentalCoroutinesApi::class)

package ios.silv.gembrowse

import androidx.annotation.FloatRange
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColor
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.BookmarkRemove
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.BottomAppBarDefaults
import androidx.compose.material3.CardColors
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxState
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.retain.retain
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.FocusState
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastForEach
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import ios.silv.gembrowse.Settings.Companion.Keys
import ios.silv.vendor.cascadecompose.CascadeColumnScope
import ios.silv.vendor.cascadecompose.CascadeDropdownMenu
import ios.silv.vendor.cascadecompose.CascadeState
import ios.silv.vendor.cascadecompose.rememberCascadeState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.ReorderableLazyGridState
import sh.calvin.reorderable.rememberReorderableLazyGridState

/** How many of the latest history entries are searched while typing. */
private const val HISTORY_SEARCH_WINDOW = 500
private const val RESULT_LIMIT = 5

enum class BarMode {
    EDITING, SEARCHING, NONE
}

val LocalBarMode =
    compositionLocalOf<MutableTransitionState<BarMode>> { error("not provided in scope") }

@Stable
data class TabItem(
    val state: TabState,
    val previewLink: String? = null,
)

data class SearchSuggestion(
    val url: String,
    val title: String?,
)

private fun HistoryEntity.matches(input: String): Boolean =
    searchKey.contains(normalizeSearchKey(input)) ||
            title?.contains(input, ignoreCase = true) == true

private suspend fun openOrCreateTab(
    db: AppDatabase,
    visibleItem: TabItem?,
    address: String,
    backStack: SnapshotStateStack<Route>,
) {
    val tabId = visibleItem?.state?.tab?.id
    if (tabId != null) {
        db.navigate(tabId, address)
    } else {
        db.createTab(address)?.let { backStack.push(TabRoute(it.id)) }
    }
}

@OptIn(DependencyAccessor::class)
@Composable
fun searchPresenter(
    backStack: SnapshotStateStack<Route>,
    events: EventFlow<BarEvent>,
    tabsDao: TabDao = commonDeps.tabDao,
    db: AppDatabase = commonDeps.database,
    bookmarkDao: BookmarkDao = commonDeps.bookmarkDao,
    historyDao: HistoryDao = db.getHistoryDao(),
    previewCache: PreviewCache = commonDeps.previewCache,
    settings: Settings = commonDeps.settingsStore
): BarState {

    val scope = rememberRetainedCoroutineScope()
    var query by retain { mutableStateOf("") }

    val bookmarkFolders by produceRetainedState(emptyList()) {
        bookmarkDao.observeFolders().collect { value = it }
    }

    val tabs by produceRetainedState(emptyList()) {
        combine(
            tabsDao.observeTabStates(),
            previewCache.invalidated.onStart { emit(Unit) },
            transform = { state, _ -> state }
        ).collect { states ->
            value = states.map { state ->
                TabItem(
                    state = state,
                    previewLink = previewCache.read(state.page?.url.orEmpty()).toString()
                )
            }
        }
    }

    val visibleItem by remember {
        derivedStateOf {
            val route = backStack.lastItemOrNull as? TabRoute
            tabs.firstOrNull { (state, _) -> state.tab.id == route?.id }
        }
    }

    val bookmarked by produceRetainedState(false) {
        snapshotFlow { visibleItem }
            .mapNotNull { item -> item?.state?.page }
            .flatMapLatest { item ->
                bookmarkDao.observeIsBookmarked(item.url)
            }
            .collect { value = it }
    }

    val history by produceRetainedState(emptyList<HistoryEntity>()) {
        historyDao.observeRecent(HISTORY_SEARCH_WINDOW).collect { value = it }
    }

    // The bar is prefilled with the page URL, which doesn't count as typing
    val searchInput by remember {
        derivedStateOf {
            query.takeUnless { it == visibleItem?.state?.page?.url.orEmpty() }.orEmpty().trim()
        }
    }

    val recentSearches by remember {
        derivedStateOf {
            history.asSequence()
                .filter { it.matches(searchInput) }
                .take(RESULT_LIMIT)
                .toList()
        }
    }

    val suggestions by produceRetainedState(emptyList<SearchSuggestion>()) {
        combine(
            snapshotFlow { searchInput },
            snapshotFlow { history },
            transform = { input, entries -> input to entries }
        ).mapLatest { (input, entries) ->
            if (input.isEmpty()) return@mapLatest emptyList()

            val bookmarks = bookmarkDao.search(escapeLike(input), limit = RESULT_LIMIT)
                .map { SearchSuggestion(it.url, it.title) }

            val frequent = entries
                .filter { it.matches(input) }
                .sortedWith(
                    compareByDescending<HistoryEntity> { it.typedCount }
                        .thenByDescending { it.visitCount }
                )
                .map { SearchSuggestion(it.url, it.title) }

            (bookmarks + frequent).distinctBy { it.url }
        }.collect { value = it }
    }

    val orderedTabs = retain { mutableStateListOf(*tabs.toTypedArray()) }
    LaunchedEffect(tabs) {
        Snapshot.withMutableSnapshot {
            orderedTabs.clear()
            orderedTabs.addAll(tabs)
        }
    }

    LaunchedEffect(visibleItem) {
        if (visibleItem != null) {
            query = visibleItem?.state?.page?.url.orEmpty()
        }
    }

    EventEffect(events) { event ->
        when (event) {
            is BarEvent.Submit -> {
                when (val command = event.command) {
                    null -> openOrCreateTab(db, visibleItem, event.input, backStack)
                    is TerminalCommand.Open -> openOrCreateTab(
                        db,
                        visibleItem,
                        command.address,
                        backStack
                    )

                    TerminalCommand.Back -> {
                        val tabId = visibleItem?.state?.tab?.id
                        // page history first, then the app's route stack
                        if (tabId == null || db.goBack(tabId) == null) backStack.pop()
                    }

                    is TerminalCommand.Run -> when (command.action) {
                        BarAction.Home -> backStack.replaceAll(HomeRoute)
                        BarAction.Settings -> backStack.push(SettingsRoute)
                        BarAction.History -> backStack.push(HistoryRoute)
                        BarAction.Bookmarks -> backStack.push(BookmarkRoute())
                        BarAction.Incognito -> settings.edit {
                            it[Keys.incognito] = it[Keys.incognito]?.not() ?: true
                        }

                        BarAction.NewTab -> db.createTab(null)
                            ?.let { backStack.push(TabRoute(it.id)) }

                        BarAction.Tabs -> Unit // handled by the UI
                    }
                }
                // don't leave "cd .." sitting in the bar
                if (event.command is TerminalCommand.Run || event.command == TerminalCommand.Back) {
                    query = visibleItem?.state?.page?.url.orEmpty()
                }
            }

            is BarEvent.DeleteTab -> {
                tabsDao.deleteTabById(event.id)
            }

            is BarEvent.GoToTab -> {
                backStack.push(TabRoute(id = event.tab.id))
            }

            is BarEvent.ReorderTabs -> {
                orderedTabs.add(event.to, orderedTabs.removeAt(event.from))
                scope.launch {
                    db.reorderTabs(orderedTabs.map { tabItem -> tabItem.state.tab.id })
                }
            }

            is BarEvent.SearchChanged -> query = event.query
            BarEvent.GoToHome -> {
                backStack.replaceAll(HomeRoute)
            }

            is BarEvent.BookmarkPage -> {
                val page = visibleItem?.state?.page
                if (page != null) {
                    bookmarkDao.toggle(
                        page.url,
                        page.title,
                        event.folderId
                    )
                }
            }

            BarEvent.UnbookmarkPage -> {
                val page = visibleItem?.state?.page
                if (page != null) {
                    bookmarkDao.deleteByUrl(page.url)
                }
            }

            is BarEvent.RemoveRecentSearch -> historyDao.deleteHistory(event.historyId)

            is BarEvent.GoTo -> backStack.push(event.route)
            BarEvent.CreateBlankTab -> {
                val tab = db.createTab(null)
                if (tab != null) {
                    backStack.push(TabRoute(tab.id))
                }
            }
        }
    }

    val recentUrls = recentSearches.map { it.url }.toSet()

    return BarState(
        activeItemBookMarked = bookmarked,
        tabs = orderedTabs,
        folders = bookmarkFolders,
        query = query,
        active = visibleItem,
        showSearchbar = true,
        recentSearches = recentSearches,
        suggestions = suggestions.filterNot { it.url in recentUrls }.take(RESULT_LIMIT)
    )
}

sealed interface BarEvent {
    data class SearchChanged(val query: String) : BarEvent
    data class ReorderTabs(val from: Int, val to: Int) : BarEvent
    data class GoToTab(val tab: TabEntity) : BarEvent
    data class DeleteTab(val id: Long) : BarEvent
    data class Submit(val input: String, val command: TerminalCommand?) : BarEvent
    data object GoToHome : BarEvent
    data object CreateBlankTab : BarEvent
    data class BookmarkPage(val folderId: Long? = null) : BarEvent
    data object UnbookmarkPage : BarEvent
    data class RemoveRecentSearch(val historyId: Long) : BarEvent
    data class GoTo(val route: Route) : BarEvent
}

data class BarState(
    val active: TabItem?,
    val activeItemBookMarked: Boolean,
    val showSearchbar: Boolean,
    val tabs: List<TabItem> = emptyList(),
    val folders: List<FolderRow>,
    val query: String = "",
    val recentSearches: List<HistoryEntity> = emptyList(),
    val suggestions: List<SearchSuggestion> = emptyList(),
)

@Composable
fun BottombarScaffold(
    state: BarState,
    events: EventFlow<BarEvent>,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val barMode = rememberSaveable(
        saver = Saver(
            save = { it.currentState.ordinal },
            restore = { MutableTransitionState(BarMode.entries[it]) })
    ) {
        MutableTransitionState(
            BarMode.NONE
        )
    }

    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current

    val lazyGridState = rememberLazyGridState()
    val reorderableLazyGridState = rememberReorderableLazyGridState(
        lazyGridState,
    ) { from, to ->
        events.tryEmit(BarEvent.ReorderTabs(from.index, to.index))
    }

    val barModeTransition = rememberTransition(
        transitionState = barMode, label = "bar-mode-search-transition"
    )
    val navState = rememberNavigationEventState(NavigationEventInfo.None)

    NavigationBackHandler(
        state = navState, isBackEnabled = true, onBackCompleted = {
            focusManager.clearFocus()
            barMode.targetState = BarMode.NONE
        })

    val ime by isImeVisibleAsState()

    val submit = { input: String ->
        val command = parseTerminalCommand(input)
        focusManager.clearFocus()
        barMode.targetState =
            if (command == TerminalCommand.Run(BarAction.Tabs)) BarMode.EDITING else BarMode.NONE
        events.tryEmit(BarEvent.Submit(input, command))
    }

    // otherwise the keyboard closing immediately dismisses the tab grid
    LaunchedEffect(ime) {
        if (ime) barMode.targetState = BarMode.SEARCHING
        else if (barMode.targetState == BarMode.SEARCHING) barMode.targetState = BarMode.NONE
    }

    Scaffold(
        contentWindowInsets = ScaffoldDefaults.contentWindowInsets,
        modifier = modifier.fillMaxSize(),
        bottomBar = {
            BottomSearchBar(
                barModeTransition = barModeTransition,
                modifier = Modifier
                    .windowInsetsPadding(BottomAppBarDefaults.windowInsets)
                    .windowInsetsPadding(WindowInsets.ime)
                    .fillMaxWidth()
                    .padding(BottomAppBarDefaults.ContentPadding),
                focusRequester = focusRequester,
                onFocusChanged = { focusState ->
                    if (focusState.hasFocus) {
                        barMode.targetState = BarMode.SEARCHING
                    }
                },
                onHomeClicked = {
                    events.tryEmit(BarEvent.GoToHome)
                },
                searchText = state.query,
                onTextChanged = {
                    events.tryEmit(BarEvent.SearchChanged(it))
                },
                tabsCount = state.tabs.size,
                onSearch = { submit(it) },
                recentSearches = state.recentSearches,
                suggestions = state.suggestions,
                onResultClicked = { url ->
                    events.tryEmit(BarEvent.SearchChanged(url))
                    submit(url)
                },
                onRemoveRecent = {
                    events.tryEmit(BarEvent.RemoveRecentSearch(it))
                },
                toggleEditing = {
                    barMode.targetState = if (barMode.currentState == BarMode.EDITING) {
                        BarMode.NONE
                    } else {
                        BarMode.EDITING
                    }
                },
                cascadeContent = {
                    DefaultTextButton(
                        onClick = {
                            events.tryEmit(BarEvent.GoTo(BookmarkRoute()))
                        },
                        icon = Icons.Filled.Bookmarks,
                        label = "Bookmarks"
                    )
                    DefaultTextButton(
                        onClick = {
                            events.tryEmit(BarEvent.GoTo(HistoryRoute))
                        },
                        icon = Icons.Filled.History,
                        label = "History"
                    )
                    if (state.active != null) {
                        ManageActiveBookmark(
                            state,
                            events
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            barModeTransition.AnimatedVisibility(
                visible = { it == BarMode.EDITING },
            ) {
                TerminalSectionButton(
                    label = {
                        TerminalSectionDefaults.Label("add")
                    },
                    onClick = {
                        events.tryEmit(BarEvent.CreateBlankTab)
                    },
                ) {
                    Box(Modifier.width(92.dp).height(48.dp)) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }
                }
            }
        }) { paddingValues ->
        Box(
            Modifier.padding(paddingValues)
        ) {
            CompositionLocalProvider(
                LocalBarMode provides barMode
            ) {
                content()
            }
            barModeTransition.AnimatedVisibility(
                modifier = Modifier.matchParentSize(),
                visible = { it == BarMode.EDITING },
            ) {
                Surface(
                    modifier = Modifier.matchParentSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    TabReorderGrid(
                        state = state,
                        events = events,
                        lazyGridState = lazyGridState,
                        barMode = barMode,
                        reorderableLazyGridState = reorderableLazyGridState
                    )
                }
            }
        }
    }
}

@Composable
fun CascadeColumnScope.DefaultTextButton(
    onClick: () -> Unit,
    icon: ImageVector?,
    label: String,
    modifier: Modifier = Modifier,
) {
    TextButton(
        shape = RectangleShape,
        modifier = modifier.fillMaxWidth(),
        onClick = onClick
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null
            )
            Spacer(Modifier.width(4.dp))
        }
        Text(label, Modifier.weight(1f))
    }
}

@Composable
fun CascadeColumnScope.ManageActiveBookmark(
    state: BarState,
    events: EventFlow<BarEvent>
) {
    if (state.activeItemBookMarked) {
        DefaultTextButton(
            icon = Icons.Filled.BookmarkRemove,
            onClick = {
                events.tryEmit(BarEvent.UnbookmarkPage)
            },
            label = "Remove Bookmark"
        )
    } else {
        DropdownMenuItem(
            text = {
                Row {
                    Icon(
                        imageVector = Icons.Filled.BookmarkAdd,
                        contentDescription = null
                    )
                    Text("Select folder")
                }
            },
            children = {
                DropdownMenuItem(
                    text = { Text("Add to Bookmarks") },
                    onClick = {
                        events.tryEmit(BarEvent.BookmarkPage())
                    }
                )
                state.folders.fastForEach { folder ->
                    DropdownMenuItem(
                        text = { Text(folder.name) },
                        onClick = {
                            events.tryEmit(BarEvent.BookmarkPage(folder.id))
                        }
                    )
                }
            }
        )
    }
}

@Composable
private fun CloseIconButton(
    onClick: () -> Unit, modifier: Modifier = Modifier
) {
    IconButton(
        onClick = onClick, modifier = modifier
    ) {
        Icon(
            imageVector = Icons.Filled.Close,
            contentDescription = null,
        )
    }
}

@Composable
private fun TabReorderGrid(
    state: BarState,
    events: EventFlow<BarEvent>,
    reorderableLazyGridState: ReorderableLazyGridState,
    barMode: MutableTransitionState<BarMode>,
    lazyGridState: LazyGridState,
) {
    val colors = CardDefaults.elevatedCardColors()

    LazyVerticalGrid(
        modifier = Modifier.fillMaxSize(),
        state = lazyGridState,
        columns = GridCells.Fixed(2),
        contentPadding = WindowInsets.systemBars.asPaddingValues()
    ) {
        itemsIndexed(
            items = state.tabs,
            key = { _, tabItem -> tabItem.state.tab.id }
        ) { idx, (tabState, previewLink) ->
            val swipeToDismissState = rememberSwipeToDismissBoxState()
            val isTop = state.active?.state?.tab?.id == tabState.tab.id

            LaunchedEffect(swipeToDismissState.settledValue) {
                when (swipeToDismissState.settledValue) {
                    SwipeToDismissBoxValue.StartToEnd, SwipeToDismissBoxValue.EndToStart -> {
                        events.tryEmit(
                            BarEvent.DeleteTab(tabState.tab.id)
                        )
                    }

                    else -> Unit
                }
            }

            TabPreviewItem(
                reorderableLazyGridState = reorderableLazyGridState,
                swipeToDismissState = swipeToDismissState,
                isTop = isTop,
                onClose = {
                    events.tryEmit(
                        BarEvent.DeleteTab(tabState.tab.id)
                    )
                },
                onSelected = {
                    barMode.targetState = BarMode.NONE
                    events.tryEmit(BarEvent.GoToTab(tabState.tab))
                },
                tab = tabState.tab,
                activePage = tabState.page,
                previewImage = previewLink,
                colors = colors,
                idx = idx
            )
        }
    }
}

@Composable
private fun LazyGridItemScope.TabPreviewItem(
    reorderableLazyGridState: ReorderableLazyGridState,
    tab: TabEntity,
    previewImage: String?,
    activePage: PageEntity?,
    swipeToDismissState: SwipeToDismissBoxState,
    isTop: Boolean,
    idx: Int,
    onClose: () -> Unit,
    onSelected: () -> Unit,
    colors: CardColors
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }

    ReorderableItem(
        reorderableLazyGridState,
        key = tab.id
    ) {
        SwipeToDismissBox(
            state = swipeToDismissState,
            gesturesEnabled = !reorderableLazyGridState.isAnyItemDragging,
            modifier = Modifier,
            backgroundContent = {}) {
            TerminalSection(
                modifier = Modifier.padding(horizontal = TerminalSectionDefaults.horizontalPadding)
                    .background(MaterialTheme.colorScheme.background), label = {
                    TerminalSectionDefaults.Label(
                        "tab-$idx"
                    )
                }, borderColor = if (isTop) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                }
            ) {
                ElevatedCard(
                    interactionSource = interactionSource,
                    onClick = { onSelected() },
                    shape = RectangleShape,
                    modifier = Modifier.graphicsLayer {
                        alpha = EaseInOutSine.transform(swipeToDismissState.actualProgress)
                    }.longPressDraggableHandle(
                        interactionSource = interactionSource,
                        onDragStarted = {
                            haptic.performHapticFeedback(
                                HapticFeedbackType.GestureThresholdActivate
                            )
                        },
                        onDragStopped = {
                            haptic.performHapticFeedback(
                                HapticFeedbackType.GestureEnd
                            )
                        },
                    ).fillMaxWidth().height(220.dp).padding(2.dp),
                    colors = colors
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FadingEndText(
                            modifier = Modifier.weight(1f),
                            text = activePage?.url.orEmpty().ifBlank { "gemini://" },
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            softWrap = false,
                            fadeColor = colors.containerColor
                        )
                        CloseIconButton(onClose)
                    }
                    AsyncImage(
                        model = ImageRequest.Builder(LocalPlatformContext.current)
                            .data(previewImage)
                            .memoryCacheKey("${previewImage}_${tab.thumbnailUpdatedAt}")
                            .diskCacheKey("${previewImage}_${tab.thumbnailUpdatedAt}")
                            .build(),
                        contentDescription = null,
                        contentScale = ContentScale.FillWidth,
                        modifier = Modifier.fillMaxWidth().weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun terminalTextStyle() = MaterialTheme.typography.bodyMedium.copy(
    fontFamily = FontFamily.Monospace,
    color = MaterialTheme.colorScheme.onBackground
)

@Composable
private fun BottomSearchBar(
    barModeTransition: Transition<BarMode>,
    modifier: Modifier,
    focusRequester: FocusRequester,
    onFocusChanged: (state: FocusState) -> Unit,
    searchText: String,
    onTextChanged: (String) -> Unit,
    onSearch: (String) -> Unit,
    recentSearches: List<HistoryEntity>,
    suggestions: List<SearchSuggestion>,
    onResultClicked: (String) -> Unit,
    onRemoveRecent: (Long) -> Unit,
    onHomeClicked: () -> Unit,
    toggleEditing: () -> Unit,
    cascadeState: CascadeState = rememberCascadeState(),
    cascadeContent: @Composable CascadeColumnScope.() -> Unit,
    tabsCount: Int,
) {
    val barBorder by barModeTransition.animateColor {
        if (it == BarMode.SEARCHING) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.secondary
    }
    TerminalSection(
        modifier = modifier.padding(horizontal = TerminalSectionDefaults.horizontalPadding),
        label = { TerminalSectionDefaults.Label(text = "std-in") },
        borderColor = barBorder
    ) {
        Column(Modifier.fillMaxWidth()) {
            barModeTransition.AnimatedVisibility(
                visible = { it == BarMode.SEARCHING },
                modifier = Modifier.weight(1f, fill = false),
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                SearchResults(
                    input = searchText,
                    recentSearches = recentSearches,
                    suggestions = suggestions,
                    onClick = onResultClicked,
                    onRemoveRecent = onRemoveRecent
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                BottomBarContent(
                    barModeTransition = barModeTransition,
                    focusRequester = focusRequester,
                    onFocusChanged = onFocusChanged,
                    searchText = searchText,
                    onTextChanged = onTextChanged,
                    onHomeClicked = onHomeClicked,
                    onSearch = onSearch,
                    tabsCount = tabsCount,
                    toggleEditing = toggleEditing,
                    cascadeContent = cascadeContent,
                    cascadeState = cascadeState
                )
            }
        }
    }
}

@Composable
private fun SearchResults(
    input: String,
    recentSearches: List<HistoryEntity>,
    suggestions: List<SearchSuggestion>,
    onClick: (String) -> Unit,
    onRemoveRecent: (Long) -> Unit,
) {
    val commands = remember(input) { suggestCommands(input) }

    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 240.dp)) {
        if (commands.isNotEmpty()) {
            item(key = "command-header") { ResultHeader("# commands") }
            items(commands, key = { "command:${it.input}" }) { command ->
                ResultRow(command.input, onClick = { onClick(command.input) }) {
                    Text(
                        text = command.hint,
                        style = terminalTextStyle(),
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                }
            }
        }
        if (recentSearches.isNotEmpty()) {
            item(key = "recent-header") { ResultHeader("# recent") }
            items(recentSearches, key = { "recent:${it.id}" }) { entry ->
                ResultRow(entry.url, onClick = { onClick(entry.url) }) {
                    TerminalBarButton(
                        text = "x",
                        description = "Remove ${entry.url} from history",
                        onClick = { onRemoveRecent(entry.id) }
                    )
                }
            }
        }
        if (suggestions.isNotEmpty()) {
            item(key = "suggestion-header") { ResultHeader("# suggestions") }
            items(suggestions, key = { "suggestion:${it.url}" }) { suggestion ->
                ResultRow(suggestion.url, onClick = { onClick(suggestion.url) })
            }
        }
    }
}

@Composable
private fun ResultHeader(text: String) {
    Text(
        text = text,
        style = terminalTextStyle(),
        color = MaterialTheme.colorScheme.secondary,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
    )
}

@Composable
private fun ResultRow(
    text: String,
    onClick: () -> Unit,
    trailing: @Composable () -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .minimumInteractiveComponentSize()
            .padding(start = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "$ $text",
            style = terminalTextStyle(),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        trailing()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TerminalBarButton(
    text: String,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
        tooltip = {
            PlainTooltip(
                modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outline, RectangleShape),
                shape = RectangleShape,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                Text(
                    text = "> $description",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                    ),
                )
            }
        },
        state = rememberTooltipState()
    ) {
        TextButton(
            shape = RectangleShape,
            modifier = modifier,
            onClick = onClick,
        ) {
            Text(text, style = terminalTextStyle())
        }
    }
}

@Composable
fun RowScope.BottomBarContent(
    barModeTransition: Transition<BarMode>,
    focusRequester: FocusRequester,
    onFocusChanged: (state: FocusState) -> Unit,
    searchText: String,
    onTextChanged: (String) -> Unit,
    onHomeClicked: () -> Unit,
    onSearch: (String) -> Unit,
    toggleEditing: () -> Unit,
    cascadeState: CascadeState = rememberCascadeState(),
    cascadeContent: @Composable CascadeColumnScope.() -> Unit,
    tabsCount: Int
) {
    var isMenuVisible by retain { mutableStateOf(false) }

    barModeTransition.AnimatedVisibility(visible = { it != BarMode.SEARCHING }) {
        TerminalBarButton("~", "Home", onHomeClicked)
    }
    BasicTextField(
        value = searchText,
        onValueChange = onTextChanged,
        modifier = Modifier
            .weight(1f)
            .focusRequester(focusRequester)
            .onFocusChanged(onFocusChanged),
        singleLine = true,
        textStyle = terminalTextStyle(),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Ascii,
            imeAction = ImeAction.Done
        ),
        keyboardActions = KeyboardActions(onDone = { onSearch(searchText) }),
        decorationBox = { innerTextField ->
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("> ", style = terminalTextStyle(), color = MaterialTheme.colorScheme.primary)
                Box(Modifier.weight(1f)) {
                    if (searchText.isEmpty()) {
                        Text(
                            text = "search or enter address",
                            style = terminalTextStyle(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                    innerTextField()
                }
            }
        }
    )
    barModeTransition.AnimatedVisibility(
        visible = { it == BarMode.SEARCHING && searchText.isNotEmpty() }
    ) {
        TerminalBarButton("^C", "Clear input", { onTextChanged("") })
    }
    barModeTransition.AnimatedVisibility(visible = { it != BarMode.SEARCHING }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TerminalBarButton("[$tabsCount]", "$tabsCount tabs", toggleEditing)
            Box {
                TerminalBarButton("⋮", "More options", { isMenuVisible = true })

                val colors = MaterialTheme.colorScheme
                val type = MaterialTheme.typography

                // wraps the menu so its items and headers pick up the mono font
                MaterialTheme(
                    typography = type.copy(
                        labelLarge = type.labelLarge.copy(fontFamily = FontFamily.Monospace),
                        titleSmall = type.titleSmall.copy(fontFamily = FontFamily.Monospace),
                        bodyLarge = type.bodyLarge.copy(fontFamily = FontFamily.Monospace),
                    ),
                ) {
                    CascadeDropdownMenu(
                        expanded = isMenuVisible,
                        state = cascadeState,
                        onDismissRequest = { isMenuVisible = false },
                        shape = RectangleShape,
                        shadowElevation = 0.dp,
                        modifier = Modifier
                            .background(colors.surface)
                            .border(1.dp, colors.outline, RectangleShape),
                    ) {
                        cascadeContent()
                    }
                }
            }
        }
    }
}

@Composable
fun FadingEndText(
    text: String,
    modifier: Modifier = Modifier,
    fadeColor: Color = MaterialTheme.colorScheme.surface,
    @FloatRange(from = 0.0, to = 1.0) fadeStartPct: Float = 0.6f,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontStyle: FontStyle? = null,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textDecoration: TextDecoration? = null,
    textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    onTextLayout: ((TextLayoutResult) -> Unit)? = null,
    style: TextStyle = LocalTextStyle.current
) {
    Text(
        text = text,
        color = color,
        fontSize = fontSize,
        fontStyle = fontStyle,
        fontWeight = fontWeight,
        fontFamily = fontFamily,
        letterSpacing = letterSpacing,
        textDecoration = textDecoration,
        textAlign = textAlign,
        lineHeight = lineHeight,
        overflow = overflow,
        softWrap = softWrap,
        maxLines = maxLines,
        minLines = minLines,
        onTextLayout = onTextLayout,
        style = style,
        modifier = modifier.drawWithContent {
            drawContent()
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color.Transparent, fadeColor),
                    startX = size.width * fadeStartPct,
                    endX = size.width
                ), size = size
            )
        })
}