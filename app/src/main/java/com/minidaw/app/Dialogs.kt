package com.minidaw.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

@Composable
fun BpmDialog(ui: UiState, onDismiss: () -> Unit) {
    var txt by remember { mutableStateOf(String.format("%.2f", ui.bpm)) }
    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.background(Pal.panel, RoundedCornerShape(6.dp)).border(1.dp, Pal.line, RoundedCornerShape(6.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("TEMPO (BPM)", color = Pal.orange, fontSize = 13.sp)
            OutlinedTextField(value = txt, onValueChange = { txt = it }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Pal.text, unfocusedTextColor = Pal.text))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (v in listOf(90, 120, 140, 175)) Btn("$v", false, Modifier.weight(1f).height(26.dp)) { txt = "$v" }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Btn("Cancel", false, Modifier.weight(1f).height(30.dp)) { onDismiss() }
                Btn("OK", true, Modifier.weight(1f).height(30.dp), Pal.orange) { txt.replace(',', '.').toFloatOrNull()?.let { ui.setBpm(it) }; onDismiss() }
            }
        }
    }
}

@Composable
fun RenameDialog(ui: UiState, onDismiss: () -> Unit) {
    val t = ui.selectedTrack ?: run { onDismiss(); return }
    var txt by remember { mutableStateOf(t.name) }
    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.background(Pal.panel, RoundedCornerShape(6.dp)).border(1.dp, Pal.line, RoundedCornerShape(6.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("RENAME TRACK", color = Pal.orange, fontSize = 13.sp)
            OutlinedTextField(value = txt, onValueChange = { txt = it }, singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Pal.text, unfocusedTextColor = Pal.text))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Btn("Cancel", false, Modifier.weight(1f).height(30.dp)) { onDismiss() }
                Btn("OK", true, Modifier.weight(1f).height(30.dp), Pal.orange) { if (txt.isNotBlank()) t.name = txt.trim(); onDismiss() }
            }
        }
    }
}
@Composable
fun ExportDialog(ui: UiState, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("TreeDAW_export") }
    var source by remember { mutableIntStateOf(0) }
    var trkIdx by remember { mutableIntStateOf(ui.tracks.indexOfFirst { it.id == ui.selTrack }.coerceAtLeast(0)) }
    var mode by remember { mutableIntStateOf(0) }
    var sceneIdx by remember { mutableIntStateOf(ui.selScene.coerceAtLeast(0)) }
    var bars by remember { mutableIntStateOf(8) }
    var tail by remember { mutableFloatStateOf(2f) }
    var bits by remember { mutableIntStateOf(1) }
    var pre by remember { mutableStateOf(false) }
    var ign by remember { mutableStateOf(false) }
    var dither by remember { mutableStateOf(true) }
    var norm by remember { mutableStateOf(false) }
    var running by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = { if (!running) onDismiss() }) {
        Column(Modifier.background(Pal.panel, RoundedCornerShape(6.dp)).border(1.dp, Pal.line, RoundedCornerShape(6.dp)).padding(12.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("EXPORT WAV (48 kHz STEREO)", color = Pal.orange, fontSize = 13.sp)
            OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, label = { Text("File name", fontSize = 10.sp) },
                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Pal.text, unfocusedTextColor = Pal.text))
            Chooser(listOf("Master", "Selected track / group"), source, { source = it })
            if (source == 1 && ui.tracks.isNotEmpty()) Chooser(ui.tracks.map { it.name }, trkIdx.coerceIn(0, ui.tracks.lastIndex), { trkIdx = it })
            Chooser(listOf("From current position", "From scene", "Arrangement"), mode, { mode = it })
            if (mode == 1) Chooser((1..ui.sceneCount).map { "Scene $it" }, sceneIdx.coerceIn(0, ui.sceneCount - 1), { sceneIdx = it })
            if (mode == 2) {
                val end = ui.arr.places.maxOfOrNull { it.start + it.len } ?: 16f
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Btn("All (${(end / 4f).toInt()} bars)", true, Modifier.weight(1f).height(24.dp)) { bars = (end / 4f).toInt().coerceAtLeast(1) }
                    Btn("From playhead", false, Modifier.weight(1f).height(24.dp)) {
                        val s = ui.snap; Native.setArrExportStart(s.toDouble()); bars = ((end - s) / 4f).toInt().coerceAtLeast(1)
                    }
                }
            } else Native.setArrExportStart(0.0)
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Length", color = Pal.dim, fontSize = 10.sp, modifier = Modifier.width(44.dp))
                for (b in intArrayOf(1, 2, 4, 8, 16, 32, 64)) Btn("$b", bars == b, Modifier.weight(1f).height(24.dp)) { bars = b }
            }
            ParamRow("Tail", tail / 8f, String.format("%.1f s", tail), { tail = (it * 8f * 2).roundToInt() / 2f }, Pal.orange)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Btn("16 bit", bits == 0, Modifier.weight(1f).height(24.dp)) { bits = 0 }
                Btn("24 bit", bits == 1, Modifier.weight(1f).height(24.dp)) { bits = 1 }
                Btn("32f", bits == 2, Modifier.weight(1f).height(24.dp)) { bits = 2 }
            }
            if (source == 1) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Btn("Pre-fader", pre, Modifier.weight(1f).height(24.dp)) { pre = !pre }
                Btn("Ignore mute", ign, Modifier.weight(1f).height(24.dp)) { ign = !ign }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (bits == 0) Btn("TPDF Dither", dither, Modifier.weight(1f).height(24.dp)) { dither = !dither }
                Btn("Normalize", norm, Modifier.weight(1f).height(24.dp)) { norm = !norm }
            }
            if (running) {
                ui.tick
                Text("Rendering… ${(ui.progress * 100).toInt()}%", color = Pal.green, fontSize = 11.sp)
                Btn("Cancel", false, Modifier.fillMaxWidth().height(28.dp), Pal.red) { Native.cancelRender() }
            } else Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Btn("Close", false, Modifier.weight(1f).height(30.dp)) { onDismiss() }
                Btn("Export to Music/MiniDAW", true, Modifier.weight(2f).height(30.dp), Pal.green) {
                    running = true
                    val tid = if (source == 1 && ui.tracks.isNotEmpty()) ui.tracks[trkIdx.coerceIn(0, ui.tracks.lastIndex)].id else -1
                    val ss = when (mode) { 1 -> sceneIdx; 2 -> -2; else -> -1 }
                    ui.scope.launch {
                        val res = ui.exportFile(name, intArrayOf(16, 24, 32)[bits], source, tid, ss, bars * 4.0, tail.toDouble(), pre, ign, dither, norm)
                        running = false
                        ui.message = if (res > 0) "Saved to Music/MiniDAW/${name}.wav" else "Export cancelled or failed"
                        if (res > 0) onDismiss()
                    }
                }
            }
        }
    }
}

