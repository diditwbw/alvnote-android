package com.alvnote.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.text.HtmlCompat
import com.alvnote.app.R
import com.alvnote.app.ui.theme.AlvnoteSpacing
import com.alvnote.app.ui.theme.AlvnoteTheme
import com.alvnote.core.data.repo.DecryptedNote

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NoteCard(
    note: DecryptedNote,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    selectionMode: Boolean = false,
    selected: Boolean = false,
    onToggleSelect: (() -> Unit)? = null,
    onMenuClick: (() -> Unit)? = null,
) {
    val colors = AlvnoteTheme.colors
    val accentColor = remember(note.color) { parseNoteColor(note.color) }
    val previewText = remember(note.content) {
        val withoutImgs = note.content.replace(Regex("<img\\b[^>]*>", RegexOption.IGNORE_CASE), "")
        HtmlCompat.fromHtml(withoutImgs, HtmlCompat.FROM_HTML_MODE_COMPACT)
            .toString()
            .replace('\u00A0', ' ')
            .replace('\uFFFC', ' ')
            .trim()
    }
    val imageCount = remember(note.attachments) {
        note.attachments.count { it.kind == "image" || it.mime.startsWith("image/") }
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            ),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = if (selected) colors.primary.copy(alpha = 0.08f) else colors.bgSurface,
        ),
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) colors.primary else (accentColor?.copy(alpha = 0.55f) ?: colors.border),
        ),
    ) {
        Column(modifier = Modifier.padding(AlvnoteSpacing.lg)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    if (accentColor != null) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(accentColor),
                        )
                        Spacer(modifier = Modifier.width(AlvnoteSpacing.sm))
                    }
                    Text(
                        text = note.title.ifBlank { "(Tanpa Judul)" },
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (note.isPinned) {
                        Spacer(modifier = Modifier.width(AlvnoteSpacing.xs))
                        Icon(
                            painter = painterResource(R.drawable.ic_pin),
                            contentDescription = "Disematkan",
                            tint = colors.primary,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    if (note.isFavorite) {
                        Spacer(modifier = Modifier.width(AlvnoteSpacing.xs))
                        Icon(
                            painter = painterResource(R.drawable.ic_star),
                            contentDescription = "Favorit",
                            tint = Color(0xFFEAB308),
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    if (note.isLocked) {
                        Spacer(modifier = Modifier.width(AlvnoteSpacing.xs))
                        Icon(
                            painter = painterResource(R.drawable.ic_lock),
                            contentDescription = "Terkunci",
                            tint = colors.textMuted,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    if (note.isReadOnly) {
                        Spacer(modifier = Modifier.width(AlvnoteSpacing.xs))
                        Icon(
                            painter = painterResource(R.drawable.ic_file_edit),
                            contentDescription = "Hanya Baca",
                            tint = colors.textMuted,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
                if (note.syncState == DecryptedNote.SYNC_PENDING) {
                    Spacer(modifier = Modifier.width(AlvnoteSpacing.sm))
                    Text(
                        text = "Menunggu sinkron",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.warning,
                    )
                }
                if (selectionMode && onToggleSelect != null) {
                    Spacer(modifier = Modifier.width(AlvnoteSpacing.sm))
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(if (selected) colors.primary else Color.Transparent)
                            .border(
                                width = 1.5.dp,
                                color = if (selected) colors.primary else colors.textMuted.copy(alpha = 0.55f),
                                shape = CircleShape,
                            )
                            .clickable(onClick = onToggleSelect),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (selected) {
                            Icon(
                                painter = painterResource(R.drawable.ic_check),
                                contentDescription = "Dipilih",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                } else if (onMenuClick != null) {
                    Spacer(modifier = Modifier.width(AlvnoteSpacing.xs))
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onMenuClick),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_more_vert),
                            contentDescription = "Menu catatan",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            if (note.isLocked) {
                Spacer(modifier = Modifier.height(AlvnoteSpacing.xs))
                Text(
                    text = "Catatan terkunci",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textMuted,
                )
            } else if (previewText.isNotBlank()) {
                Spacer(modifier = Modifier.height(AlvnoteSpacing.xs))
                Text(
                    text = previewText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (imageCount > 0 || note.tags.isNotEmpty()) {
                Spacer(modifier = Modifier.height(AlvnoteSpacing.sm))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(AlvnoteSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (imageCount > 0) {
                        Text(
                            text = "$imageCount gambar",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.primary,
                        )
                    }
                    note.tags.take(3).forEach { tag ->
                        Text(
                            text = "#$tag",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted,
                        )
                    }
                }
            }
        }
    }
}

private fun parseNoteColor(raw: String?): Color? {
    if (raw.isNullOrBlank()) return null
    val clean = raw.trim().removePrefix("#")
    if (clean.length != 6 && clean.length != 8) return null
    val parsed = clean.toLongOrNull(16) ?: return null
    val argb = if (clean.length == 6) (0xFF000000L or parsed) else parsed
    return Color(argb.toInt())
}

