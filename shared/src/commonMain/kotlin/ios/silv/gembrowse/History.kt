@file:OptIn(ExperimentalCoroutinesApi::class)

package ios.silv.gembrowse

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.retain.retain
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.SnapshotStateSet
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import androidx.paging.InvalidatingPagingSourceFactory
import androidx.paging.LoadState
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemContentType
import androidx.paging.compose.itemKey
import androidx.paging.insertSeparators
import androidx.paging.map
import io.ktor.http.Url
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.format
import kotlinx.datetime.format.MonthNames
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.collections.emptyList
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

// seq makes a second tap on the same day count as a new jump
data class Jump(val date: LocalDate, val seq: Int)

data class HistoryState(
    val query: String,
    val items: LazyPagingItems<UiHistoryModel>,
    val selected: SnapshotStateSet<Long>,
    val days: List<DayCount>,
    val jump: Jump?,
)

sealed interface HistoryEvent {
    data class UpdateQuery(val text: String) : HistoryEvent
    data class MultiSelectItem(val item: UiHistoryModel.HistoryModel) : HistoryEvent
    data object ResetSelect : HistoryEvent
    data object DeleteMultiSelected : HistoryEvent
    data class DeleteItem(val item: UiHistoryModel.HistoryModel) : HistoryEvent
    data class DeleteTimeRange(val range: ClearHistoryRange) : HistoryEvent
    data class JumpTo(val date: LocalDate) : HistoryEvent
}

sealed class UiHistoryModel {
    class HistoryModel(
        val visitId: Long,
        val visitedAt: Long,
        val historyId: Long,
        val url: String,
        val title: String?
    ) : UiHistoryModel() {
        constructor(visit: VisitRow) : this(
            visit.visitId, visit.visitedAt, visit.historyId, visit.url, visit.title,
        )

        @Composable
        fun hostName() = remember(url, title) {
            runCatching {
                Url(url).host
            }.getOrDefault(url.take(10))
        }
    }

    class SeparatorModel(val date: String) : UiHistoryModel()

    companion object {
        val timeZone = TimeZone.currentSystemDefault()
        val dateFormat = LocalDateTime.Format {
            monthName(MonthNames.ENGLISH_FULL)
            chars(" ")
            day()
            chars(", ")
            year()
        }
        val timeFormat = LocalDateTime.Format {
            hour()
            chars(":")
            minute()
        }
    }
}

internal fun localDateTime(epochSeconds: Long): LocalDateTime =
    Instant.fromEpochSeconds(epochSeconds).toLocalDateTime(UiHistoryModel.timeZone)

private fun formatDateString(visitTime: Long): String =
    localDateTime(visitTime).format(UiHistoryModel.dateFormat)

private fun shouldSeparate(
    before: UiHistoryModel.HistoryModel,
    after: UiHistoryModel.HistoryModel,
): Boolean =
    localDateTime(before.visitedAt).date != localDateTime(after.visitedAt).date