@Composable
fun SessionDialog(ui: UiState, save: Boolean, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("session_1") }
    var files by remember { mutableStateOf(listOf<File>()) }
    LaunchedEffect(Unit) { files = ui.sessionList() }
    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.background(Pal.panel, RoundedCornerShape(6.dp)).border(1.dp, Pal.line, RoundedCornerShape(6.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(if (save) "SAVE SESSION" else "OPEN SESSION", color = Pal.orange, fontSize = 13.sp)
            if (save) {
                OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Pal.text, unfocusedTextColor = Pal.text))
                Btn("Save", true, Modifier.fillMaxWidth().height(30.dp), Pal.green) { ui.saveSession(name); onDismiss() }
            }
            Column(Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                if (files.isEmpty()) Text("No saved sessions yet", color = Pal.dim, fontSize = 11.sp)
                for (f in files) Row(Modifier.fillMaxWidth().background(Pal.panel2, RoundedCornerShape(3.dp)).padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(f.nameWithoutExtension, color = Pal.text, fontSize = 12.sp, modifier = Modifier.weight(1f).clickable {
                        if (save) name = f.nameWithoutExtension else { ui.loadSession(f); onDismiss() }
                    })
                    Text("×", color = Pal.red, fontSize = 14.sp, modifier = Modifier.clickable { f.delete(); files = ui.sessionList() }.padding(horizontal = 6.dp))
                }
            }
            Btn("Close", false, Modifier.fillMaxWidth().height(28.dp)) { onDismiss() }
        }
    }
}
