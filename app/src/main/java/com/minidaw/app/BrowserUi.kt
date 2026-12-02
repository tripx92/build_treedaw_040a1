package com.minidaw.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class LibItem(val name: String, val uri: Uri, val cat: String, val ms: Long = 0)

class BrowserState {
    var cat by mutableIntStateOf(0)
    var query by mutableStateOf("")
    var tree by mutableStateOf<Uri?>(null)
    val items = mutableStateListOf<LibItem>()
    var scanning by mutableStateOf(false)
}

private val CATS = listOf("Sounds", "Drums", "Samples", "All")
private val AUDIO_EXT = setOf("wav", "mp3", "ogg", "flac", "m4a", "aac", "aif", "aiff", "opus")

fun UiState.initBrowser() {
    val p = ctx.getSharedPreferences("treedaw", Context.MODE_PRIVATE).getString("tree_uri", null)
    if (p != null) {
        val u = Uri.parse(p)
        if (ctx.contentResolver.persistedUriPermissions.any { it.uri == u && it.isReadPermission }) browser.tree = u
    }
    rescanBrowser()
}

fun UiState.setBrowserTree(uri: Uri) {
    try { ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Throwable) {}
    ctx.getSharedPreferences("treedaw", Context.MODE_PRIVATE).edit().putString("tree_uri", uri.toString()).apply()
    browser.tree = uri
    rescanBrowser()
}

fun UiState.rescanBrowser() {
    if (browser.scanning) return
    browser.scanning = true
    scope.launch {
        val list = withContext(Dispatchers.IO) { scanAudio(ctx, browser.tree) }
        browser.items.clear(); browser.items.addAll(list)
        browser.scanning = false
    }
}

private fun classify(name: String, rel: String): String {
    val s = (name + " " + rel).lowercase()
    return when {
        listOf("kick", "snare", "hat", "clap", "drum", "perc", "tom", "cym", "808", "909").any { it in s } -> "Drums"
        listOf("loop", "stem", "vocal", "vox", "break", "sample", "fx", "riser", "atmos", "field").any { it in s } -> "Samples"
        else -> "Sounds"
    }
}

private fun scanAudio(ctx: Context, tree: Uri?): List<LibItem> {
    val out = ArrayList<LibItem>()
    val r = ctx.contentResolver
    if (tree != null) {
        fun walk(docId: String, rel: String, depth: Int) {
            if (depth > 4 || out.size > 600) return
            val u = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId)
            r.query(u, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE), null, null, null)?.use { c ->
                while (c.moveToNext() && out.size <= 600) {
                    val id = c.getString(0) ?: continue
                    val nm = c.getString(1) ?: continue
                    val mime = c.getString(2) ?: ""
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) walk(id, "$rel/$nm", depth + 1)
                    else if (mime.startsWith("audio/") || nm.substringAfterLast('.', "").lowercase() in AUDIO_EXT)
                        out.add(LibItem(nm, DocumentsContract.buildDocumentUriUsingTree(tree, id), classify(nm, rel)))
                }
            }
        }
        try { walk(DocumentsContract.getTreeDocumentId(tree), "", 0) } catch (_: Throwable) {}
    }
    if (out.isEmpty()) {
        val col = if (Build.VERSION.SDK_INT >= 29) MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL) else MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val relCol = if (Build.VERSION.SDK_INT >= 29) MediaStore.Audio.Media.RELATIVE_PATH else MediaStore.Audio.Media.DATA
        try {
            r.query(col, arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.DISPLAY_NAME, MediaStore.Audio.Media.DURATION, relCol), null, null, "${MediaStore.Audio.Media.DISPLAY_NAME} ASC")?.use { c ->
                while (c.moveToNext() && out.size <= 600) {
                    val id = c.getLong(0); val nm = c.getString(1) ?: continue; val ms = c.getLong(2); val rel = c.getString(3) ?: ""
                    out.add(LibItem(nm, Uri.withAppendedPath(col, id.toString()), classify(nm, rel), ms))
                }
            }
        } catch (_: Throwable) {}
    }
    return out
}

fun UiState.loadFromBrowser(item: LibItem) {
    val t = selectedTrack
    val s = selScene.coerceIn(0, sceneCount - 1)
    if (t == null) { message = "Select a track first"; return }
    when (t.type) {
        0 -> loadAudio(t.id, s, item.uri)
        1 -> { setInstType(t, 5); loadInstSample(t.id, item.uri); message = "Loaded into Sampler on ${t.name}" }
        else -> message = "Select an audio or MIDI track"
    }
}

@Composable
fun BrowserPane(ui: UiState, modifier: Modifier = Modifier) {
    val b = ui.browser
    val q = b.query.trim().lowercase()
    val list = b.items.filter { (b.cat == 3 || it.cat == CATS[b.cat]) && (q.isEmpty() || q in it.name.lowercase()) }
    Column(modifier.fillMaxHeight().background(Pal.panel).padding(4.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("BROWSER", color = Pal.text, fontSize = 10.sp, modifier = Modifier.weight(1f))
            Btn("Files…", false, Modifier.width(44.dp).height(20.dp)) { ui.dialog = "openFiles" }
            Btn("Folder…", false, Modifier.width(48.dp).height(20.dp)) { ui.dialog = "tree" }
            Btn("↻", false, Modifier.width(22.dp).height(20.dp)) { ui.rescanBrowser() }
        }
        Row(Modifier.fillMaxWidth().height(24.dp).background(Pal.field, RoundedCornerShape(2.dp)).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                BasicTextField(value = b.query, onValueChange = { b.query = it }, singleLine = true, textStyle = TextStyle(color = Pal.text, fontSize = 11.sp), cursorBrush = SolidColor(Pal.text), modifier = Modifier.fillMaxWidth())
                if (b.query.isEmpty()) Text("Search…", color = Pal.dim, fontSize = 11.sp)
            }
            if (b.query.isNotEmpty()) Text("×", color = Pal.dim, fontSize = 13.sp, modifier = Modifier.clickable { b.query = "" }.padding(horizontal = 3.dp))
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            CATS.forEachIndexed { i, n ->
                val cnt = if (i == 3) b.items.size else b.items.count { it.cat == n }
                Row(Modifier.fillMaxWidth().height(22.dp).background(if (b.cat == i) Pal.orange else Pal.panel2, RoundedCornerShape(2.dp))
                    .clickable { b.cat = i }.padding(horizontal = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(n, color = Pal.text, fontSize = 11.sp, modifier = Modifier.weight(1f))
                    Text("$cnt", color = Pal.dim, fontSize = 9.sp)
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Pal.line))
        when {
            b.scanning -> Text("Scanning…", color = Pal.dim, fontSize = 10.sp)
            list.isEmpty() -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("No audio files found", color = Pal.dim, fontSize = 10.sp)
                Text("Tap Files… to pick audio from anywhere on the phone, or Folder… to index a folder.", color = Pal.dim, fontSize = 9.sp)
            }
            else -> Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                for (it in list) {
                    Row(Modifier.fillMaxWidth().background(Pal.panel2, RoundedCornerShape(2.dp)).clickable { ui.loadFromBrowser(it) }.padding(horizontal = 5.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(it.name, color = Pal.text, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        if (it.ms > 0) Text("${it.ms / 1000}s", color = Pal.dim, fontSize = 9.sp)
                    }
                }
            }
        }
    }
}