@OptIn(DependencyAccessor::class)
@Composable
fun historyPresenter(
    backStack: SnapshotStateStack<Route>,
    events: EventFlow<HistoryEvent>,
    db: AppDatabase = commonDeps.database,
    historyDao: HistoryDao = commonDeps.historyDao,
): HistoryState {

    val scope = rememberRetainedCoroutineScope()
    var query by retain { mutableStateOf("") }
    val selectedIds = retain { mutableStateSetOf<Long>() }
    var jump by retain { mutableStateOf<Jump?>(null) }


    val pagingItems = key(jump) {
        val flow: Flow<PagingData<UiHistoryModel>> = retain {
            // exclusive upper bound: the start of the following day
            val initialKey = jump?.let {
                VisitKey(
                    visitedAt = it.date.plus(1, DateTimeUnit.DAY)
                        .atStartOfDayIn(UiHistoryModel.timeZone).epochSeconds,
                    visitId = Long.MIN_VALUE,
                )
            }
            snapshotFlow { query }
                .map { escapeLike(it.trim()) }
                .distinctUntilChanged()
                .flatMapLatest { escaped: String ->
                    channelFlow {
                        val factory = InvalidatingPagingSourceFactory {
                            VisitPagingSource(historyDao, escaped)
                        }

                        launch {
                            db.visitChanges().collect { _: Set<String> -> factory.invalidate() }
                        }

                        Pager<VisitKey, VisitRow>(
                            initialKey = initialKey,
                            config = PagingConfig(pageSize = 50),
                            pagingSourceFactory = { factory() },
                        ).flow.collect { page: PagingData<VisitRow> -> send(page) }
                    }
                }
                .map { pagingData: PagingData<VisitRow> ->
                    val models = pagingData.map { visitRow -> UiHistoryModel.HistoryModel(visitRow) }
                    models.insertSeparators { before, after ->
                        when {
                            before == null ->
                                after?.let {
                                    UiHistoryModel.SeparatorModel(
                                        date = formatDateString(it.visitedAt)
                                    )
                                }

                            after == null -> UiHistoryModel.SeparatorModel("end of history")

                            shouldSeparate(before, after) ->
                                UiHistoryModel.SeparatorModel(date = formatDateString(after.visitedAt))

                            else -> null
                        }
                    }
                }
                .cachedIn(scope)
        }
        flow.collectAsLazyPagingItems()
    }

    val days by retain {
        snapshotFlow { query }
            .map { escapeLike(it.trim()) }
            .distinctUntilChanged()
            .flatMapLatest { historyDao.observeDayCounts(it) }
            .map { rows -> rows.map { DayCount(LocalDate.parse(it.day), it.count) } }
    }.collectAsState(emptyList())

    EventEffect(events) { event ->
        when (event) {
            is HistoryEvent.MultiSelectItem -> {
                if (!selectedIds.add(event.item.visitId)) {
                    selectedIds.remove(event.item.visitId)
                }
            }

            HistoryEvent.ResetSelect -> selectedIds.clear()
            is HistoryEvent.DeleteItem -> {
                historyDao.deleteHistory(event.item.historyId)
            }

            HistoryEvent.DeleteMultiSelected -> {
                historyDao.deleteHistory(selectedIds.toList())
                selectedIds.clear()
            }

            is HistoryEvent.DeleteTimeRange -> {
                val (from, to) = event.range.getFromTo()
                historyDao.clearRange(from, to)
            }
            is HistoryEvent.UpdateQuery -> {
                query = event.text
                jump = null
            }
            is HistoryEvent.JumpTo -> jump = Jump(event.date, (jump?.seq ?: 0) + 1)
        }
    }

    return HistoryState(
        query = query,
        items = pagingItems,
        selected = selectedIds,
        days = days,
        jump = jump
    )
}

