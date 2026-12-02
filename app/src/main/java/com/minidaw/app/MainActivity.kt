package com.minidaw.app

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.delay
import java.io.File

class MainActivity : ComponentActivity() {
    private var uiRef: UiState? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prevHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                File(filesDir, "last_crash.txt").writeText("${thread.name}: ${throwable.stackTraceToString()}")
            } catch (_: Throwable) {}
            prevHandler?.uncaughtException(thread, throwable)
        }
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.navigationBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        val canRec = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        Native.nativeStart(canRec)
        setContent {
            val ctx = LocalContext.current
            val scope = rememberCoroutineScope()
            val ui = remember { UiState(ctx, scope).also { it.boot(); it.initBrowser(); uiRef = it } }
            val pickAudio = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
                if (uri != null) {
                    val t = ui.pendingLoadTrack
                    val s = ui.pendingLoadSlot
                    if (s == -2) ui.loadInstSample(t, uri) else if (t >= 0 && s >= 0) ui.loadAudio(t, s, uri)
                }
                ui.pendingLoadTrack = -1; ui.pendingLoadSlot = -1
            }
            val pickFiles = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
                if (uris.isNotEmpty()) ui.importMultiple(uris)
            }
            val pickTree = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
                if (uri != null) ui.setBrowserTree(uri)
            }
            val reqMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
                if (ok) {
                    Native.nativeStart(true)
                    ui.updateInputNeed()
                    ui.message = "Microphone ready"
                } else ui.message = "Microphone permission denied"
            }

            LaunchedEffect(ui.dialog) {
                when (ui.dialog) {
                    "openAudio" -> { ui.dialog = null; pickAudio.launch(arrayOf("audio/*")) }
                    "openFiles" -> { ui.dialog = null; pickFiles.launch(arrayOf("audio/*")) }
                    "tree" -> { ui.dialog = null; pickTree.launch(null) }
                    "mic" -> { ui.dialog = null; reqMic.launch(Manifest.permission.RECORD_AUDIO) }
                }
            }
            LaunchedEffect(Unit) {
                val crashFile = File(ctx.filesDir, "last_crash.txt")
                if (crashFile.exists()) {
                    val txt = crashFile.readText()
                    crashFile.delete()
                    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("TreeDAW crash", txt))
                    ui.message = "Лог прошлого падения скопирован в буфер"
                }
                var n = 0
                while (true) {
                    ui.poll()
                    if (n % 30 == 0) Native.nativeCheckInput()
                    if (n % 20 == 0 && ui.message != null) ui.message = null
                    n++
                    delay(33)
                }
            }
            Box(Modifier.fillMaxSize()) {
                LiveScreen(ui)
                Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 26.dp)) { KnobTip() }
            }
        }
    }

    override fun onPause() {
        super.onPause()
        try { uiRef?.autoSaveHistory() } catch (_: Throwable) {}
    }

    override fun onDestroy() {
        if (isFinishing) Native.nativeStop()
        super.onDestroy()
    }
}
