package ios.silv.gembrowse

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.retain.retain
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlinx.datetime.format

data class HomeItem(
    val url: String,
    val title: String? = null,
    val time: String? = null,
)

data class HomeUiState(
    val incognito: Boolean = false,
    val recentlyViewed: List<HomeItem>,
    val bookmarked: List<HomeItem>
)

sealed interface HomeEvent {
    data object ToggleIncognito : HomeEvent
    data class CreateTab(val url: String?) : HomeEvent
}

private val startLinks = listOf(
    HomeItem("gemini://geminiprotocol.net/docs/", "Gemini protocol docs"),
    HomeItem("gemini://gemi.dev/tests/220px-Cat_flap.jpg", "Image test"),
)

@OptIn(DependencyAccessor::class)
@Composable
fun homePresenter(
    backStack: SnapshotStateStack<Route>,
    events: EventFlow<HomeEvent>,
    db: AppDatabase = commonDeps.database,
    historyDao: HistoryDao = commonDeps.historyDao,
    bookmarkDao: BookmarkDao = commonDeps.bookmarkDao,
    settings: Settings = commonDeps.settingsStore,
): HomeUiState {
    var incognito by retain { mutableStateOf(false) }

    val recent by produceRetainedState(emptyList<HomeItem>(), historyDao) {
        historyDao.observeRecent(10).collect { entities ->
            value = entities.map {
                HomeItem(
                    url = it.url,
                    title = it.title,
                    time = localDateTime(it.lastVisitedAt).format(UiHistoryModel.timeFormat),
                )
            }
        }
    }

    val bookmarked by produceRetainedState(emptyList<HomeItem>(), bookmarkDao) {
        bookmarkDao.observeAll().collect { bookmarks ->
            value = bookmarks.map { HomeItem(url = it.url) }
        }
    }

    EventEffect(events) { event ->
        when (event) {
            is HomeEvent.CreateTab -> {
                val tab = db.createTab(event.url)
                requireNotNull(tab)
                backStack.push(TabRoute(tab.id))
            }

            HomeEvent.ToggleIncognito -> incognito = !incognito
        }
    }

    return HomeUiState(
        incognito = incognito,
        recentlyViewed = recent,
        bookmarked = bookmarked
    )
}

@Composable
fun HomeContent(
    eventsFlow: EventFlow<HomeEvent>,
    backStack: SnapshotStateStack<Route>,
    state: HomeUiState,
) {
    val containerColor by animateColorAsState(
        if (state.incognito) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.background
        },
        label = "incog-background-color"
    )
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    // order must match the items in std-out
    val sections = listOf(
        "bookmarked" to state.bookmarked,
        "recently viewed" to state.recentlyViewed,
        "start here" to startLinks,
    )

    Scaffold(
        containerColor = containerColor,
        topBar = {
            HomeTopAppBar(containerColor, eventsFlow, backStack)
        },
        contentWindowInsets = ScaffoldDefaults.contentWindowInsets.only(
            WindowInsetsSides.Horizontal
        ),
        modifier = Modifier.fillMaxSize()
    ) { paddingValues ->
        DraggableNavLayout(
            modifier = Modifier.padding(paddingValues),
            navBlock = {
                TerminalSection(
                    label = { TerminalSectionDefaults.Label("nav") }
                ) {
                    LazyColumn(Modifier.fillMaxSize()) {
                        sections.forEachIndexed { index, (label, items) ->
                            item(key = label) {
                                TextButton(
                                    onClick = {
                                        scope.launch { listState.animateScrollToItem(index) }
                                    },
                                    shape = RectangleShape,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        "$label [${items.size}]",
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                                HorizontalDivider()
                            }
                        }
                    }
                }
            },
            stdOutBlock = {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = TerminalSectionDefaults.horizontalPadding),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    sections.forEach { (label, items) ->
                        item(key = label) {
                            TerminalItemsBlock(label, items) { url ->
                                eventsFlow.tryEmit(HomeEvent.CreateTab(url))
                            }
                        }
                    }
                }
            }
        )
    }
}

@Composable
private fun TerminalItemsBlock(
    label: String,
    items: List<HomeItem>,
    onOpen: (url: String) -> Unit,
) {
    TerminalSection(
        modifier = Modifier.fillMaxWidth(),
        label = { TerminalSectionDefaults.Label(label) }
    ) {
        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            if (items.isEmpty()) {
                Text(
                    "$ ls: no $label pages yet",
                    style = mono(MaterialTheme.colorScheme.onSurfaceVariant),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
            items.forEach { item ->
                HomeListItem(
                    item = item,
                    // recent rows lead with a time, the rest with a marker
                    marker = item.time ?: if (label == "bookmarked") "*" else ">",
                    onClick = { onOpen(item.url) },
                )
            }
        }
    }
}

@Composable
private fun HomeListItem(
    item: HomeItem,
    marker: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(marker, style = mono(MaterialTheme.colorScheme.primary))
        Column(Modifier.weight(1f)) {
            Text(
                text = item.title ?: item.url.substringAfter("://").substringBefore('/'),
                style = mono(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = item.url,
                style = mono(MaterialTheme.colorScheme.onSurfaceVariant),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeTopAppBar(
    containerColor: Color,
    eventsFlow: EventFlow<HomeEvent>,
    backStack: SnapshotStateStack<Route>,
) {
    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(containerColor = containerColor),
        title = { TerminalTitle("Gemini Browser") },
        actions = {
            TopBarAction(
                label = BarAction.Settings.label,
                glyph = BarAction.Settings.glyph,
                containerColor = containerColor,
                onClick = { backStack.push(SettingsRoute) }
            )
            TopBarAction(
                label = BarAction.Incognito.label,
                glyph = BarAction.Incognito.glyph,
                containerColor = containerColor,
                onClick = { eventsFlow.tryEmit(HomeEvent.ToggleIncognito) }
            )
            TopBarAction(
                label = BarAction.History.label,
                glyph = BarAction.History.glyph,
                containerColor = containerColor,
                onClick = { backStack.push(HistoryRoute) }
            )
        }
    )
}

@Composable
private fun TopBarAction(
    label: String,
    glyph: String,
    containerColor: Color,
    onClick: () -> Unit,
) {
    TerminalSectionButton(
        modifier = Modifier.padding(start = 4.dp),
        containerColor = containerColor,
        label = { TerminalSectionDefaults.Label(label) },
        onClick = onClick
    ) {
        Text(
            text = glyph,
            style = mono(),
            modifier = Modifier.padding(horizontal = 12.dp)
        )
    }
}