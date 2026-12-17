package com.alvnote.app.ui.editor

import android.content.ContentValues
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.text.HtmlCompat
import com.alvnote.app.R
import com.alvnote.app.ui.components.AlvnoteTextField
import com.alvnote.app.ui.theme.AlvnoteFontFamily
import com.alvnote.app.ui.theme.AlvnoteSpacing
import com.alvnote.app.ui.theme.AlvnoteTheme
import com.alvnote.core.data.repo.AttachmentRef
import com.alvnote.core.data.repo.DecryptedNote
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class EditorSnapshot(
    val title: String,
    val bodyText: String,
    val attachments: List<AttachmentRef>,
    val color: String?,
    val notebook: String,
    val tags: List<String>,
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NoteEditorScreen(
    noteId: String,
    initial: DecryptedNote?,
    onLoadAttachment: (suspend (AttachmentRef) -> ByteArray)?,
    onAddAttachment: (suspend (noteId: String, uri: Uri) -> AttachmentRef)?,
    onPickingMediaChanged: ((Boolean) -> Unit)?,
    onBack: () -> Unit,
    onAutoSave: (suspend (title: String, content: String, attachments: List<AttachmentRef>, color: String?, notebook: String, tags: List<String>) -> Unit)? = null,
    onSave: (title: String, content: String, attachments: List<AttachmentRef>, color: String?, notebook: String, tags: List<String>) -> Unit,
    onToggleArchive: ((Boolean) -> Unit)? = null,
    onDelete: (() -> Unit)?,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = AlvnoteTheme.colors

    val isReadOnly = initial?.isReadOnly == true
    var isEditing by remember(noteId, isReadOnly) { mutableStateOf(!isReadOnly) }
    var title by remember(noteId) { mutableStateOf(initial?.title ?: "") }
    val initialEditable = remember(noteId) {
        if (initial == null) "" else htmlToCleanEditableText(initial.content)
    }
    var bodyField by remember(noteId) {
        mutableStateOf(TextFieldValue(text = initialEditable, selection = TextRange(initialEditable.length)))
    }
    val undoStack = remember(noteId) { mutableStateListOf<TextFieldValue>() }
    val redoStack = remember(noteId) { mutableStateListOf<TextFieldValue>() }

    var attachments by remember(noteId) { mutableStateOf(initial?.attachments.orEmpty()) }
    var selectedColor by remember(noteId) { mutableStateOf(initial?.color) }
    var notebook by remember(noteId) { mutableStateOf(initial?.notebook ?: "") }
    var tags by remember(noteId) { mutableStateOf(initial?.tags.orEmpty()) }

    var savedSnapshot by remember(noteId) {
        mutableStateOf(
            EditorSnapshot(
                title = initial?.title ?: "",
                bodyText = initialEditable,
                attachments = initial?.attachments.orEmpty(),
                color = initial?.color,
                notebook = initial?.notebook ?: "",
                tags = initial?.tags.orEmpty(),
            ),
        )
    }
    var isAutoSaving by remember(noteId) { mutableStateOf(false) }

    var showMoreMenu by remember { mutableStateOf(false) }
    var showInsertBlockSheet by remember { mutableStateOf(false) }
    var previewAttachment by remember { mutableStateOf<AttachmentRef?>(null) }
    var downloadStatus by remember { mutableStateOf<String?>(null) }
    var showColorSheet by remember { mutableStateOf(false) }
    var showNotebookDialog by remember { mutableStateOf(false) }
    var showTagDialog by remember { mutableStateOf(false) }
    var isUploadingImage by remember { mutableStateOf(false) }
    var uploadError by remember { mutableStateOf<String?>(null) }
    var zoomScale by remember { mutableStateOf(1f) }

    fun downloadAttachment(ref: AttachmentRef) {
        val loader = onLoadAttachment ?: return
        scope.launch {
            uploadError = null
            downloadStatus = null
            try {
                val bytes = loader(ref)
                val savedName = withContext(Dispatchers.IO) {
                    saveAttachmentToDownloads(context, ref, bytes)
                }
                downloadStatus = "Tersimpan di Downloads: $savedName"
            } catch (t: Throwable) {
                uploadError = t.message ?: "Gagal mengunduh lampiran"
            }
        }
    }

    val currentSnapshot = remember(title, bodyField.text, attachments, selectedColor, notebook, tags) {
        EditorSnapshot(
            title = title,
            bodyText = bodyField.text,
            attachments = attachments,
            color = selectedColor,
            notebook = notebook.trim(),
            tags = tags,
        )
    }
    val hasContent = currentSnapshot.title.isNotBlank() ||
        currentSnapshot.bodyText.isNotBlank() ||
        currentSnapshot.attachments.isNotEmpty()
    val hasUnsavedChanges = currentSnapshot != savedSnapshot && (initial != null || hasContent)

    val formattedDate = remember(initial?.updatedAt) {
        val ts = initial?.updatedAt?.takeIf { it > 0L } ?: System.currentTimeMillis()
        SimpleDateFormat("d MMM yyyy", Locale("id", "ID")).format(Date(ts))
    }

    fun updateBodyWithHistory(next: TextFieldValue) {
        if (next.text != bodyField.text) {
            undoStack.add(bodyField)
            if (undoStack.size > 50) undoStack.removeAt(0)
            redoStack.clear()
        }
        bodyField = next
    }

    fun applyWrap(prefix: String, suffix: String, placeholder: String) {
        val text = bodyField.text
        val start = bodyField.selection.min.coerceIn(0, text.length)
        val end = bodyField.selection.max.coerceIn(start, text.length)
        val selected = text.substring(start, end)
        val inner = selected.ifEmpty { placeholder }
        val updated = text.substring(0, start) + prefix + inner + suffix + text.substring(end)
        val cursorStart = start + prefix.length
        val cursorEnd = cursorStart + inner.length
        updateBodyWithHistory(TextFieldValue(updated, TextRange(cursorStart, cursorEnd)))
    }

    fun applyLinePrefix(prefix: String) {
        val text = bodyField.text
        val cursor = bodyField.selection.start.coerceIn(0, text.length)
        val lineStart = text.lastIndexOf('\n', (cursor - 1).coerceAtLeast(0)).let {
            if (cursor == 0 || it < 0) 0 else it + 1
        }
        val updated = text.substring(0, lineStart) + prefix + text.substring(lineStart)
        val newCursor = cursor + prefix.length
        updateBodyWithHistory(TextFieldValue(updated, TextRange(newCursor)))
    }

    fun buildFinalContent(bodyText: String, currentAttachments: List<AttachmentRef>): String {
        val needsHtml = currentAttachments.isNotEmpty() ||
            initial?.content?.contains("<") == true ||
            hasRichMarkdown(bodyText)
        return if (needsHtml) {
            mergeEditedTextWithAttachments(bodyText, currentAttachments)
        } else {
            bodyText
        }
    }

    fun saveNow() {
        val finalContent = buildFinalContent(currentSnapshot.bodyText, currentSnapshot.attachments)
        savedSnapshot = currentSnapshot
        onSave(
            currentSnapshot.title,
            finalContent,
            currentSnapshot.attachments,
            currentSnapshot.color,
            currentSnapshot.notebook,
            currentSnapshot.tags,
        )
    }

    fun handleBack() {
        if (hasUnsavedChanges && !isUploadingImage) {
            saveNow()
        } else {
            onBack()
        }
    }

    BackHandler(onBack = ::handleBack)

    LaunchedEffect(noteId, currentSnapshot) {
        if (onAutoSave == null) return@LaunchedEffect
        if (currentSnapshot == savedSnapshot) return@LaunchedEffect
        if (initial == null && !hasContent) return@LaunchedEffect
        delay(1000L)
        isAutoSaving = true
        try {
            val finalContent = buildFinalContent(currentSnapshot.bodyText, currentSnapshot.attachments)
            onAutoSave(
                currentSnapshot.title,
                finalContent,
                currentSnapshot.attachments,
                currentSnapshot.color,
                currentSnapshot.notebook,
                currentSnapshot.tags,
            )
            savedSnapshot = currentSnapshot
        } finally {
            isAutoSaving = false
        }
    }

    fun handlePickedUri(uri: Uri?) {
        onPickingMediaChanged?.invoke(false)
        if (uri == null || onAddAttachment == null) return
        scope.launch {
            isUploadingImage = true
            uploadError = null
            try {
                val savedRef = onAddAttachment(noteId, uri)
                attachments = attachments + savedRef
                isEditing = true
            } catch (t: Throwable) {
                uploadError = t.message ?: "Gagal menyimpan lampiran"
            } finally {
                isUploadingImage = false
            }
        }
    }

    val pickImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
        onResult = ::handlePickedUri,
    )

    val pickAttachmentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
        onResult = ::handlePickedUri,
    )

    Scaffold(
        containerColor = colors.bgApp,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.bgApp)
                    .statusBarsPadding()
                    .padding(horizontal = AlvnoteSpacing.xs, vertical = AlvnoteSpacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = ::handleBack) {
                    Icon(
                        painter = painterResource(R.drawable.ic_back),
                        contentDescription = "Kembali",
                        tint = colors.textPrimary,
                    )
                }
                if (isEditing) {
                    IconButton(
                        enabled = undoStack.isNotEmpty(),
                        onClick = {
                            if (undoStack.isNotEmpty()) {
                                val prev = undoStack.removeAt(undoStack.lastIndex)
                                redoStack.add(bodyField)
                                bodyField = prev
                            }
                        },
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_undo),
                            contentDescription = "Undo",
                            tint = if (undoStack.isNotEmpty()) colors.textPrimary else colors.textMuted,
                        )
                    }
                    IconButton(
                        enabled = redoStack.isNotEmpty(),
                        onClick = {
                            if (redoStack.isNotEmpty()) {
                                val next = redoStack.removeAt(redoStack.lastIndex)
                                undoStack.add(bodyField)
                                bodyField = next
                            }
                        },
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_redo),
                            contentDescription = "Redo",
                            tint = if (redoStack.isNotEmpty()) colors.textPrimary else colors.textMuted,
                        )
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = when {
                        isAutoSaving -> "Menyimpan..."
                        hasUnsavedChanges -> "Belum disimpan"
                        else -> "Tersimpan"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted,
                )
                IconButton(
                    enabled = !isUploadingImage,
                    onClick = { saveNow() },
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_check),
                        contentDescription = "Simpan",
                        tint = colors.primary,
                    )
                }
                Box {
                    IconButton(onClick = { showMoreMenu = true }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_more_vert),
                            contentDescription = "Menu",
                            tint = colors.textPrimary,
                        )
                    }
                    DropdownMenu(
                        expanded = showMoreMenu,
                        onDismissRequest = { showMoreMenu = false },
                    ) {
                        if (initial != null && !isReadOnly) {
                            DropdownMenuItem(
                                text = { Text(if (isEditing) "Mode Baca (Pratinjau)" else "Edit Catatan") },
                                onClick = {
                                    showMoreMenu = false
                                    isEditing = !isEditing
                                },
                            )
                        }
                        if (initial != null && onToggleArchive != null) {
                            DropdownMenuItem(
                                text = { Text(if (initial.isArchived) "Keluarkan dari Arsip" else "Arsipkan Catatan") },
                                onClick = {
                                    showMoreMenu = false
                                    onToggleArchive(!initial.isArchived)
                                },
                            )
                        }
                        if (onDelete != null) {
                            DropdownMenuItem(
                                text = { Text("Hapus Catatan", color = colors.danger) },
                                onClick = {
                                    showMoreMenu = false
                                    onDelete()
                                },
                            )
                        }
                    }
                }
            }
        },
        bottomBar = {
            if (isEditing) {
                Surface(
                    color = colors.bgSidebar,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier
                        .navigationBarsPadding()
                        .imePadding(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = AlvnoteSpacing.sm, vertical = AlvnoteSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        IconButton(
                            onClick = { showInsertBlockSheet = true },
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(colors.primaryLight),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_plus),
                                contentDescription = "Sisipkan blok",
                                tint = colors.primary,
                                modifier = Modifier.size(18.dp),
                            )
                        }

                        VerticalDivider(
                            modifier = Modifier
                                .height(20.dp)
                                .padding(horizontal = 4.dp),
                            color = colors.border,
                        )

                        ToolbarTextButton("B", FontWeight.Bold) {
                            applyWrap("**", "**", "teks tebal")
                        }
                        ToolbarTextButton("I", FontWeight.Medium, fontStyle = FontStyle.Italic) {
                            applyWrap("*", "*", "teks miring")
                        }
                        ToolbarTextButton("U", FontWeight.Medium, decoration = TextDecoration.Underline) {
                            applyWrap("<u>", "</u>", "garis bawah")
                        }
                        ToolbarTextButton("S", FontWeight.Medium, decoration = TextDecoration.LineThrough) {
                            applyWrap("~~", "~~", "coret")
                        }

                        VerticalDivider(
                            modifier = Modifier
                                .height(20.dp)
                                .padding(horizontal = 4.dp),
                            color = colors.border,
                        )

                        ToolbarTextButton("H", FontWeight.Bold) { applyLinePrefix("## ") }
                        ToolbarIconButton(R.drawable.ic_list_bullet, "Daftar") { applyLinePrefix("- ") }
                        ToolbarIconButton(R.drawable.ic_checklist, "Checklist") { applyLinePrefix("☐ ") }
                        ToolbarIconButton(R.drawable.ic_quote, "Kutipan") { applyLinePrefix("> ") }
                        ToolbarIconButton(R.drawable.ic_code, "Kode") { applyWrap("`", "`", "kode") }

                        VerticalDivider(
                            modifier = Modifier
                                .height(20.dp)
                                .padding(horizontal = 4.dp),
                            color = colors.border,
                        )

                        if (onAddAttachment != null) {
                            IconButton(
                                enabled = !isUploadingImage,
                                onClick = {
                                    onPickingMediaChanged?.invoke(true)
                                    pickImageLauncher.launch("image/*")
                                },
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(MaterialTheme.shapes.small)
                                    .background(colors.primaryLight),
                            ) {
                                if (isUploadingImage) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_image),
                                        contentDescription = "Tambah Gambar",
                                        tint = colors.primary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .pointerInput(isEditing) {
                    if (isEditing) {
                        detectTransformGestures { _, _, zoom, _ ->
                            if (zoom != 1f) {
                                zoomScale = (zoomScale * zoom).coerceIn(0.8f, 2.2f)
                            }
                        }
                    }
                },
        ) {
            // Judul besar & tebal tanpa bingkai
            Column(
                modifier = Modifier.padding(horizontal = AlvnoteSpacing.lg),
            ) {
                BasicTextField(
                    value = title,
                    onValueChange = { title = it },
                    enabled = isEditing,
                    textStyle = TextStyle(
                        fontFamily = AlvnoteFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = (26 * zoomScale).sp,
                        lineHeight = (32 * zoomScale).sp,
                        color = colors.textPrimary,
                    ),
                    cursorBrush = SolidColor(colors.primary),
                    decorationBox = { inner ->
                        Box(modifier = Modifier.fillMaxWidth()) {
                            if (title.isEmpty()) {
                                Text(
                                    text = "Judul",
                                    fontFamily = AlvnoteFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = (26 * zoomScale).sp,
                                    color = colors.textMuted,
                                )
                            }
                            inner()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(modifier = Modifier.height(AlvnoteSpacing.sm))

                // Baris metadata chip horizontal tanpa scrollbar kasar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AlvnoteSpacing.sm),
                ) {
                    Text(
                        text = formattedDate,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textMuted,
                    )

                    MetadataChip(
                        label = notebook.ifBlank { "Notebook" },
                        iconRes = R.drawable.ic_notebook,
                        isActive = notebook.isNotBlank(),
                        onClick = { showNotebookDialog = true },
                    )

                    val parsedColor = parseHexColor(selectedColor)
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = colors.bgSurface,
                        border = BorderStroke(1.dp, if (parsedColor != null) colors.primary else colors.border),
                        modifier = Modifier.clickable { showColorSheet = true },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(parsedColor ?: Color.Transparent)
                                    .border(1.dp, parsedColor ?: colors.textSecondary, CircleShape),
                            )
                            Text(
                                text = "Warna",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textPrimary,
                            )
                        }
                    }

                    MetadataChip(
                        label = "+ Tag",
                        iconRes = null,
                        isActive = false,
                        onClick = { showTagDialog = true },
                    )

                    tags.forEach { tag ->
                        MetadataChip(
                            label = "#$tag",
                            iconRes = null,
                            isActive = true,
                            onClick = { showTagDialog = true },
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(AlvnoteSpacing.md))
            HorizontalDivider(color = colors.border)

            if (!isEditing && initial != null) {
                NoteHtmlWebView(
                    htmlContent = initial.content,
                    attachments = attachments,
                    onLoadAttachment = onLoadAttachment,
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (!isReadOnly) Modifier.clickable { isEditing = true } else Modifier),
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(AlvnoteSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(AlvnoteSpacing.md),
                ) {
                    if (uploadError != null) {
                        Text(
                            text = uploadError!!,
                            color = colors.danger,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    if (downloadStatus != null) {
                        Text(
                            text = downloadStatus!!,
                            color = colors.primary,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }

                    val markdownTransformation = remember(colors.textMuted, colors.primary, colors.bgSurface) {
                        MarkdownVisualTransformation(
                            markerColor = colors.textMuted.copy(alpha = 0.55f),
                            accentColor = colors.primary,
                            codeBackground = colors.bgSurface,
                        )
                    }
                    BasicTextField(
                        value = bodyField,
                        onValueChange = { updateBodyWithHistory(it) },
                        visualTransformation = markdownTransformation,
                        textStyle = TextStyle(
                            fontFamily = AlvnoteFontFamily,
                            fontSize = (16 * zoomScale).sp,
                            lineHeight = (24 * zoomScale).sp,
                            color = colors.textPrimary,
                        ),
                        cursorBrush = SolidColor(colors.primary),
                        decorationBox = { inner ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 240.dp),
                            ) {
                                if (bodyField.text.isEmpty()) {
                                    Text(
                                        text = "Mulai menulis…",
                                        fontFamily = AlvnoteFontFamily,
                                        fontSize = (16 * zoomScale).sp,
                                        color = colors.textMuted,
                                    )
                                }
                                inner()
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )

                    val imageAttachments = remember(attachments) {
                        attachments.filter { it.kind == "image" || it.mime.startsWith("image/") }
                    }
                    val fileAttachments = remember(attachments) {
                        attachments.filterNot { it.kind == "image" || it.mime.startsWith("image/") }
                    }
                    if (imageAttachments.isNotEmpty() && onLoadAttachment != null) {
                        HorizontalDivider(color = colors.border)
                        imageAttachments.forEach { ref ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = colors.bgSurface,
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { previewAttachment = ref },
                            ) {
                                Box(modifier = Modifier.fillMaxWidth()) {
                                    AttachmentImagePreview(
                                        ref = ref,
                                        onLoadAttachment = onLoadAttachment,
                                        maxHeightDp = 240,
                                    )
                                    Row(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(AlvnoteSpacing.sm),
                                        horizontalArrangement = Arrangement.spacedBy(AlvnoteSpacing.xs),
                                    ) {
                                        IconButton(
                                            onClick = { previewAttachment = ref },
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(Color.Black.copy(alpha = 0.58f)),
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_eye),
                                                contentDescription = "Preview attachment",
                                                tint = Color.White,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                        IconButton(
                                            onClick = { downloadAttachment(ref) },
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(Color.Black.copy(alpha = 0.58f)),
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_download),
                                                contentDescription = "Download attachment",
                                                tint = Color.White,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                        IconButton(
                                            onClick = { attachments = attachments.filterNot { it.id == ref.id } },
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(Color.Black.copy(alpha = 0.58f)),
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_trash),
                                                contentDescription = "Hapus gambar",
                                                tint = Color.White,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (fileAttachments.isNotEmpty()) {
                        HorizontalDivider(color = colors.border)
                        fileAttachments.forEach { ref ->
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = colors.bgSurface,
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = AlvnoteSpacing.md, vertical = AlvnoteSpacing.sm),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = ref.name.ifBlank { "Lampiran" },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = colors.textPrimary,
                                        )
                                        Text(
                                            text = "${(ref.size / 1024L).coerceAtLeast(1L)} KB",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.textMuted,
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(onClick = { previewAttachment = ref }) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_eye),
                                                contentDescription = "Preview attachment",
                                                tint = colors.textSecondary,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                        if (onLoadAttachment != null) {
                                            IconButton(onClick = { downloadAttachment(ref) }) {
                                                Icon(
                                                    painter = painterResource(R.drawable.ic_download),
                                                    contentDescription = "Download attachment",
                                                    tint = colors.primary,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            }
                                        }
                                        IconButton(onClick = { attachments = attachments.filterNot { it.id == ref.id } }) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_trash),
                                                contentDescription = "Hapus lampiran",
                                                tint = colors.danger,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (previewAttachment != null) {
        val activeRef = previewAttachment!!
        val isImg = activeRef.kind == "image" || activeRef.mime.startsWith("image/")
        Dialog(
            onDismissRequest = { previewAttachment = null },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(AlvnoteSpacing.lg),
                shape = RoundedCornerShape(16.dp),
                color = colors.bgApp,
                border = BorderStroke(1.dp, colors.border),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AlvnoteSpacing.lg, vertical = AlvnoteSpacing.md),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = activeRef.name.ifBlank { "Lampiran" },
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.textPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        if (onLoadAttachment != null) {
                            IconButton(onClick = { downloadAttachment(activeRef) }) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_download),
                                    contentDescription = "Download attachment",
                                    tint = colors.primary,
                                )
                            }
                        }
                        TextButton(onClick = { previewAttachment = null }) {
                            Text("Tutup")
                        }
                    }
                    HorizontalDivider(color = colors.border)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(AlvnoteSpacing.lg),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isImg && onLoadAttachment != null) {
                            AttachmentImagePreview(
                                ref = activeRef,
                                onLoadAttachment = onLoadAttachment,
                                maxHeightDp = 480,
                            )
                        } else {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(AlvnoteSpacing.sm),
                            ) {
                                Text(
                                    text = "${activeRef.mime} • ${(activeRef.size / 1024L).coerceAtLeast(1L)} KB",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textSecondary,
                                )
                                if (onLoadAttachment != null) {
                                    TextButton(onClick = { downloadAttachment(activeRef) }) {
                                        Text("Download Lampiran")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showInsertBlockSheet) {
        ModalBottomSheet(
            onDismissRequest = { showInsertBlockSheet = false },
            containerColor = colors.bgApp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = AlvnoteSpacing.lg),
            ) {
                Text(
                    text = "Choose to Insert",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.primary,
                    modifier = Modifier.padding(horizontal = AlvnoteSpacing.xl, vertical = AlvnoteSpacing.sm),
                )
                InsertBlockRow(R.drawable.ic_checklist, "Task list") {
                    showInsertBlockSheet = false
                    applyLinePrefix("- [ ] ")
                }
                InsertBlockRow(R.drawable.ic_list_bullet, "Outline list") {
                    showInsertBlockSheet = false
                    applyLinePrefix("- ")
                }
                InsertBlockRow(R.drawable.ic_code, "Horizontal rule") {
                    showInsertBlockSheet = false
                    applyWrap("\n---\n", "", "")
                }
                InsertBlockRow(R.drawable.ic_code, "Code block") {
                    showInsertBlockSheet = false
                    applyWrap("\n```\n", "\n```\n", "kode")
                }
                InsertBlockRow(R.drawable.ic_note, "Math & formulas") {
                    showInsertBlockSheet = false
                    applyWrap("$$", "$$", "E = mc^2")
                }
                InsertBlockRow(R.drawable.ic_quote, "Callout") {
                    showInsertBlockSheet = false
                    applyLinePrefix("> 💡 ")
                }
                InsertBlockRow(R.drawable.ic_quote, "Quote") {
                    showInsertBlockSheet = false
                    applyLinePrefix("> ")
                }
                if (onAddAttachment != null) {
                    InsertBlockRow(R.drawable.ic_image, "Image") {
                        showInsertBlockSheet = false
                        onPickingMediaChanged?.invoke(true)
                        pickImageLauncher.launch("image/*")
                    }
                    InsertBlockRow(R.drawable.ic_note, "Attachment") {
                        showInsertBlockSheet = false
                        onPickingMediaChanged?.invoke(true)
                        pickAttachmentLauncher.launch("*/*")
                    }
                }
                InsertBlockRow(R.drawable.ic_list_bullet, "Table") {
                    showInsertBlockSheet = false
                    applyWrap("\n| Kolom 1 | Kolom 2 |\n| --- | --- |\n| Data 1 | Data 2 |\n", "", "")
                }
            }
        }
    }

    if (showColorSheet) {
        ModalBottomSheet(
            onDismissRequest = { showColorSheet = false },
            containerColor = colors.bgApp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AlvnoteSpacing.xl, vertical = AlvnoteSpacing.md),
                verticalArrangement = Arrangement.spacedBy(AlvnoteSpacing.md),
            ) {
                Text(
                    text = "Pilih Warna Catatan",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(AlvnoteSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(AlvnoteSpacing.md),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(colors.bgSurface)
                            .border(
                                BorderStroke(
                                    width = if (selectedColor == null) 2.dp else 1.dp,
                                    color = if (selectedColor == null) colors.primary else colors.border,
                                ),
                                shape = CircleShape,
                            )
                            .clickable {
                                selectedColor = null
                                showColorSheet = false
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("×", style = MaterialTheme.typography.titleMedium, color = colors.textMuted)
                    }
                    colors.noteColors.forEach { option ->
                        val isSelected = selectedColor.equals(option.hex, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(option.color)
                                .border(
                                    BorderStroke(
                                        width = if (isSelected) 3.dp else 1.dp,
                                        color = if (isSelected) colors.textPrimary else colors.border,
                                    ),
                                    shape = CircleShape,
                                )
                                .clickable {
                                    selectedColor = option.hex
                                    showColorSheet = false
                                },
                        )
                    }
                }
                Spacer(modifier = Modifier.height(AlvnoteSpacing.lg))
            }
        }
    }

    if (showNotebookDialog) {
        var tempNb by remember(notebook) { mutableStateOf(notebook) }
        AlertDialog(
            onDismissRequest = { showNotebookDialog = false },
            title = { Text("Notebook") },
            text = {
                AlvnoteTextField(
                    value = tempNb,
                    onValueChange = { tempNb = it },
                    label = "Nama Notebook",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    notebook = tempNb.trim()
                    showNotebookDialog = false
                }) {
                    Text("Simpan")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNotebookDialog = false }) {
                    Text("Batal")
                }
            },
        )
    }

    if (showTagDialog) {
        var newTag by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showTagDialog = false },
            title = { Text("Tag Catatan") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(AlvnoteSpacing.sm)) {
                    AlvnoteTextField(
                        value = newTag,
                        onValueChange = { newTag = it },
                        label = "Tambah tag baru",
                    )
                    if (tags.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(AlvnoteSpacing.xs)) {
                            tags.forEach { tag ->
                                MetadataChip(
                                    label = "#$tag ×",
                                    iconRes = null,
                                    isActive = true,
                                    onClick = { tags = tags.filterNot { it == tag } },
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val clean = newTag.trim().removePrefix("#")
                    if (clean.isNotEmpty() && clean !in tags) {
                        tags = tags + clean
                    }
                    showTagDialog = false
                }) {
                    Text("Tambah")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTagDialog = false }) {
                    Text("Tutup")
                }
            },
        )
    }
}

@Composable
private fun MetadataChip(
    label: String,
    iconRes: Int?,
    isActive: Boolean,
    onClick: () -> Unit,
) {
    val colors = AlvnoteTheme.colors
    Surface(
        shape = RoundedCornerShape(50),
        color = if (isActive) colors.primaryLight else colors.bgSurface,
        border = BorderStroke(1.dp, if (isActive) colors.primary else colors.border),
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (iconRes != null) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = if (isActive) colors.primary else colors.textSecondary,
                    modifier = Modifier.size(14.dp),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (isActive) colors.primary else colors.textPrimary,
            )
        }
    }
}

@Composable
private fun ToolbarTextButton(
    text: String,
    weight: FontWeight,
    fontStyle: FontStyle = FontStyle.Normal,
    decoration: TextDecoration? = null,
    onClick: () -> Unit,
) {
    val colors = AlvnoteTheme.colors
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = 16.sp,
            fontWeight = weight,
            fontStyle = fontStyle,
            textDecoration = decoration,
            color = colors.textPrimary,
        )
    }
}

