package com.alvnote.app.ui.notes

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.alvnote.app.R
import com.alvnote.app.ui.components.AlvnoteTextField
import com.alvnote.app.ui.components.AlvnoteTopBar
import com.alvnote.app.ui.components.NoteCard
import com.alvnote.app.ui.editor.NoteEditorScreen
import com.alvnote.app.ui.theme.AlvnoteSpacing
import com.alvnote.app.ui.theme.AlvnoteTheme
import com.alvnote.app.vault.VaultController
import com.alvnote.core.data.repo.AttachmentRef
import com.alvnote.core.data.repo.DecryptedNote
import com.alvnote.core.data.repo.NotesRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID

private sealed interface WorkspaceFilter {
    data object All : WorkspaceFilter
    data class Notebook(val name: String) : WorkspaceFilter
    data object Archive : WorkspaceFilter
    data object Trash : WorkspaceFilter
}

private data class NotebookTreeNode(
    val fullPath: String,
    val name: String,
    val depth: Int,
    val count: Int,
    val hasChildren: Boolean,
    val parentPath: String?,
)

@Composable
fun NotesScreen(
    repository: NotesRepository,
    vaultController: VaultController,
    accountEmail: String? = null,
    planTier: String = "free",
    customNotebooks: List<String> = emptyList(),
    onCreateNotebook: ((String) -> Unit)? = null,
    onSync: (suspend () -> String?)? = null,
    onLoadAttachment: (suspend (AttachmentRef) -> ByteArray)? = null,
    onAddAttachment: (suspend (noteId: String, uri: Uri) -> AttachmentRef)? = null,
    onScheduleSync: (() -> Unit)? = null,
    onPickingMediaChanged: ((Boolean) -> Unit)? = null,
    onPurgeNote: (suspend (String) -> Unit)? = null,
    onOpenSettings: (() -> Unit)? = null,
) {
    val allNonDeletedNotes by repository.observeNotes().collectAsState(initial = emptyList())
    val activeNotes = remember(allNonDeletedNotes) { allNonDeletedNotes.filter { !it.isArchived } }
    val archivedNotes = remember(allNonDeletedNotes) { allNonDeletedNotes.filter { it.isArchived } }
    val trashNotes by repository.observeTrash().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val colors = AlvnoteTheme.colors

    var filter by remember { mutableStateOf<WorkspaceFilter>(WorkspaceFilter.All) }
    var editingNote by remember { mutableStateOf<DecryptedNote?>(null) }
    var isCreating by remember { mutableStateOf(false) }
    var isSyncing by remember { mutableStateOf(false) }
    var showCreateNotebookDialog by remember { mutableStateOf(false) }
    var selectedNoteIds by remember { mutableStateOf(setOf<String>()) }
    var activeMenuNoteId by remember { mutableStateOf<String?>(null) }
    val expandedState = remember { mutableStateMapOf<String, Boolean>() }

    LaunchedEffect(filter) {
        selectedNoteIds = emptySet()
        activeMenuNoteId = null
    }

    val notebookNodes = remember(activeNotes, customNotebooks) {
        buildNotebookTree(activeNotes, customNotebooks)
    }

    val displayedNotes = remember(filter, activeNotes, archivedNotes, trashNotes) {
        val list = when (val current = filter) {
            WorkspaceFilter.All -> activeNotes
            is WorkspaceFilter.Notebook -> activeNotes.filter { note ->
                val nb = normalizeNotebookPath(note.notebook)
                nb == current.name || nb.startsWith("${current.name}/")
            }
            WorkspaceFilter.Archive -> archivedNotes
            WorkspaceFilter.Trash -> trashNotes
        }
        if (filter == WorkspaceFilter.Trash) list else list.sortedByDescending { it.isPinned }
    }

    fun triggerSync(showSuccessToast: Boolean, showErrorToast: Boolean = showSuccessToast) {
        val syncAction = onSync ?: return
        if (isSyncing) return
        scope.launch {
            isSyncing = true
            try {
                val summary = syncAction()
                if (summary != null && (showSuccessToast || summary.startsWith("Gagal unggah"))) {
                    snackbarHostState.showSnackbar(summary)
                }
            } catch (t: Throwable) {
                if (showErrorToast) {
                    snackbarHostState.showSnackbar(t.message ?: "Sinkronisasi gagal")
                }
            } finally {
                isSyncing = false
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current

    // 1. Sinkron otomatis saat masuk atau kembali ke foreground (ON_RESUME).
    DisposableEffect(lifecycleOwner, onSync != null) {
        if (onSync == null) return@DisposableEffect onDispose {}
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                triggerSync(showSuccessToast = false)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // 2. Polling setiap 15 detik saat layar terlihat (berhenti otomatis di background).
    LaunchedEffect(lifecycleOwner, onSync != null) {
        if (onSync == null) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                delay(15_000L)
                triggerSync(showSuccessToast = false)
            }
        }
    }

    // 3. Sinkron otomatis saat koneksi internet kembali tersedia.
    DisposableEffect(context, onSync != null) {
        if (onSync == null) return@DisposableEffect onDispose {}
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return@DisposableEffect onDispose {}
        val activeCaps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        var wasDisconnected = activeCaps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) != true
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                if (wasDisconnected) {
                    wasDisconnected = false
                    scope.launch {
                        triggerSync(showSuccessToast = false)
                    }
                }
            }

            override fun onLost(network: Network) {
                val currentCaps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }
                if (currentCaps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) != true) {
                    wasDisconnected = true
                }
            }
        }
        val registered = runCatching {
            cm.registerDefaultNetworkCallback(callback)
        }.isSuccess
        onDispose {
            if (registered) {
                runCatching { cm.unregisterNetworkCallback(callback) }
            }
        }
    }

    if (isCreating || editingNote != null) {
        val noteIdForSession = remember(isCreating, editingNote) {
            editingNote?.id ?: UUID.randomUUID().toString()
        }
        NoteEditorScreen(
            noteId = noteIdForSession,
            initial = editingNote,
            onLoadAttachment = onLoadAttachment,
            onAddAttachment = onAddAttachment,
            onPickingMediaChanged = onPickingMediaChanged,
            onBack = {
                isCreating = false
                editingNote = null
            },
            onAutoSave = { title, content, savedAttachments, color, notebook, savedTags ->
                repository.saveNote(
                    id = noteIdForSession,
                    title = title,
                    content = content,
                    tags = savedTags,
                    attachments = savedAttachments,
                    color = color,
                    notebook = notebook,
                )
                if (onSync != null) {
                    scope.launch {
                        runCatching { onSync() }.onFailure { onScheduleSync?.invoke() }
                    }
                } else {
                    onScheduleSync?.invoke()
                }
            },
            onSave = { title, content, savedAttachments, color, notebook, savedTags ->
                scope.launch {
                    repository.saveNote(
                        id = noteIdForSession,
                        title = title,
                        content = content,
                        tags = savedTags,
                        attachments = savedAttachments,
                        color = color,
                        notebook = notebook,
                    )
                    isCreating = false
                    editingNote = null
                    if (onSync != null) {
                        runCatching { onSync() }.onFailure { onScheduleSync?.invoke() }
                    } else {
                        onScheduleSync?.invoke()
                    }
                }
            },
            onToggleArchive = editingNote?.let { note ->
                { nextArchived ->
                    scope.launch {
                        repository.setArchived(note.id, nextArchived)
                        editingNote = null
                        if (onSync != null) {
                            runCatching { onSync() }.onFailure { onScheduleSync?.invoke() }
                        } else {
                            onScheduleSync?.invoke()
                        }
                    }
                }
            },
            onDelete = editingNote?.let { note ->
                {
                    scope.launch {
                        repository.deleteNote(note.id)
                        editingNote = null
                        if (onSync != null) {
                            runCatching { onSync() }.onFailure { onScheduleSync?.invoke() }
                        } else {
                            onScheduleSync?.invoke()
                        }
                    }
                }
            },
        )
        return
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = colors.bgSidebar,
                drawerContentColor = colors.textPrimary,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding(),
                ) {
                    // Logo brand alvnote paling atas di menu samping
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AlvnoteSpacing.lg, vertical = AlvnoteSpacing.lg),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Image(
                            painter = painterResource(R.drawable.ic_alvnote_logo),
                            contentDescription = "Logo alvnote",
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp)),
                        )
                        Spacer(modifier = Modifier.width(AlvnoteSpacing.md))
                        Column {
                            Text(
                                text = "alvnote.",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary,
                            )
                            Text(
                                text = "Your notes. Only yours.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                            )
                        }
                    }

                    HorizontalDivider(color = colors.border)

                    // Header akun ala Notesnook
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AlvnoteSpacing.lg, vertical = AlvnoteSpacing.md),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(MaterialTheme.shapes.medium)
                                .background(colors.primaryLight),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_lock),
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Spacer(modifier = Modifier.width(AlvnoteSpacing.md))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary,
                            )
                            Text(
                                text = accountEmail ?: "Brankas Lokal",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(modifier = Modifier.width(AlvnoteSpacing.sm))
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = colors.bgSidebar,
                            border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.7f)),
                        ) {
                            Text(
                                text = planTier.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.primary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }

                    HorizontalDivider(color = colors.border)

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = AlvnoteSpacing.md),
                    ) {
                        DrawerNavRow(
                            label = stringResource(R.string.filter_all_notes),
                            iconRes = R.drawable.ic_note,
                            count = activeNotes.size,
                            selected = filter == WorkspaceFilter.All,
                            onClick = {
                                filter = WorkspaceFilter.All
                                scope.launch { drawerState.close() }
                            },
                        )

                        Spacer(modifier = Modifier.height(AlvnoteSpacing.md))

                        // Section NOTEBOOK + tombol '+'
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = AlvnoteSpacing.xl, end = AlvnoteSpacing.md, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "NOTEBOOK",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textMuted,
                            )
                            if (onCreateNotebook != null) {
                                IconButton(
                                    onClick = { showCreateNotebookDialog = true },
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_plus),
                                        contentDescription = "Buat Notebook",
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }

                        notebookNodes.forEach { node ->
                            val isVisible = isNodeVisible(node, expandedState)
                            if (isVisible) {
                                val isExpanded = expandedState[node.fullPath] ?: true
                                NotebookTreeRow(
                                    node = node,
                                    isExpanded = isExpanded,
                                    selected = filter == WorkspaceFilter.Notebook(node.fullPath),
                                    onToggleExpand = {
                                        expandedState[node.fullPath] = !isExpanded
                                    },
                                    onSelect = {
                                        filter = WorkspaceFilter.Notebook(node.fullPath)
                                        scope.launch { drawerState.close() }
                                    },
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(AlvnoteSpacing.sm))
                        HorizontalDivider(
                            color = colors.border,
                            modifier = Modifier.padding(horizontal = AlvnoteSpacing.lg),
                        )
                        Spacer(modifier = Modifier.height(AlvnoteSpacing.sm))

                        DrawerNavRow(
                            label = "Arsip",
                            iconRes = R.drawable.ic_archive,
                            count = archivedNotes.size,
                            selected = filter == WorkspaceFilter.Archive,
                            onClick = {
                                filter = WorkspaceFilter.Archive
                                scope.launch { drawerState.close() }
                            },
                        )

                        DrawerNavRow(
                            label = stringResource(R.string.filter_trash),
                            iconRes = R.drawable.ic_trash,
                            count = trashNotes.size,
                            selected = filter == WorkspaceFilter.Trash,
                            onClick = {
                                filter = WorkspaceFilter.Trash
                                scope.launch { drawerState.close() }
                            },
                        )

                        if (onOpenSettings != null) {
                            DrawerNavRow(
                                label = stringResource(R.string.action_settings),
                                iconRes = R.drawable.ic_settings,
                                count = null,
                                selected = false,
                                onClick = {
                                    scope.launch { drawerState.close() }
                                    onOpenSettings()
                                },
                            )
                        }

                        DrawerNavRow(
                            label = stringResource(R.string.action_lock),
                            iconRes = R.drawable.ic_lock,
                            count = null,
                            selected = false,
                            onClick = {
                                scope.launch { drawerState.close() }
                                vaultController.lock()
                            },
                        )
                    }

                    // Footer: Terenkripsi end-to-end
                    HorizontalDivider(color = colors.border)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AlvnoteSpacing.xl, vertical = AlvnoteSpacing.md),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AlvnoteSpacing.sm),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_shield_check),
                            contentDescription = null,
                            tint = colors.textMuted,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Terenkripsi end-to-end",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted,
                        )
                    }
                }
            }
        },
    ) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = colors.bgApp,
            topBar = {
                AlvnoteTopBar(
                    title = when (val current = filter) {
                        WorkspaceFilter.All -> stringResource(R.string.filter_all_notes)
                        is WorkspaceFilter.Notebook -> current.name
                        WorkspaceFilter.Archive -> "Arsip"
                        WorkspaceFilter.Trash -> stringResource(R.string.filter_trash)
                    },
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(
                                painter = painterResource(R.drawable.ic_menu),
                                contentDescription = "Menu",
                            )
                        }
                    },
                    actions = {
                        if (onSync != null) {
                            IconButton(
                                enabled = !isSyncing,
                                onClick = { triggerSync(showSuccessToast = true) },
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_sync),
                                    contentDescription = stringResource(R.string.action_sync),
                                    tint = if (isSyncing) colors.textMuted else colors.textPrimary,
                                )
                            }
                        }
                        if (onOpenSettings != null) {
                            IconButton(onClick = onOpenSettings) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_settings),
                                    contentDescription = stringResource(R.string.action_settings),
                                )
                            }
                        }
                    },
                )
            },
            floatingActionButton = {
                if (filter != WorkspaceFilter.Trash && selectedNoteIds.isEmpty()) {
                    FloatingActionButton(
                        onClick = {
                            editingNote = null
                            isCreating = true
                        },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_plus),
                            contentDescription = "Catatan Baru",
                        )
                    }
                }
            },
            bottomBar = {
                if (selectedNoteIds.isNotEmpty()) {
                    Surface(
                        color = colors.bgSurface,
                        tonalElevation = 3.dp,
                        shadowElevation = 6.dp,
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
                            HorizontalDivider(color = colors.border)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = AlvnoteSpacing.lg, vertical = AlvnoteSpacing.sm),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(AlvnoteSpacing.sm),
                                ) {
                                    Text(
                                        text = "${selectedNoteIds.size} dipilih",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = colors.textPrimary,
                                    )
                                    TextButton(onClick = { selectedNoteIds = emptySet() }) {
                                        Text("Batal")
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        val idsToDelete = selectedNoteIds.toList()
                                        scope.launch {
                                            if (filter == WorkspaceFilter.Trash) {
                                                var failedCount = 0
                                                for (id in idsToDelete) {
                                                    runCatching {
                                                        if (onPurgeNote != null) {
                                                            onPurgeNote(id)
                                                        } else {
                                                            repository.purgeNote(id)
                                                        }
                                                    }.onFailure { failedCount++ }
                                                }
                                                selectedNoteIds = emptySet()
                                                onScheduleSync?.invoke()
                                                if (failedCount > 0) {
                                                    snackbarHostState.showSnackbar("Gagal menghapus permanen $failedCount catatan")
                                                } else {
                                                    snackbarHostState.showSnackbar("${idsToDelete.size} catatan dihapus permanen")
                                                }
                                            } else {
                                                for (id in idsToDelete) {
                                                    repository.deleteNote(id)
                                                }
                                                selectedNoteIds = emptySet()
                                                snackbarHostState.showSnackbar("${idsToDelete.size} catatan dipindahkan ke Tempat Sampah")
                                                if (onSync != null) {
                                                    runCatching { onSync() }.onFailure { onScheduleSync?.invoke() }
                                                } else {
                                                    onScheduleSync?.invoke()
                                                }
                                            }
                                        }
                                    },
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_trash),
                                        contentDescription = "Hapus catatan terpilih",
                                        tint = colors.danger,
                                    )
                                }
                            }
                        }
                    }
                }
            },
        ) { padding ->
            if (displayedNotes.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = when (filter) {
                            WorkspaceFilter.Trash -> stringResource(R.string.empty_trash)
                            WorkspaceFilter.Archive -> "Belum ada catatan di Arsip"
                            else -> stringResource(R.string.empty_notes)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textMuted,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentPadding = PaddingValues(AlvnoteSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(AlvnoteSpacing.md),
                ) {
                    val selectionMode = selectedNoteIds.isNotEmpty()
                    items(displayedNotes, key = { it.id }) { note ->
                        val isSelected = note.id in selectedNoteIds
                        val toggleSelect = {
                            activeMenuNoteId = null
                            selectedNoteIds = if (isSelected) {
                                selectedNoteIds - note.id
                            } else {
                                selectedNoteIds + note.id
                            }
                        }
                        if (filter == WorkspaceFilter.Trash) {
                            Column(verticalArrangement = Arrangement.spacedBy(AlvnoteSpacing.xs)) {
                                NoteCard(
                                    note = note,
                                    selectionMode = selectionMode,
                                    selected = isSelected,
                                    onLongClick = { if (!isSelected) toggleSelect() },
                                    onToggleSelect = toggleSelect,
                                    onMenuClick = { activeMenuNoteId = note.id },
                                    onClick = {
                                        if (selectionMode) toggleSelect()
                                    },
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                ) {
                                    TextButton(
                                        onClick = {
                                            scope.launch {
                                                repository.restoreNote(note.id)
                                                if (onSync != null) {
                                                    runCatching { onSync() }.onFailure { onScheduleSync?.invoke() }
                                                } else {
                                                    onScheduleSync?.invoke()
                                                }
                                            }
                                        },
                                    ) {
                                        Text(stringResource(R.string.action_restore))
                                    }
                                    TextButton(
                                        onClick = {
                                            scope.launch {
                                                try {
                                                    if (onPurgeNote != null) {
                                                        onPurgeNote(note.id)
                                                    } else {
                                                        repository.purgeNote(note.id)
                                                    }
                                                    onScheduleSync?.invoke()
                                                } catch (t: Throwable) {
                                                    snackbarHostState.showSnackbar(
                                                        t.message ?: "Gagal menghapus permanen",
                                                    )
                                                }
                                            }
                                        },
                                    ) {
                                        Text(
                                            text = stringResource(R.string.action_delete_permanent),
                                            color = colors.danger,
                                        )
                                    }
                                }
                            }
                        } else {
                            NoteCard(
                                note = note,
                                selectionMode = selectionMode,
                                selected = isSelected,
                                onLongClick = { if (!isSelected) toggleSelect() },
                                onToggleSelect = toggleSelect,
                                onMenuClick = { activeMenuNoteId = note.id },
                                onClick = {
                                    if (selectionMode) {
                                        toggleSelect()
                                    } else {
                                        isCreating = false
                                        editingNote = note
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    val menuNote = activeMenuNoteId?.let { id -> displayedNotes.find { it.id == id } }
    if (menuNote != null) {
        val syncAfterMutation: () -> Unit = {
            scope.launch {
                if (onSync != null) {
                    runCatching { onSync() }.onFailure { onScheduleSync?.invoke() }
                } else {
                    onScheduleSync?.invoke()
                }
            }
        }
        val existingNotebooks = remember(notebookNodes) {
            notebookNodes.map { it.fullPath }
        }
        NoteActionBottomSheet(
            note = menuNote,
            isTrash = filter == WorkspaceFilter.Trash,
            planTier = planTier,
            existingNotebooks = existingNotebooks,
            onDismiss = { activeMenuNoteId = null },
            onSelectNote = {
                selectedNoteIds = selectedNoteIds + menuNote.id
            },
            onOpenNote = {
                isCreating = false
                editingNote = menuNote
            },
            onTogglePin = {
                scope.launch {
                    repository.setPinned(menuNote.id, !menuNote.isPinned)
                    syncAfterMutation()
                }
            },
            onToggleReadOnly = {
                scope.launch {
                    repository.setReadOnly(menuNote.id, !menuNote.isReadOnly)
                    syncAfterMutation()
                }
            },
            onToggleFavorite = {
                scope.launch {
                    repository.setFavorite(menuNote.id, !menuNote.isFavorite)
                    syncAfterMutation()
                }
            },
            onToggleLock = {
                scope.launch {
                    repository.setLocked(menuNote.id, !menuNote.isLocked)
                    syncAfterMutation()
                }
            },
            onSetReminderAt = { targetMs ->
                scope.launch {
                    repository.setReminderAt(menuNote.id, targetMs)
                    snackbarHostState.showSnackbar(
                        if (targetMs == null) "Pengingat dihapus" else "Pengingat disimpan",
                    )
                    syncAfterMutation()
                }
            },
            onToggleArchive = {
                scope.launch {
                    repository.setArchived(menuNote.id, !menuNote.isArchived)
                    syncAfterMutation()
                }
            },
            onSetNotebook = { newNb ->
                scope.launch {
                    repository.saveNote(
                        id = menuNote.id,
                        title = menuNote.title,
                        content = menuNote.content,
                        tags = menuNote.tags,
                        attachments = menuNote.attachments,
                        color = menuNote.color,
                        notebook = newNb,
                    )
                    if (newNb.isNotBlank()) onCreateNotebook?.invoke(newNb)
                    syncAfterMutation()
                }
            },
            onSetColor = { newColor ->
                scope.launch {
                    repository.saveNote(
                        id = menuNote.id,
                        title = menuNote.title,
                        content = menuNote.content,
                        tags = menuNote.tags,
                        attachments = menuNote.attachments,
                        color = newColor,
                        notebook = menuNote.notebook,
                    )
                    syncAfterMutation()
                }
            },
            onSetTags = { newTags ->
                scope.launch {
                    repository.saveNote(
                        id = menuNote.id,
                        title = menuNote.title,
                        content = menuNote.content,
                        tags = newTags,
                        attachments = menuNote.attachments,
                        color = menuNote.color,
                        notebook = menuNote.notebook,
                    )
                    syncAfterMutation()
                }
            },
            onDuplicate = {
                scope.launch {
                    repository.saveNote(
                        title = if (menuNote.title.isBlank()) "(Salinan)" else "${menuNote.title} (Salinan)",
                        content = menuNote.content,
                        tags = menuNote.tags,
                        attachments = menuNote.attachments,
                        color = menuNote.color,
                        notebook = menuNote.notebook,
                    )
                    snackbarHostState.showSnackbar("Catatan diduplikasi")
                    syncAfterMutation()
                }
            },
            onToggleSyncOff = {
                scope.launch {
                    repository.setSyncOff(menuNote.id, !menuNote.syncOff)
                    syncAfterMutation()
                }
            },
            onSetExpiresAt = { targetMs ->
                scope.launch {
                    repository.setExpiresAt(menuNote.id, targetMs)
                    snackbarHostState.showSnackbar(
                        if (targetMs == null) "Expiry dibatalkan" else "Expiry catatan disimpan",
                    )
                    syncAfterMutation()
                }
            },
            onMoveToTrash = {
                scope.launch {
                    repository.deleteNote(menuNote.id)
                    snackbarHostState.showSnackbar("Catatan dipindahkan ke Tempat Sampah")
                    syncAfterMutation()
                }
            },
            onRestore = {
                scope.launch {
                    repository.restoreNote(menuNote.id)
                    syncAfterMutation()
                }
            },
            onPurgePermanent = {
                scope.launch {
                    try {
                        if (onPurgeNote != null) {
                            onPurgeNote(menuNote.id)
                        } else {
                            repository.purgeNote(menuNote.id)
                        }
                        onScheduleSync?.invoke()
                    } catch (t: Throwable) {
                        snackbarHostState.showSnackbar(t.message ?: "Gagal menghapus permanen")
                    }
                }
            },
            onShowMessage = { msg ->
                scope.launch { snackbarHostState.showSnackbar(msg) }
            },
        )
    }

    if (showCreateNotebookDialog && onCreateNotebook != null) {
        var newNotebookPath by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateNotebookDialog = false },
            title = { Text("Buat Notebook") },
            text = {
                AlvnoteTextField(
                    value = newNotebookPath,
                    onValueChange = { newNotebookPath = it },
                    label = "Nama notebook (mis. as atau as/sd)",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val clean = normalizeNotebookPath(newNotebookPath)
                    if (clean.isNotEmpty()) {
                        onCreateNotebook(clean)
                    }
                    showCreateNotebookDialog = false
                }) {
                    Text("Buat")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateNotebookDialog = false }) {
                    Text("Batal")
                }
            },
        )
    }
}

@Composable
private fun DrawerNavRow(
    label: String,
    iconRes: Int,
    count: Int?,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = AlvnoteTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AlvnoteSpacing.md, vertical = 2.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(if (selected) colors.primaryLight else colors.bgSidebar)
            .clickable(onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = AlvnoteSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = if (selected) colors.primary else colors.textSecondary,
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(AlvnoteSpacing.md))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) colors.primary else colors.textPrimary,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (count != null) {
            Text(
                text = "$count",
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) colors.primary else colors.textMuted,
            )
        }
    }
}

@Composable
private fun NotebookTreeRow(
    node: NotebookTreeNode,
    isExpanded: Boolean,
    selected: Boolean,
    onToggleExpand: () -> Unit,
    onSelect: () -> Unit,
) {
    val colors = AlvnoteTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AlvnoteSpacing.md, vertical = 2.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(if (selected) colors.primaryLight else colors.bgSidebar)
            .clickable(onClick = onSelect)
            .heightIn(min = 48.dp)
            .padding(end = AlvnoteSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (node.depth > 0) {
            Spacer(modifier = Modifier.width((20 * node.depth).dp))
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(28.dp)
                    .background(colors.border),
            )
            Spacer(modifier = Modifier.width(AlvnoteSpacing.md))
        } else {
            Spacer(modifier = Modifier.width(4.dp))
        }

        if (node.hasChildren) {
            IconButton(
                onClick = onToggleExpand,
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    painter = painterResource(
                        if (isExpanded) R.drawable.ic_chevron_down else R.drawable.ic_chevron_right,
                    ),
                    contentDescription = if (isExpanded) "Tutup sub-notebook" else "Buka sub-notebook",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(16.dp),
                )
            }
        } else {
            Spacer(modifier = Modifier.width(if (node.depth == 0) 32.dp else 4.dp))
        }

        Icon(
            painter = painterResource(R.drawable.ic_notebook),
            contentDescription = null,
            tint = if (selected) colors.primary else colors.textSecondary,
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(AlvnoteSpacing.md))
        Text(
            text = node.name,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) colors.primary else colors.textPrimary,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = "${node.count}",
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) colors.primary else colors.textMuted,
        )
    }
}

