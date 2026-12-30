@file:OptIn(ExperimentalMaterial3Api::class)

package ios.silv.gembrowse

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.retain.retain
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.ktor.http.Url
import kotlinx.coroutines.flow.flatMapLatest


data class BookmarkState(
    val folders: List<FolderRow> = emptyList(),
    val selectedFolder: FolderRow? = null,
    val bookmarks: List<BookmarkEntity>
)

sealed interface BookmarkEvent {
    data class CreateFolder(val name: String) : BookmarkEvent
    data class SelectFolder(val id: Long? = null) : BookmarkEvent
}

@OptIn(DependencyAccessor::class)
@Composable
fun bookmarkPresenter(
    backStack: SnapshotStateStack<Route>,
    events: EventFlow<BookmarkEvent>,
    folderId: Long?,
    bookmarkDao: BookmarkDao = commonDeps.bookmarkDao
): BookmarkState {

    var selectedFolderId by retain { mutableStateOf<Long?>(null) }
    val folderRows by produceRetainedState(emptyList()) {
        bookmarkDao.observeFolders().collect { folderRows ->
            value = folderRows
        }
    }

    val selected by remember {
        derivedStateOf {
            folderRows.firstOrNull { f -> f.id == selectedFolderId }
        }
    }

    val bookmarksInFolder by produceRetainedState(emptyList()) {
        snapshotFlow { selectedFolderId }
            .flatMapLatest { id ->
                bookmarkDao.observeInFolder(id)
            }
            .collect { bookmarks ->
                value = bookmarks
            }
    }

    EventEffect(events) { event ->
        when (event) {
            is BookmarkEvent.CreateFolder -> {
                bookmarkDao.createFolder(event.name)
            }

            is BookmarkEvent.SelectFolder -> selectedFolderId = event.id
        }
    }

    return BookmarkState(
        folders = folderRows,
        selectedFolder = selected,
        bookmarks = bookmarksInFolder
    )
}

@Composable
private fun bookmarkTitle(url: String, title: String?) = remember(url, title) {
    runCatching {
        title ?: Url(url).host
    }.getOrDefault(url.take(10))
}

@Composable
fun BookmarkScreen(
    backStack: SnapshotStateStack<Route>,
    state: BookmarkState,
    events: EventFlow<BookmarkEvent>
) {
    var createFolderDialogVisible by retain {
        mutableStateOf(false)
    }

    if (createFolderDialogVisible) {
        CreateFolderDialog(
            onDismiss = { createFolderDialogVisible = false },
            onConfirm = {
                events.tryEmit(BookmarkEvent.CreateFolder(it))
                createFolderDialogVisible = false
            }
        )
    }

    val folder = state.selectedFolder
    val folders = if (folder == null) state.folders else emptyList()

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    if (folder != null) {
                        TerminalBarButton("<", "Back to bookmarks", {
                            events.tryEmit(BookmarkEvent.SelectFolder())
                        })
                    }
                },
                title = { TerminalTitle(folder?.name ?: "Bookmarks") },
                actions = {
                    if (folder == null) {
                        TerminalBarButton("+", "New folder", { createFolderDialogVisible = true })
                    }
                }
            )
        },
    ) { paddingValues ->
        TerminalSection(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = TerminalSectionDefaults.horizontalPadding),
            label = { TerminalSectionDefaults.Label(if (folder == null) "bookmarks" else "folder") }
        ) {
            LazyColumn(Modifier.fillMaxSize()) {
                if (folders.isEmpty() && state.bookmarks.isEmpty()) {
                    item(key = "empty") {
                        Text(
                            "$ ls: no bookmarks yet",
                            style = mono(MaterialTheme.colorScheme.onSurfaceVariant),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                        )
                    }
                }
                items(
                    items = folders,
                    key = { row -> "folder:${row.id}" },
                    contentType = { "folder" }
                ) { row ->
                    FolderListItem(
                        folder = row,
                        selected = false,
                        onClick = {
                            events.tryEmit(BookmarkEvent.SelectFolder(row.id))
                        },
                        onLongClick = {},
                        onMoreClick = {},
                    )
                }
                items(
                    items = state.bookmarks,
                    key = { bookmark -> "bookmark:${bookmark.id}" },
                    contentType = { "bookmark" }
                ) { bookmark ->
                    BookmarkListItem(
                        bookmark = bookmark,
                        selected = false,
                        onClick = {},
                        onLongClick = {},
                        onMoreClick = {},
                    )
                }
            }
        }
    }
}

@Composable
private fun CreateFolderDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var name by retain { mutableStateOf("") }
    AlertDialog(
        modifier = modifier.border(1.dp, MaterialTheme.colorScheme.primary, RectangleShape),
        onDismissRequest = onDismiss,
        shape = RectangleShape,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("$ mkdir", style = mono(MaterialTheme.colorScheme.primary)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                shape = RectangleShape,
                textStyle = mono(),
                placeholder = { Text("folder name", style = mono()) },
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(name) },
                enabled = name.isNotBlank(),
                shape = RectangleShape,
            ) {
                Text("create", style = MaterialTheme.typography.labelSmall)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, shape = RectangleShape) {
                Text("cancel", style = MaterialTheme.typography.labelSmall)
            }
        },
    )
}

@Composable
fun BookmarkListItem(
    bookmark: BookmarkEntity,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TerminalRow(
        marker = if (selected) "[x]" else "*",
        title = bookmarkTitle(bookmark.url, bookmark.title),
        subtitle = bookmark.url,
        selected = selected,
        onClick = onClick,
        onLongClick = onLongClick,
        onMoreClick = onMoreClick,
        modifier = modifier,
    )
}

@Composable
fun FolderListItem(
    folder: FolderRow,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TerminalRow(
        marker = if (selected) "[x]" else "/",
        title = folder.name,
        subtitle = "bookmarks: ${folder.bookmarkCount}",
        selected = selected,
        onClick = onClick,
        onLongClick = onLongClick,
        onMoreClick = onMoreClick,
        modifier = modifier,
    )
}

@Composable
private fun TerminalRow(
    marker: String,
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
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
        Text(marker, style = mono(MaterialTheme.colorScheme.primary))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = mono(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = mono(MaterialTheme.colorScheme.onSurfaceVariant),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        TextAction("⋮", "More options", onMoreClick)
    }
}