@Composable
fun HistoryScreen(
    state: HistoryState,
    events: EventFlow<HistoryEvent>,
    backStack: SnapshotStateStack<Route>,
) {
    var topBarState by retain { mutableStateOf(TopBarState.Default) }
    var showClearTimeRangeDialog by retain { mutableStateOf(false) }

    val listState = key(state.jump) { rememberLazyListState() }

    val currentDate by remember(listState, state.items) {
        derivedStateOf {
            (listState.firstVisibleItemIndex until state.items.itemCount)
                .firstNotNullOfOrNull { state.items.peek(it) as? UiHistoryModel.HistoryModel }
                ?.let { localDateTime(it.visitedAt).date }
        }
    }

    fun handleBack() {
        when (topBarState) {
            TopBarState.Default -> backStack.pop()
            TopBarState.Edit -> {
                events.tryEmit(HistoryEvent.ResetSelect)
                topBarState = TopBarState.Default
            }

            TopBarState.Search -> {
                events.tryEmit(HistoryEvent.UpdateQuery(""))
                topBarState = TopBarState.Default
            }
        }
    }

    NavigationBackHandler(
        state = rememberNavigationEventState(currentInfo = NavigationEventInfo.None),
        isBackEnabled = topBarState != TopBarState.Default || backStack.canPop,
        onBackCompleted = { handleBack() },
    )

    if (showClearTimeRangeDialog) {
        ClearHistoryDialog(
            onDismiss = { showClearTimeRangeDialog = false },
            onConfirm = { range ->
                events.tryEmit(HistoryEvent.DeleteTimeRange(range))
                showClearTimeRangeDialog = false
            }
        )
    }

    Scaffold(
        topBar = {
            HistoryTopBar(
                topBarState = topBarState,
                query = state.query,
                selected = state.selected.size,
                onBack = { handleBack() },
                onSearchSelected = { topBarState = TopBarState.Search },
                onQueryChange = { events.tryEmit(HistoryEvent.UpdateQuery(it)) },
                onShareSelected = { /* TODO: share selected visits */ },
                onDeleteSelected = {
                    if (topBarState == TopBarState.Edit) {
                        events.tryEmit(HistoryEvent.DeleteMultiSelected)
                        topBarState = TopBarState.Default
                    } else {
                        showClearTimeRangeDialog = true
                    }
                },
            )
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
                    HistoryNav(
                        lazyListState = listState,
                        days = state.days,
                        current = currentDate,
                        onJump = { events.tryEmit(HistoryEvent.JumpTo(it)) },
                    )
                }
            },
            stdOutBlock = {
                TerminalSection(
                    label = { TerminalSectionDefaults.Label("std-out") }
                ) {
                    HistoryList(
                        state = state,
                        editing = topBarState == TopBarState.Edit,
                        onSelect = { events.tryEmit(HistoryEvent.MultiSelectItem(it)) },
                        onStartEditing = {
                            topBarState = TopBarState.Edit
                            events.tryEmit(HistoryEvent.MultiSelectItem(it))
                        },
                        onDelete = { events.tryEmit(HistoryEvent.DeleteItem(it)) },
                    )
                }
            },
        )
    }
}

@Composable
private fun HistoryList(
    state: HistoryState,
    editing: Boolean,
    onSelect: (UiHistoryModel.HistoryModel) -> Unit,
    onStartEditing: (UiHistoryModel.HistoryModel) -> Unit,
    onDelete: (UiHistoryModel.HistoryModel) -> Unit,
) {
    if (state.items.itemCount == 0 && state.items.loadState.refresh is LoadState.NotLoading) {
        Box(Modifier.fillMaxSize().padding(12.dp)) {
            Text(
                text = if (state.query.isBlank()) {
                    "# no history yet. pages you visit show up here."
                } else {
                    "grep: no matches for \"${state.query}\""
                },
                style = mono(MaterialTheme.colorScheme.onSurfaceVariant),
            )
        }
        return
    }

    LazyColumn(Modifier.fillMaxSize()) {
        items(
            count = state.items.itemCount,
            key = state.items.itemKey { item ->
                when (item) {
                    is UiHistoryModel.HistoryModel -> "visit-${item.visitId}"
                    is UiHistoryModel.SeparatorModel -> "header-${item.date}"
                }
            },
            contentType = state.items.itemContentType { item ->
                when (item) {
                    is UiHistoryModel.HistoryModel -> "visit"
                    is UiHistoryModel.SeparatorModel -> "header"
                }
            },
        ) { idx ->
            when (val item = state.items[idx]) {
                null -> Unit
                is UiHistoryModel.SeparatorModel -> Text(
                    text = "# ${item.date}",
                    style = mono(MaterialTheme.colorScheme.secondary),
                    modifier = Modifier.padding(start = 12.dp, top = 12.dp, bottom = 4.dp)
                )

                is UiHistoryModel.HistoryModel -> HistoryListItem(
                    item = item,
                    editing = editing,
                    selected = editing && item.visitId in state.selected,
                    onClick = { if (editing) onSelect(item) },
                    onLongClick = { if (!editing) onStartEditing(item) },
                    onCloseClick = { onDelete(item) },
                )
            }
        }
    }
}