private fun normalizeNotebookPath(raw: String): String =
    raw.trim()
        .replace(Regex("\\s*>\\s*"), "/")
        .split('/')
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .joinToString("/")

private fun buildNotebookTree(
    notes: List<DecryptedNote>,
    customNotebooks: List<String>,
): List<NotebookTreeNode> {
    val directCounts = mutableMapOf<String, Int>()
    val allPaths = sortedSetOf<String>()

    notes.forEach { note ->
        val clean = normalizeNotebookPath(note.notebook)
        if (clean.isNotEmpty()) {
            directCounts[clean] = (directCounts[clean] ?: 0) + 1
            addPathWithAncestors(clean, allPaths)
        }
    }
    customNotebooks.forEach { raw ->
        val clean = normalizeNotebookPath(raw)
        if (clean.isNotEmpty()) {
            addPathWithAncestors(clean, allPaths)
        }
    }

    return allPaths.map { path ->
        val segments = path.split('/')
        val depth = segments.size - 1
        val parent = if (depth > 0) segments.dropLast(1).joinToString("/") else null
        val hasChildren = allPaths.any { it.startsWith("$path/") }
        NotebookTreeNode(
            fullPath = path,
            name = segments.last(),
            depth = depth,
            count = directCounts[path] ?: 0,
            hasChildren = hasChildren,
            parentPath = parent,
        )
    }
}

private fun addPathWithAncestors(path: String, target: MutableSet<String>) {
    val segments = path.split('/')
    for (i in 1..segments.size) {
        target.add(segments.subList(0, i).joinToString("/"))
    }
}

private fun isNodeVisible(
    node: NotebookTreeNode,
    expandedState: Map<String, Boolean>,
): Boolean {
    var parent = node.parentPath
    while (parent != null) {
        if (expandedState[parent] == false) return false
        val idx = parent.lastIndexOf('/')
        parent = if (idx > 0) parent.substring(0, idx) else null
    }
    return true
}
