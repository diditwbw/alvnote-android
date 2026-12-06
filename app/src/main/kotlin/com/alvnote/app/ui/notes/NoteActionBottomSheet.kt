package com.alvnote.app.ui.notes

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.text.HtmlCompat
import com.alvnote.app.R
import com.alvnote.app.auth.PlanEntitlements
import com.alvnote.app.ui.components.AlvnoteTextField
import com.alvnote.app.ui.theme.AlvnoteSpacing
import com.alvnote.app.ui.theme.AlvnoteTheme
import com.alvnote.app.ui.theme.WebNoteColors
import com.alvnote.core.data.repo.DecryptedNote

private enum class BottomMenuPage {
    MAIN,
    NOTEBOOKS,
    COLORS,
    TAGS,
    EXPORT_AS,
    COPY_AS,
    REMIND_ME,
    EXPIRY,
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NoteActionBottomSheet(
    note: DecryptedNote,
    isTrash: Boolean,
    planTier: String,
    existingNotebooks: List<String>,
    onDismiss: () -> Unit,
    onSelectNote: () -> Unit,
    onOpenNote: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleReadOnly: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleLock: () -> Unit,
    onSetReminderAt: (Long?) -> Unit,
    onToggleArchive: () -> Unit,
    onSetNotebook: (String) -> Unit,
    onSetColor: (String?) -> Unit,
    onSetTags: (List<String>) -> Unit,
    onDuplicate: () -> Unit,
    onToggleSyncOff: () -> Unit,
    onSetExpiresAt: (Long?) -> Unit,
    onMoveToTrash: () -> Unit,
    onRestore: () -> Unit,
    onPurgePermanent: () -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colors = AlvnoteTheme.colors
    val context = LocalContext.current
    val entitlements = remember(planTier) { PlanEntitlements.fromTier(planTier) }
    val isPro = entitlements.tier == "pro"
    var page by remember(note.id) { mutableStateOf(BottomMenuPage.MAIN) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.bgApp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(bottom = AlvnoteSpacing.lg),
        ) {
            if (isTrash) {
                SheetActionRow(
                    iconRes = R.drawable.ic_check,
                    label = "Pilih",
                    onClick = {
                        onDismiss()
                        onSelectNote()
                    },
                )
                SheetActionRow(
                    iconRes = R.drawable.ic_archive,
                    label = "Pulihkan",
                    onClick = {
                        onDismiss()
                        onRestore()
                    },
                )
                SheetActionRow(
                    iconRes = R.drawable.ic_trash,
                    label = "Hapus Permanen",
                    tint = colors.danger,
                    onClick = {
                        onDismiss()
                        onPurgePermanent()
                    },
                )
            } else {
                when (page) {
                    BottomMenuPage.MAIN -> {
                        SheetActionRow(
                            iconRes = R.drawable.ic_external_link,
                            label = "Open in new tab",
                            onClick = {
                                onDismiss()
                                onOpenNote()
                            },
                        )
                        SheetActionRow(
                            iconRes = R.drawable.ic_pin,
                            label = if (note.isPinned) "Unpin" else "Pin",
                            trailingCheck = note.isPinned,
                            onClick = {
                                onDismiss()
                                onTogglePin()
                            },
                        )
                        SheetActionRow(
                            iconRes = R.drawable.ic_file_edit,
                            label = "Read only",
                            trailingCheck = note.isReadOnly,
                            onClick = {
                                onDismiss()
                                onToggleReadOnly()
                            },
                        )
                        SheetActionRow(
                            iconRes = R.drawable.ic_star,
                            label = "Favorite",
                            trailingCheck = note.isFavorite,
                            iconTint = if (note.isFavorite) Color(0xFFEAB308) else colors.textSecondary,
                            onClick = {
                                onDismiss()
                                onToggleFavorite()
                            },
                        )
                        SheetActionRow(
                            iconRes = R.drawable.ic_lock,
                            label = if (note.isLocked) "Unlock" else "Lock",
                            trailingCheck = note.isLocked,
                            onClick = {
                                onDismiss()
                                onToggleLock()
                            },
                        )
                        SheetActionRow(
                            iconRes = R.drawable.ic_bell,
                            label = "Remind me",
                            trailingCheck = note.reminderAt != null,
                            showChevron = note.reminderAt == null,
                            onClick = { page = BottomMenuPage.REMIND_ME },
                        )
                        SheetActionRow(
                            iconRes = R.drawable.ic_archive,
                            label = if (note.isArchived) "Unarchive" else "Archive",
                            onClick = {
                                onDismiss()
                                onToggleArchive()
                            },
                        )
                        SheetActionRow(
                            iconRes = R.drawable.ic_check,
                            label = "Pilih",
                            onClick = {
                                onDismiss()
                                onSelectNote()
                            },
                        )

                        HorizontalDivider(color = colors.border, modifier = Modifier.padding(vertical = AlvnoteSpacing.xs))

                        SheetActionRow(
                            iconRes = R.drawable.ic_notebook,
                            label = "Notebooks",
                            showChevron = true,
                            onClick = { page = BottomMenuPage.NOTEBOOKS },
                        )
                        SheetActionRow(
                            iconRes = R.drawable.ic_palette,
                            label = "Assign color",
                            showChevron = true,
                            onClick = { page = BottomMenuPage.COLORS },
                        )
                        SheetActionRow(
                            iconRes = R.drawable.ic_hash,
                            label = "Tags",
                            showChevron = true,
                            onClick = { page = BottomMenuPage.TAGS },
                        )

                        HorizontalDivider(color = colors.border, modifier = Modifier.padding(vertical = AlvnoteSpacing.xs))

                        SheetActionRow(
                            iconRes = R.drawable.ic_printer,
                            label = "Print",
                            onClick = {
                                onDismiss()
                                onShowMessage("Fitur Print belum tersedia di Android")
                            },
                        )
                        SheetActionRow(
                            iconRes = R.drawable.ic_cloud_upload,
                            label = "Publish",
                            onClick = {
                                onDismiss()
                                onShowMessage("Fitur Publish belum tersedia di Android")
                            },
                        )
                        SheetActionRow(
                            iconRes = R.drawable.ic_upload,
                            label = "Export as",
                            showChevron = true,
                            onClick = { page = BottomMenuPage.EXPORT_AS },
                        )
                        SheetActionRow(
                            iconRes = R.drawable.ic_copy,
                            label = "Copy as",
                            enabled = isPro,
                            showLock = !isPro,
                            showChevron = isPro,
                            onClick = { page = BottomMenuPage.COPY_AS },
                        )
                        SheetActionRow(
                            iconRes = R.drawable.ic_link,
                            label = "Copy link",
                            enabled = isPro,
                            showLock = !isPro,
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("Link Catatan", "alvnote://note/${note.id}"))
                                onDismiss()
                                onShowMessage("Link catatan disalin")
                            },
                        )
                        SheetActionRow(
                            iconRes = R.drawable.ic_copy_plus,
                            label = "Duplicate",
                            enabled = isPro,
                            showLock = !isPro,
                            onClick = {
                                onDismiss()
                                onDuplicate()
                            },
                        )
                        SheetActionRow(
                            iconRes = R.drawable.ic_cloud_off,
                            label = "Sync off",
                            enabled = isPro,
                            showLock = !isPro,
                            trailingCheck = isPro && note.syncOff,
                            onClick = {
                                onDismiss()
                                onToggleSyncOff()
                            },
                        )

                        HorizontalDivider(color = colors.border, modifier = Modifier.padding(vertical = AlvnoteSpacing.xs))

                        SheetActionRow(
                            iconRes = R.drawable.ic_flame,
                            label = "Set expiry",
                            enabled = isPro,
                            showLock = !isPro,
                            showChevron = isPro,
                            trailingCheck = isPro && note.expiresAt != null,
                            onClick = { page = BottomMenuPage.EXPIRY },
                        )
                        SheetActionRow(
                            iconRes = R.drawable.ic_trash,
                            label = "Move to trash",
                            tint = colors.danger,
                            onClick = {
                                onDismiss()
                                onMoveToTrash()
                            },
                        )
                    }

                    BottomMenuPage.NOTEBOOKS -> {
                        var customNotebook by remember(note.id) { mutableStateOf("") }
                        SubPageHeader(title = "Notebooks", onBack = { page = BottomMenuPage.MAIN })
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = AlvnoteSpacing.lg, vertical = AlvnoteSpacing.sm),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AlvnoteSpacing.sm),
                        ) {
                            AlvnoteTextField(
                                value = customNotebook,
                                onValueChange = { customNotebook = it },
                                label = "Notebook baru (mis. kerja/proyek)",
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                onClick = {
                                    val clean = customNotebook.trim().trim('/')
                                    if (clean.isNotEmpty()) {
                                        onDismiss()
                                        onSetNotebook(clean)
                                    }
                                },
                            ) {
                                Text("Simpan")
                            }
                        }
                        existingNotebooks.forEach { nb ->
                            SheetActionRow(
                                iconRes = R.drawable.ic_notebook,
                                label = nb,
                                trailingCheck = note.notebook == nb,
                                onClick = {
                                    onDismiss()
                                    onSetNotebook(nb)
                                },
                            )
                        }
                        if (note.notebook.isNotBlank()) {
                            HorizontalDivider(color = colors.border, modifier = Modifier.padding(vertical = AlvnoteSpacing.xs))
                            SheetActionRow(
                                iconRes = R.drawable.ic_trash,
                                label = "Keluarkan dari notebook",
                                tint = colors.danger,
                                onClick = {
                                    onDismiss()
                                    onSetNotebook("")
                                },
                            )
                        }
                    }

                    BottomMenuPage.COLORS -> {
                        SubPageHeader(title = "Assign color", onBack = { page = BottomMenuPage.MAIN })
                        WebNoteColors.forEachIndexed { idx, option ->
                            val locked = idx >= entitlements.noteColorLimit
                            val isActive = note.color.equals(option.hex, ignoreCase = true)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .alpha(if (locked) 0.5f else 1f)
                                    .clickable(enabled = !locked) {
                                        onDismiss()
                                        onSetColor(option.hex)
                                    }
                                    .padding(horizontal = AlvnoteSpacing.lg, vertical = AlvnoteSpacing.md),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(option.color),
                                )
                                Spacer(modifier = Modifier.width(AlvnoteSpacing.md))
                                Text(
                                    text = option.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = colors.textPrimary,
                                    modifier = Modifier.weight(1f),
                                )
                                if (locked) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_lock),
                                        contentDescription = "Pro",
                                        tint = Color(0xFFF59E0B),
                                        modifier = Modifier.size(16.dp),
                                    )
                                } else if (isActive) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_check),
                                        contentDescription = "Aktif",
                                        tint = colors.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                        if (!note.color.isNullOrBlank()) {
                            HorizontalDivider(color = colors.border, modifier = Modifier.padding(vertical = AlvnoteSpacing.xs))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onDismiss()
                                        onSetColor(null)
                                    }
                                    .padding(horizontal = AlvnoteSpacing.lg, vertical = AlvnoteSpacing.md),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Hapus warna",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = colors.textSecondary,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }

                    BottomMenuPage.TAGS -> {
                        var tagInput by remember(note.id) { mutableStateOf("") }
                        var currentTags by remember(note.id) { mutableStateOf(note.tags) }
                        SubPageHeader(title = "Tags", onBack = { page = BottomMenuPage.MAIN })
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = AlvnoteSpacing.lg, vertical = AlvnoteSpacing.sm),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AlvnoteSpacing.sm),
                        ) {
                            AlvnoteTextField(
                                value = tagInput,
                                onValueChange = { tagInput = it },
                                label = "Tambah tag",
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                onClick = {
                                    val clean = tagInput.trim().removePrefix("#")
                                    if (clean.isNotEmpty() && clean !in currentTags) {
                                        currentTags = currentTags + clean
                                        tagInput = ""
                                    }
                                },
                            ) {
                                Text("Tambah")
                            }
                        }
                        if (currentTags.isNotEmpty()) {
                            FlowRow(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = AlvnoteSpacing.lg, vertical = AlvnoteSpacing.xs),
                                horizontalArrangement = Arrangement.spacedBy(AlvnoteSpacing.sm),
                            ) {
                                currentTags.forEach { tag ->
                                    AssistChip(
                                        onClick = { currentTags = currentTags - tag },
                                        label = { Text("#$tag  ×") },
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(AlvnoteSpacing.sm))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = AlvnoteSpacing.lg),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            TextButton(
                                onClick = {
                                    onDismiss()
                                    onSetTags(currentTags)
                                },
                            ) {
                                Text("Simpan Tags", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    BottomMenuPage.EXPORT_AS -> {
                        SubPageHeader(title = "Export as", onBack = { page = BottomMenuPage.MAIN })
                        SheetActionRow(
                            iconRes = R.drawable.ic_code,
                            label = "Markdown",
                            onClick = {
                                shareNoteText(context, note, format = "markdown")
                                onDismiss()
                            },
                        )
                        SheetActionRow(
                            iconRes = R.drawable.ic_code,
                            label = "HTML",
                            onClick = {
                                shareNoteText(context, note, format = "html")
                                onDismiss()
                            },
                        )
                        SheetActionRow(
                            iconRes = R.drawable.ic_note,
                            label = "Plain text",
                            onClick = {
                                shareNoteText(context, note, format = "text")
                                onDismiss()
                            },
                        )
                    }

                    BottomMenuPage.COPY_AS -> {
                        SubPageHeader(title = "Copy as", onBack = { page = BottomMenuPage.MAIN })
                        SheetActionRow(
                            iconRes = R.drawable.ic_code,
                            label = "Markdown",
                            onClick = {
                                copyNoteText(context, note, format = "markdown")
                                onDismiss()
                                onShowMessage("Disalin sebagai Markdown")
                            },
                        )
                        SheetActionRow(
                            iconRes = R.drawable.ic_code,
                            label = "HTML",
                            onClick = {
                                copyNoteText(context, note, format = "html")
                                onDismiss()
                                onShowMessage("Disalin sebagai HTML")
                            },
                        )
                        SheetActionRow(
                            iconRes = R.drawable.ic_note,
                            label = "Plain text",
                            onClick = {
                                copyNoteText(context, note, format = "text")
                                onDismiss()
                                onShowMessage("Disalin sebagai teks biasa")
                            },
                        )
                    }

                    BottomMenuPage.REMIND_ME -> {
                        SubPageHeader(title = "Remind me", onBack = { page = BottomMenuPage.MAIN })
                        val now = System.currentTimeMillis()
                        val reminderPresets = listOf(
                            "1 Jam lagi" to (now + 3_600_000L),
                            "24 Jam lagi" to (now + 86_400_000L),
                            "7 Hari lagi" to (now + 7 * 86_400_000L),
                        )
                        reminderPresets.forEach { (label, targetMs) ->
                            SheetActionRow(
                                iconRes = R.drawable.ic_bell,
                                label = label,
                                onClick = {
                                    onDismiss()
                                    onSetReminderAt(targetMs)
                                },
                            )
                        }
                        if (note.reminderAt != null) {
                            HorizontalDivider(color = colors.border, modifier = Modifier.padding(vertical = AlvnoteSpacing.xs))
                            SheetActionRow(
                                iconRes = R.drawable.ic_trash,
                                label = "Hapus Pengingat",
                                tint = colors.danger,
                                onClick = {
                                    onDismiss()
                                    onSetReminderAt(null)
                                },
                            )
                        }
                    }

                    BottomMenuPage.EXPIRY -> {
                        SubPageHeader(title = "Auto-hapus ke Sampah", onBack = { page = BottomMenuPage.MAIN })
                        val now = System.currentTimeMillis()
                        val expiryPresets = listOf(
                            "1 Jam dari sekarang" to 3_600_000L,
                            "24 Jam (1 Hari)" to 86_400_000L,
                            "7 Hari (1 Minggu)" to 7 * 86_400_000L,
                            "30 Hari (1 Bulan)" to 30 * 86_400_000L,
                        )
                        expiryPresets.forEach { (label, offsetMs) ->
                            SheetActionRow(
                                iconRes = R.drawable.ic_flame,
                                label = label,
                                onClick = {
                                    onDismiss()
                                    onSetExpiresAt(now + offsetMs)
                                },
                            )
                        }
                        if (note.expiresAt != null) {
                            HorizontalDivider(color = colors.border, modifier = Modifier.padding(vertical = AlvnoteSpacing.xs))
                            SheetActionRow(
                                iconRes = R.drawable.ic_trash,
                                label = "Batalkan Expiry",
                                tint = colors.danger,
                                onClick = {
                                    onDismiss()
                                    onSetExpiresAt(null)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SubPageHeader(title: String, onBack: () -> Unit) {
    val colors = AlvnoteTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AlvnoteSpacing.sm, vertical = AlvnoteSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(
                painter = painterResource(R.drawable.ic_back),
                contentDescription = "Kembali",
                tint = colors.textPrimary,
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
        )
    }
    HorizontalDivider(color = colors.border)
}

@Composable
private fun SheetActionRow(
    iconRes: Int,
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    tint: Color? = null,
    iconTint: Color? = null,
    showChevron: Boolean = false,
    showLock: Boolean = false,
    trailingCheck: Boolean = false,
) {
    val colors = AlvnoteTheme.colors
    val effectiveTextColor = tint ?: colors.textPrimary
    val effectiveIconColor = iconTint ?: tint ?: colors.textSecondary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.5f)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = AlvnoteSpacing.lg, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = effectiveIconColor,
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(AlvnoteSpacing.md))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = effectiveTextColor,
            modifier = Modifier.weight(1f),
        )
        if (showLock) {
            Icon(
                painter = painterResource(R.drawable.ic_lock),
                contentDescription = "Pro",
                tint = Color(0xFFF59E0B),
                modifier = Modifier.size(16.dp),
            )
        } else if (trailingCheck) {
            Icon(
                painter = painterResource(R.drawable.ic_check),
                contentDescription = "Aktif",
                tint = colors.primary,
                modifier = Modifier.size(18.dp),
            )
        } else if (showChevron) {
            Icon(
                painter = painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = colors.textMuted,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

private fun formatNoteForExport(note: DecryptedNote, format: String): String {
    val title = note.title.ifBlank { "(Tanpa Judul)" }
    val plain = HtmlCompat.fromHtml(note.content, HtmlCompat.FROM_HTML_MODE_COMPACT)
        .toString()
        .replace('\u00A0', ' ')
        .trim()
    return when (format) {
        "html" -> "<h1>$title</h1>\n${note.content}"
        "markdown" -> "# $title\n\n$plain"
        else -> "$title\n\n$plain"
    }
}

private fun copyNoteText(context: Context, note: DecryptedNote, format: String) {
    val text = formatNoteForExport(note, format)
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText(note.title.ifBlank { "Catatan" }, text))
}

private fun shareNoteText(context: Context, note: DecryptedNote, format: String) {
    val text = formatNoteForExport(note, format)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, note.title.ifBlank { "Catatan" })
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, "Export catatan"))
}