@Composable
private fun HistoryListItem(
    item: UiHistoryModel.HistoryModel,
    editing: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onCloseClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val time = remember(item.visitedAt) {
        localDateTime(item.visitedAt).format(UiHistoryModel.timeFormat)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(
                if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(start = 12.dp, top = 6.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = if (editing) {
                if (selected) "[x]" else "[ ]"
            } else {
                time
            },
            style = mono(MaterialTheme.colorScheme.primary),
        )
        Column(Modifier.weight(1f)) {
            Text(
                text = item.title ?: item.hostName(),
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
        if (!editing) {
            TextAction("x", "Remove from history", onCloseClick)
        }
    }
}

enum class ClearHistoryRange(val label: String) {
    LastHour("Last hour"),
    TodayAndYesterday("Today and yesterday"),
    Everything("Everything");

    fun getFromTo(): Pair<Long, Long> {
        val zone = TimeZone.currentSystemDefault()
        val now = Clock.System.now()
        val today = now.toLocalDateTime(zone).date

        return when (this) {
            LastHour -> (now - 1.hours).epochSeconds to now.epochSeconds + 1
            TodayAndYesterday -> today
                .minus(1, DateTimeUnit.DAY)
                .atStartOfDayIn(zone).epochSeconds to now.epochSeconds + 1

            Everything -> 0L to Long.MAX_VALUE
        }
    }
}

@Composable
private fun ClearHistoryDialog(
    onDismiss: () -> Unit,
    onConfirm: (ClearHistoryRange) -> Unit,
    initialRange: ClearHistoryRange = ClearHistoryRange.LastHour,
) {
    var selected by rememberSaveable { mutableStateOf(initialRange) }

    Dialog(onDismissRequest = onDismiss) {
        TerminalSection(
            modifier = Modifier.background(MaterialTheme.colorScheme.background),
            label = { TerminalSectionDefaults.Label("rm -r history") },
            borderColor = MaterialTheme.colorScheme.primary,
        ) {
            Column(Modifier.fillMaxWidth().padding(12.dp).selectableGroup()) {
                ClearHistoryRange.entries.forEach { range ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = range == selected,
                                onClick = { selected = range },
                                role = Role.RadioButton,
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TerminalRadioButton(
                            checked = range == selected,
                            onCheckedChange = { selected = range }
                        )
                        Text(range.label, style = mono(), modifier = Modifier.weight(1f))
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextAction("[cancel]", "Cancel", onDismiss)
                    TextAction("[clear]", "Clear history", { onConfirm(selected) })
                }
            }
        }
    }
}

private enum class TopBarState {
    Default,
    Edit,
    Search
}

@Composable
private fun HistoryTopBar(
    topBarState: TopBarState,
    query: String,
    selected: Int,
    onBack: () -> Unit,
    onSearchSelected: () -> Unit,
    onQueryChange: (String) -> Unit,
    onShareSelected: () -> Unit,
    onDeleteSelected: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.background) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(TopAppBarDefaults.windowInsets)
                .padding(4.dp)
                .height(TopAppBarDefaults.TopAppBarExpandedHeight),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BarButton(
                label = if (topBarState == TopBarState.Edit) "cancel" else "cd ..",
                glyph = "<-",
                description = "Back",
                onClick = onBack,
            )
            when (topBarState) {
                TopBarState.Default -> {
                    Box(Modifier.weight(1f)) { TerminalTitle("History") }
                    BarButton("grep", "/", "Search history", onSearchSelected)
                    BarButton("rm", "-r", "Clear history", onDeleteSelected)
                }

                TopBarState.Edit -> {
                    Text(
                        text = "$selected selected",
                        style = mono(),
                        modifier = Modifier.weight(1f),
                    )
                    BarButton("share", ">>", "Share selected", onShareSelected)
                    BarButton("rm", "-f", "Delete selected", onDeleteSelected)
                }

                TopBarState.Search -> SearchField(
                    query = query,
                    onQueryChange = onQueryChange,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current

    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    TerminalSection(
        modifier = modifier,
        label = { TerminalSectionDefaults.Label("grep") },
        borderColor = MaterialTheme.colorScheme.primary,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("> ", style = mono(MaterialTheme.colorScheme.primary))
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier.weight(1f).focusRequester(focusRequester),
                singleLine = true,
                textStyle = mono(),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                    imeAction = ImeAction.Search,
                ),
                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
            )
            if (query.isNotEmpty()) {
                TextAction("^C", "Clear search", { onQueryChange("") })
            }
        }
    }
}

@Composable
private fun BarButton(
    label: String,
    glyph: String,
    description: String,
    onClick: () -> Unit,
) {
    TerminalSectionButton(
        label = { TerminalSectionDefaults.Label(label) },
        onClick = onClick,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .semantics { contentDescription = description },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = glyph,
                style = mono(MaterialTheme.colorScheme.primary),
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
    }
}

@Composable
fun TextAction(text: String, description: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description }
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = mono(), modifier = Modifier.clearAndSetSemantics {})
    }
}