@Composable
private fun ToolbarIconButton(
    iconRes: Int,
    contentDescription: String,
    onClick: () -> Unit,
) {
    val colors = AlvnoteTheme.colors
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(36.dp),
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            tint = colors.textPrimary,
            modifier = Modifier.size(19.dp),
        )
    }
}

@Composable
private fun InsertBlockRow(
    iconRes: Int,
    label: String,
    onClick: () -> Unit,
) {
    val colors = AlvnoteTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = AlvnoteSpacing.xl, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AlvnoteSpacing.md),
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = colors.textPrimary,
        )
    }
}

@Composable
private fun AttachmentImagePreview(
    ref: AttachmentRef,
    onLoadAttachment: suspend (AttachmentRef) -> ByteArray,
    maxHeightDp: Int,
) {
    var bitmap by remember(ref.id, ref.blobId) { mutableStateOf<ImageBitmap?>(null) }
    var errorText by remember(ref.id, ref.blobId) { mutableStateOf<String?>(null) }

    LaunchedEffect(ref.id, ref.blobId) {
        errorText = null
        try {
            val bytes = onLoadAttachment(ref)
            val decoded = withContext(Dispatchers.Default) {
                decodeSampledBitmap(bytes)
            }
            if (decoded != null) {
                bitmap = decoded
            } else {
                errorText = "Format gambar tidak didukung (${ref.name.ifBlank { ref.mime }})"
            }
        } catch (t: Throwable) {
            errorText = t.message ?: "Gagal memuat gambar"
        }
    }

    when {
        bitmap != null -> {
            Image(
                bitmap = bitmap!!,
                contentDescription = ref.name.ifBlank { "Gambar lampiran" },
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxHeightDp.dp)
                    .clip(RoundedCornerShape(10.dp)),
            )
        }
        errorText != null -> {
            Text(
                text = errorText!!,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        else -> {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                Text(
                    text = "Memuat gambar ${ref.name}...",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun parseHexColor(raw: String?): Color? {
    if (raw.isNullOrBlank()) return null
    val clean = raw.trim().removePrefix("#")
    if (clean.length != 6 && clean.length != 8) return null
    val parsed = clean.toLongOrNull(16) ?: return null
    val argb = if (clean.length == 6) (0xFF000000L or parsed) else parsed
    return Color(argb.toInt())
}

private fun hasRichMarkdown(text: String): Boolean =
    text.contains("**") ||
        text.contains("~~") ||
        text.contains("`") ||
        text.contains("<u>") ||
        Regex("(?<!\\*)\\*(?!\\*)(.+?)(?<!\\*)\\*(?!\\*)").containsMatchIn(text) ||
        text.lines().any {
            it.startsWith("## ") || it.startsWith("- ") || it.startsWith("☐ ") || it.startsWith("☑ ") || it.startsWith("> ") || it.trim() == "---"
        }

private fun htmlToCleanEditableText(html: String): String {
    if (html.isBlank()) return ""
    var prepared = html
        .replace(Regex("<img\\b[^>]*>", RegexOption.IGNORE_CASE), "")
        .replace(Regex("<a\\b[^>]*data-att=[^>]*>.*?</a>", RegexOption.IGNORE_CASE), "")
        .replace(Regex("<h2\\b[^>]*>(.*?)</h2>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "<p>## $1</p>")
        .replace(Regex("<blockquote\\b[^>]*>(.*?)</blockquote>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "<p>> $1</p>")
        .replace(Regex("<li\\b[^>]*(?:data-checked\\s*=\\s*[\"']true[\"']|class\\s*=\\s*[\"'][^\"']*todo-checked[^\"']*[\"'])[^>]*>(.*?)</li>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "<p>☑ $1</p>")
        .replace(Regex("<li\\b[^>]*>\\s*(?:<label[^>]*>)?\\s*<input\\b[^>]*\\bchecked\\b[^>]*>(.*?)</(?:label|li)>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "<p>☑ $1</p>")
        .replace(Regex("<li\\b[^>]*>\\s*<input\\b[^>]*\\bchecked\\b[^>]*>\\s*(.*?)</li>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "<p>☑ $1</p>")
        .replace(Regex("<li\\b[^>]*(?:data-checked\\s*=\\s*[\"']false[\"']|class\\s*=\\s*[\"'][^\"']*todo-item[^\"']*[\"']|data-type\\s*=\\s*[\"'](?:todo-item|taskItem)[\"'])[^>]*>(.*?)</li>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "<p>☐ $1</p>")
        .replace(Regex("<li\\b[^>]*>\\s*<input\\b[^>]*type\\s*=\\s*[\"']checkbox[\"'][^>]*>\\s*(.*?)</li>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "<p>☐ $1</p>")
        .replace(Regex("<li\\b[^>]*>\\s*☑\\s*(.*?)</li>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "<p>☑ $1</p>")
        .replace(Regex("<li\\b[^>]*>\\s*☐\\s*(.*?)</li>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "<p>☐ $1</p>")
        .replace(Regex("<li\\b[^>]*>\\s*\\[x\\]\\s*(.*?)</li>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "<p>☑ $1</p>")
        .replace(Regex("<li\\b[^>]*>\\s*\\[\\s*\\]\\s*(.*?)</li>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "<p>☐ $1</p>")
        .replace(Regex("<li\\b[^>]*>(.*?)</li>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "<p>- $1</p>")
        .replace(Regex("<input\\b[^>]*>", RegexOption.IGNORE_CASE), "")
        .replace(Regex("<(strong|b)\\b[^>]*>(.*?)</\\1>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "**$2**")
        .replace(Regex("<(em|i)\\b[^>]*>(.*?)</\\1>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "*$2*")
        .replace(Regex("<(s|del)\\b[^>]*>(.*?)</\\1>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "~~$2~~")
        .replace(Regex("<code\\b[^>]*>(.*?)</code>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "`$1`")
        .replace(Regex("<u\\b[^>]*>(.*?)</u>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "__UNDERLINE_OPEN__$1__UNDERLINE_CLOSE__")
    val plain = HtmlCompat.fromHtml(prepared, HtmlCompat.FROM_HTML_MODE_COMPACT)
        .toString()
        .replace("__UNDERLINE_OPEN__", "<u>")
        .replace("__UNDERLINE_CLOSE__", "</u>")
        .replace('\u00A0', ' ')
        .replace('\uFFFC', ' ')
        .replace("\u200B", "")
        .replace(Regex("\n{3,}"), "\n\n")
        .trim()
    return plain
}

private class MarkdownVisualTransformation(
    private val markerColor: Color,
    private val accentColor: Color,
    private val codeBackground: Color,
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val styled = buildAnnotatedString {
            append(raw)
            // Heading: ## ...
            Regex("^## .+$", RegexOption.MULTILINE).findAll(raw).forEach { m ->
                addStyle(SpanStyle(color = markerColor), m.range.first, m.range.first + 3)
                addStyle(SpanStyle(fontWeight = FontWeight.Bold, fontSize = 20.sp), m.range.first + 3, m.range.last + 1)
            }
            // Task list: ☑ / - [x] (tercentang -> teks dicoret & redup)
            Regex("^(?:☑|- \\[[xX]\\]) (.+)$", RegexOption.MULTILINE).findAll(raw).forEach { m ->
                val textRange = m.groups[1]?.range ?: return@forEach
                addStyle(SpanStyle(color = accentColor, fontWeight = FontWeight.Bold), m.range.first, textRange.first)
                addStyle(
                    SpanStyle(color = markerColor, textDecoration = TextDecoration.LineThrough),
                    textRange.first,
                    textRange.last + 1,
                )
            }
            // Task list: ☐ / - [ ] (belum dicentang)
            Regex("^(?:☐|- \\[ \\]) ", RegexOption.MULTILINE).findAll(raw).forEach { m ->
                addStyle(SpanStyle(color = accentColor, fontWeight = FontWeight.Bold), m.range.first, m.range.last + 1)
            }
            // Quote: > ...
            Regex("^> .+$", RegexOption.MULTILINE).findAll(raw).forEach { m ->
                addStyle(SpanStyle(color = accentColor, fontWeight = FontWeight.Bold), m.range.first, m.range.first + 2)
                addStyle(SpanStyle(fontStyle = FontStyle.Italic), m.range.first + 2, m.range.last + 1)
            }
            // Bold: **text**
            Regex("\\*\\*(.+?)\\*\\*").findAll(raw).forEach { m ->
                addStyle(SpanStyle(color = markerColor), m.range.first, m.range.first + 2)
                addStyle(SpanStyle(fontWeight = FontWeight.Bold), m.range.first + 2, m.range.last - 1)
                addStyle(SpanStyle(color = markerColor), m.range.last - 1, m.range.last + 1)
            }
            // Italic: *text* (not **)
            Regex("(?<!\\*)\\*(?!\\*)(.+?)(?<!\\*)\\*(?!\\*)").findAll(raw).forEach { m ->
                addStyle(SpanStyle(color = markerColor), m.range.first, m.range.first + 1)
                addStyle(SpanStyle(fontStyle = FontStyle.Italic), m.range.first + 1, m.range.last)
                addStyle(SpanStyle(color = markerColor), m.range.last, m.range.last + 1)
            }
            // Underline: <u>text</u>
            Regex("<u>(.+?)</u>").findAll(raw).forEach { m ->
                addStyle(SpanStyle(color = markerColor), m.range.first, m.range.first + 3)
                addStyle(SpanStyle(textDecoration = TextDecoration.Underline), m.range.first + 3, m.range.last - 3)
                addStyle(SpanStyle(color = markerColor), m.range.last - 3, m.range.last + 1)
            }
            // Strikethrough: ~~text~~
            Regex("~~(.+?)~~").findAll(raw).forEach { m ->
                addStyle(SpanStyle(color = markerColor), m.range.first, m.range.first + 2)
                addStyle(SpanStyle(textDecoration = TextDecoration.LineThrough), m.range.first + 2, m.range.last - 1)
                addStyle(SpanStyle(color = markerColor), m.range.last - 1, m.range.last + 1)
            }
            // Inline code: `text`
            Regex("`(.+?)`").findAll(raw).forEach { m ->
                addStyle(SpanStyle(color = markerColor), m.range.first, m.range.first + 1)
                addStyle(
                    SpanStyle(fontFamily = FontFamily.Monospace, background = codeBackground),
                    m.range.first + 1,
                    m.range.last,
                )
                addStyle(SpanStyle(color = markerColor), m.range.last, m.range.last + 1)
            }
        }
        return TransformedText(styled, OffsetMapping.Identity)
    }
}

private fun mergeEditedTextWithAttachments(
    plainText: String,
    attachments: List<AttachmentRef>,
): String {
    val htmlBody = plainText
        .split('\n')
        .joinToString("") { line ->
            when {
                line.trim() == "---" -> "<hr>"
                line.startsWith("## ") -> "<h2>${formatInline(line.removePrefix("## "))}</h2>"
                line.startsWith("☑ ") ->
                    "<ul class=\"todo-list\" data-type=\"todo-list\"><li class=\"todo-item todo-checked\" data-type=\"todo-item\"><input type=\"checkbox\" checked=\"\"><span>${formatInline(line.removePrefix("☑ "))}</span></li></ul>"
                line.startsWith("☐ ") ->
                    "<ul class=\"todo-list\" data-type=\"todo-list\"><li class=\"todo-item\" data-type=\"todo-item\"><input type=\"checkbox\"><span>${formatInline(line.removePrefix("☐ "))}</span></li></ul>"
                line.startsWith("- [x] ") || line.startsWith("- [X] ") ->
                    "<ul class=\"todo-list\" data-type=\"todo-list\"><li class=\"todo-item todo-checked\" data-type=\"todo-item\"><input type=\"checkbox\" checked=\"\"><span>${formatInline(line.substring(6))}</span></li></ul>"
                line.startsWith("- [ ] ") ->
                    "<ul class=\"todo-list\" data-type=\"todo-list\"><li class=\"todo-item\" data-type=\"todo-item\"><input type=\"checkbox\"><span>${formatInline(line.removePrefix("- [ ] "))}</span></li></ul>"
                line.startsWith("- ") -> "<ul><li>${formatInline(line.removePrefix("- "))}</li></ul>"
                line.startsWith("> ") -> "<blockquote>${formatInline(line.removePrefix("> "))}</blockquote>"
                line.isBlank() -> "<p><br></p>"
                else -> "<p>${formatInline(line)}</p>"
            }
        }
    val imgTags = attachments
        .filter { it.kind == "image" || it.mime.startsWith("image/") }
        .joinToString("") { ref -> "<p><img data-att=\"${ref.blobId ?: ref.id}\" alt=\"${ref.name}\"></p>" }
    val fileTags = attachments
        .filterNot { it.kind == "image" || it.mime.startsWith("image/") }
        .joinToString("") { ref -> "<p><a data-att=\"${ref.blobId ?: ref.id}\">${ref.name}</a></p>" }
    return htmlBody + imgTags + fileTags
}

private fun formatInline(raw: String): String {
    var out = raw
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
    out = out.replace("&lt;u&gt;", "<u>").replace("&lt;/u&gt;", "</u>")
    out = out.replace(Regex("\\*\\*(.+?)\\*\\*"), "<strong>$1</strong>")
    out = out.replace(Regex("\\*(.+?)\\*"), "<em>$1</em>")
    out = out.replace(Regex("~~(.+?)~~"), "<s>$1</s>")
    out = out.replace(Regex("`(.+?)`"), "<code>$1</code>")
    return out
}

private fun decodeSampledBitmap(bytes: ByteArray, maxDimensionPx: Int = 2048): ImageBitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    }
    var sampleSize = 1
    while ((bounds.outWidth / sampleSize) > maxDimensionPx ||
        (bounds.outHeight / sampleSize) > maxDimensionPx
    ) {
        sampleSize *= 2
    }
    val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.asImageBitmap()
}

private fun saveAttachmentToDownloads(
    context: Context,
    ref: AttachmentRef,
    bytes: ByteArray,
): String {
    val cleanName = ref.name.ifBlank { "lampiran" }
        .replace(Regex("[\\\\/:*?\"<>|]"), "_")
    val mime = ref.mime.ifBlank { "application/octet-stream" }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, cleanName)
            put(MediaStore.Downloads.MIME_TYPE, mime)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: error("Gagal membuat berkas di Downloads")
        resolver.openOutputStream(uri)?.use { it.write(bytes) }
            ?: error("Gagal menulis berkas ke Downloads")
        values.clear()
        values.put(MediaStore.Downloads.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        return cleanName
    }
    @Suppress("DEPRECATION")
    val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
    dir.mkdirs()
    val outFile = java.io.File(dir, cleanName)
    outFile.writeBytes(bytes)
    return outFile.name
}
