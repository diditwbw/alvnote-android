package com.alvnote.app.ui.editor

import android.annotation.SuppressLint
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.viewinterop.AndroidView
import com.alvnote.app.ui.theme.AlvnoteColors
import com.alvnote.app.ui.theme.AlvnoteTheme
import com.alvnote.core.data.repo.AttachmentRef
import kotlinx.coroutines.runBlocking
import java.io.ByteArrayInputStream

/**
 * WebView terkunci khusus untuk merender HTML catatan (tanpa JS, tanpa jaringan,
 * tanpa akses file). Gambar <img data-att="ID"> didekripsi on-the-fly lewat
 * shouldInterceptRequest.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun NoteHtmlWebView(
    htmlContent: String,
    attachments: List<AttachmentRef>,
    onLoadAttachment: (suspend (AttachmentRef) -> ByteArray)?,
    modifier: Modifier = Modifier,
) {
    val colors = AlvnoteTheme.colors
    val byId = remember(attachments) {
        buildMap {
            for (att in attachments) {
                put(att.id, att)
                att.blobId?.takeIf { it.isNotBlank() }?.let { put(it, att) }
            }
        }
    }
    val document = remember(htmlContent, attachments, colors) {
        buildStyledSanitizedDocument(
            rawHtml = htmlContent,
            attachments = attachments,
            colors = colors,
        )
    }

    AndroidView(
        modifier = modifier,
        factory = { context ->
            WebView(context).apply {
                settings.javaScriptEnabled = false
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                @Suppress("DEPRECATION")
                settings.allowFileAccessFromFileURLs = false
                @Suppress("DEPRECATION")
                settings.allowUniversalAccessFromFileURLs = false
                settings.blockNetworkLoads = true
                settings.domStorageEnabled = false
                settings.databaseEnabled = false
                settings.setSupportZoom(true)
                settings.builtInZoomControls = true
                settings.displayZoomControls = false
            }
        },
        update = { webView ->
            webView.setBackgroundColor(colors.bgApp.toArgb())
            webView.webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?,
                ): Boolean = true

                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?,
                ): WebResourceResponse? {
                    val uri = request?.url ?: return null
                    if (uri.scheme != "https" || uri.host != LOCAL_HOST) return null
                    val path = uri.path ?: return null
                    if (!path.startsWith(ATT_PATH_PREFIX)) return null
                    val attId = path.removePrefix(ATT_PATH_PREFIX)
                    val ref = byId[attId] ?: return null
                    val loader = onLoadAttachment ?: return null
                    val bytes = runCatching { runBlocking { loader(ref) } }.getOrNull() ?: return null
                    val mime = ref.mime.ifBlank { "image/png" }
                    return WebResourceResponse(mime, null, ByteArrayInputStream(bytes))
                }
            }
            webView.loadDataWithBaseURL(
                "https://$LOCAL_HOST/",
                document,
                "text/html",
                "UTF-8",
                null,
            )
        },
    )
}

private const val LOCAL_HOST = "alvnote.local"
private const val ATT_PATH_PREFIX = "/att/"

private fun buildStyledSanitizedDocument(
    rawHtml: String,
    attachments: List<AttachmentRef>,
    colors: AlvnoteColors,
): String {
    val sanitized = sanitizeNoteHtml(rawHtml)
    val usedIds = mutableSetOf<String>()

    val imgWithAttRegex = Regex("<img\\b([^>]*?)data-att\\s*=\\s*[\"']([^\"']+)[\"']([^>]*)>", RegexOption.IGNORE_CASE)
    val rewritten = imgWithAttRegex.replace(sanitized) { match ->
        val before = match.groupValues[1]
        val attId = match.groupValues[2]
        val after = match.groupValues[3]
        usedIds.add(attId)
        val cleanedAttrs = ("$before $after")
            .replace(Regex("\\bsrc\\s*=\\s*[\"'][^\"']*[\"']", RegexOption.IGNORE_CASE), "")
            .trim()
        "<img src=\"https://$LOCAL_HOST$ATT_PATH_PREFIX$attId\" $cleanedAttrs>"
    }

    val extraImages = attachments
        .filter { (it.kind == "image" || it.mime.startsWith("image/")) && it.id !in usedIds }
        .joinToString("") { ref ->
            "<p><img src=\"https://$LOCAL_HOST$ATT_PATH_PREFIX${ref.id}\" alt=\"${escapeHtml(ref.name)}\"></p>"
        }

    val bodyHtml = if (rewritten.isBlank() && extraImages.isBlank()) {
        "<p class=\"empty\">(Catatan kosong)</p>"
    } else if (!rewritten.contains("<")) {
        "<p>${escapeHtml(rewritten).replace("\n", "<br>")}</p>$extraImages"
    } else {
        rewritten + extraImages
    }

    return """
        <!DOCTYPE html>
        <html>
        <head>
        <meta charset="utf-8">
        <meta name="viewport" content="width=device-width, initial-scale=1.0">
        <style>
          :root {
            --bg-app: ${colors.bgApp.toCssHex()};
            --bg-surface: ${colors.bgSurface.toCssHex()};
            --border: ${colors.border.toCssHex()};
            --text-primary: ${colors.textPrimary.toCssHex()};
            --text-secondary: ${colors.textSecondary.toCssHex()};
            --text-muted: ${colors.textMuted.toCssHex()};
            --primary: ${colors.primary.toCssHex()};
          }
          body {
            margin: 0;
            padding: 16px;
            background: var(--bg-app);
            color: var(--text-primary);
            font-family: sans-serif;
            font-size: 15px;
            line-height: 1.65;
            word-wrap: break-word;
          }
          h1, h2, h3, h4 { color: var(--text-primary); margin: 0.9em 0 0.4em; line-height: 1.3; }
          p { margin: 0 0 0.75em; }
          ul, ol { margin: 0 0 0.75em; padding-left: 1.4em; }
          ul { list-style-type: disc; }
          ol { list-style-type: decimal; }
          li { margin-bottom: 0.25em; }
          hr { border: none; border-top: 1px solid var(--border); margin: 1em 0; }
          ul[data-type="taskList"], ul.todo-list { list-style: none; padding-left: 0; }
          ul[data-type="taskList"] li, li.todo-item { display: flex; align-items: flex-start; gap: 8px; }
          ul[data-type="taskList"] input[type="checkbox"], li.todo-item input[type="checkbox"] { margin-top: 4px; accent-color: var(--primary); }
          ul[data-type="taskList"] li[data-checked="true"] > div,
          ul[data-type="taskList"] li[data-checked="true"] p,
          li.todo-item.todo-checked > span { text-decoration: line-through; color: var(--text-muted); }
          blockquote {
            margin: 0.75em 0;
            padding: 8px 12px;
            border-left: 3px solid var(--primary);
            background: var(--bg-surface);
            color: var(--text-secondary);
            border-radius: 6px;
          }
          pre, code {
            background: var(--bg-surface);
            border: 1px solid var(--border);
            border-radius: 6px;
            font-family: monospace;
            font-size: 13px;
          }
          pre { padding: 10px 12px; overflow-x: auto; }
          code { padding: 2px 5px; }
          img {
            display: block;
            max-width: 100%;
            height: auto;
            margin: 12px 0;
            border-radius: 10px;
            border: 1px solid var(--border);
          }
          .empty { color: var(--text-muted); font-style: italic; }
        </style>
        </head>
        <body>$bodyHtml</body>
        </html>
    """.trimIndent()
}

private fun sanitizeNoteHtml(raw: String): String {
    if (raw.isBlank()) return ""
    return raw
        .replace(Regex("<script\\b[^>]*>[\\s\\S]*?</script>", RegexOption.IGNORE_CASE), "")
        .replace(Regex("<iframe\\b[^>]*>[\\s\\S]*?</iframe>", RegexOption.IGNORE_CASE), "")
        .replace(Regex("<(object|embed|link|meta)\\b[^>]*>", RegexOption.IGNORE_CASE), "")
        .replace(Regex("\\son[a-z]+\\s*=\\s*(\"[^\"]*\"|'[^']*'|[^\\s>]+)", RegexOption.IGNORE_CASE), "")
        .replace(Regex("javascript:", RegexOption.IGNORE_CASE), "")
}

private fun escapeHtml(text: String): String =
    text.replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")

private fun Color.toCssHex(): String {
    val argb = toArgb()
    val rgb = argb and 0x00FFFFFF
    return "#%06x".format(rgb)
}