data class DayCount(val date: LocalDate, val count: Int)

private fun LocalDate.monthKey() = "$year-${month.name}"

@Composable
fun HistoryNav(
    days: List<DayCount>,
    current: LocalDate?,
    onJump: (LocalDate) -> Unit,
    lazyListState: LazyListState,
) {
    val today = Clock.System.now().toLocalDateTime(UiHistoryModel.timeZone).date
    val yesterday = today.minus(1, DateTimeUnit.DAY)
    // newline separated so it can be saved
    var expanded by rememberSaveable { mutableStateOf("") }
    val open = expanded.split('\n').toSet()

    LazyColumn(
        state = lazyListState,
        modifier = Modifier.fillMaxSize()
    ) {
        item { NavRow("~/history") }
        days.groupBy { it.date.monthKey() }.forEach { (month, entries) ->
            val first = entries.first().date
            val thisMonth = first.monthKey() == today.monthKey()
            if (!thisMonth) {
                item(key = month) {
                    val year = if (first.year == today.year) "" else " ${first.year}"
                    NavRow(
                        name = "${first.month.name.take(3).lowercase()}$year/",
                        count = entries.sumOf { it.count },
                        selected = month !in open && current?.monthKey() == month,
                        onClick = {
                            val next = if (month in open) open - month else open + month
                            expanded = next.joinToString("\n")
                        },
                    )
                }
            }
            if (thisMonth || month in open) {
                entries.forEach { (date, count) ->
                    item(key = date.toString()) {
                        NavRow(
                            name = when (date) {
                                today -> "today/"
                                yesterday -> "yest/"
                                else -> "${date.dayOfWeek.name.take(3).lowercase()} ${date.day}/"
                            },
                            count = count,
                            selected = date == current,
                            onClick = { onJump(date) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NavRow(
    name: String,
    count: Int? = null,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val color = if (selected) MaterialTheme.colorScheme.primary
    else MaterialTheme.colorScheme.onBackground

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) {
                    Modifier.clickable(onClick = onClick).minimumInteractiveComponentSize()
                } else Modifier
            )
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text((if (selected) "> " else "  ") + name, style = mono(color), maxLines = 1)
        if (count != null) {
            Text("$count", style = mono(MaterialTheme.colorScheme.onSurfaceVariant))
        }
    }
}

@Preview
@Composable
private fun PreviewHistoryListItem() {
    val item = remember {
        UiHistoryModel.HistoryModel(
            visitId = 0,
            visitedAt = Clock.System.now().epochSeconds,
            historyId = 1,
            url = "gemini://geminiprotocol.net/x/s/z",
            title = "tab title thing"
        )
    }
    MaterialTheme {
        Surface {
            Column {
                HistoryListItem(
                    item,
                    editing = false,
                    selected = false,
                    onClick = {},
                    onLongClick = {},
                    onCloseClick = {}
                )
                HistoryListItem(
                    item,
                    editing = false,
                    selected = false,
                    onClick = {},
                    onLongClick = {},
                    onCloseClick = {}
                )
            }
        }
    }
}