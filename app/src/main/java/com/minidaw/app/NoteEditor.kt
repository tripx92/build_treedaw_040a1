package com.minidaw.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class NoteItem(val start: Float, val len: Float, val pitch: Int, val vel: Int)

private val NOTE_NAMES = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
private val FLAT_NAMES = arrayOf("C", "D♭", "D", "E♭", "E", "F", "G♭", "G", "A♭", "A", "B♭", "B")
private val BLACK = booleanArrayOf(false, true, false, true, false, false, true, false, true, false, true, false)

@Composable
fun PianoRoll(ui: UiState, t: TrackUi, s: Int, readOnly: Boolean = false, modifier: Modifier = Modifier) {
    val isDrum = t.instType == 4
    val clip = t.clips[s]
    val notes = remember(t.id, s) { mutableStateListOf<NoteItem>() }
    var lenBeats by remember(t.id, s) { mutableFloatStateOf(max(1f, clip.lenBeats)) }
    var grid by remember { mutableFloatStateOf(0.25f) }
    var oct by remember { mutableIntStateOf(3) }
    var snapScale by remember { mutableStateOf(true) }
    val measurer = rememberTextMeasurer()

    fun reload() {
        val raw = FloatArray(512 * 4); val n = Native.getNotes(t.id, s, raw)
        notes.clear(); for (i in 0 until n) notes.add(NoteItem(raw[i * 4], raw[i * 4 + 1], raw[i * 4 + 2].toInt(), raw[i * 4 + 3].toInt()))
        lenBeats = max(1f, clip.lenBeats)
    }
    fun push() {
        val f = FloatArray(notes.size * 4)
        notes.forEachIndexed { i, n -> f[i * 4] = n.start; f[i * 4 + 1] = n.len; f[i * 4 + 2] = n.pitch.toFloat(); f[i * 4 + 3] = n.vel.toFloat() }
        Native.setClipNotes(t.id, s, f, notes.size, lenBeats)
        if (clip.name.isEmpty()) clip.name = "MIDI ${s + 1}"
    }
    LaunchedEffect(t.id, s, clip.type, clip.lenBeats) { reload() }
    ui.tick
    LaunchedEffect(ui.tick) { if (t.midiRec && t.playing == s) reload() }

    val base = if (isDrum) 36 else oct * 12
    val rows = if (isDrum) 16 else 24

    Column(modifier) {
        if (!readOnly) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("GRID", color = Pal.dim, fontSize = 9.sp)
            for (g in floatArrayOf(1f, 0.5f, 0.25f, 0.125f)) Btn("1/${(4 / g).toInt()}", grid == g, Modifier.width(34.dp).height(22.dp)) { grid = g }
            Text("BARS", color = Pal.dim, fontSize = 9.sp, modifier = Modifier.padding(start = 4.dp))
            for (b in intArrayOf(1, 2, 4, 8)) Btn("$b", abs(lenBeats - b * 4f) < 0.01f, Modifier.width(26.dp).height(22.dp)) { lenBeats = b * 4f; push() }
            if (!isDrum) {
                Btn("Oct−", false, Modifier.width(36.dp).height(22.dp)) { oct = max(1, oct - 1) }
                Text("C$oct", color = Pal.text, fontSize = 10.sp)
                Btn("Oct+", false, Modifier.width(36.dp).height(22.dp)) { oct = min(6, oct + 1) }
                Btn("InScale", snapScale && ScaleState.enabled, Modifier.width(50.dp).height(22.dp), Pal.orange) { snapScale = !snapScale }
            }
            Btn("Clear", false, Modifier.width(40.dp).height(22.dp), Pal.red) { notes.clear(); push() }
        }
        var dragIdx by remember { mutableIntStateOf(-1) }
        var dragResize by remember { mutableStateOf(false) }
        var dragOff by remember { mutableFloatStateOf(0f) }
        var dragOrigPitch by remember { mutableIntStateOf(60) }
        Canvas(Modifier.fillMaxWidth().height(if (readOnly) 120.dp else 185.dp).background(Pal.panel)
            .pointerInput(t.id, s, base, rows, grid, lenBeats, readOnly, snapScale, ScaleState.root, ScaleState.scaleIdx, ScaleState.enabled) {
                if (readOnly) return@pointerInput
                awaitPointerEventScope {
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull() ?: continue
                        val lw = 38f; val gw = size.width - lw; val rh = size.height / rows
                        val x = ch.position.x - lw; val y = ch.position.y
                        val row = (rows - 1 - floor(y / rh).toInt()).coerceIn(0, rows - 1)
                        val rawPitch = base + row
                        val pitch = if (!isDrum && snapScale && ScaleState.enabled) ScaleState.snapToScale(rawPitch) else rawPitch
                        val beat = (x / gw * lenBeats).coerceIn(0f, lenBeats - 0.05f)
                        if (ch.pressed && !ch.previousPressed) {
                            if (x < 0f) { Native.c(Native.OP_NOTE_ON, t.id, pitch, 110); dragIdx = -2; dragOrigPitch = pitch }
                            else {
                                val hit = notes.indexOfLast { it.pitch == rawPitch && beat >= it.start && beat <= it.start + it.len }
                                if (hit >= 0) {
                                    dragIdx = hit; val n = notes[hit]
                                    dragResize = beat >= n.start + n.len - max(grid * 0.6f, lenBeats * 0.03f)
                                    dragOff = beat - n.start
                                } else {
                                    val st = floor(beat / grid) * grid
                                    notes.add(NoteItem(st, grid, pitch, 105)); dragIdx = notes.lastIndex; dragResize = true; dragOff = 0f
                                    Native.c(Native.OP_NOTE_ON, t.id, pitch, 105); push()
                                }
                            }
                        } else if (ch.pressed && dragIdx >= 0) {
                            val n = notes[dragIdx]
                            if (dragResize) {
                                val nl = max(grid, ((beat - n.start) / grid).roundToInt() * grid)
                                notes[dragIdx] = n.copy(len = min(lenBeats - n.start, nl))
                            } else {
                                val ns = (floor((beat - dragOff) / grid) * grid).coerceIn(0f, lenBeats - n.len)
                                val np = if (!isDrum && snapScale && ScaleState.enabled) ScaleState.snapToScale(rawPitch) else rawPitch
                                notes[dragIdx] = n.copy(start = ns, pitch = np)
                            }
                        } else if (!ch.pressed && ch.previousPressed) {
                            if (dragIdx == -2) Native.c(Native.OP_NOTE_OFF, t.id, dragOrigPitch)
                            else if (dragIdx >= 0) { Native.c(Native.OP_ALL_OFF, t.id); push() }
                            dragIdx = -1
                        }
                        ch.consume()
                    }
                }
            }) {
            ui.tick
            val lw = 38f; val gw = size.width - lw; val rh = size.height / rows
            val useFlats = ScaleState.root in setOf(1, 3, 5, 8, 10)
            for (r in 0 until rows) {
                val p = base + r; val y = (rows - 1 - r) * rh
                val inSc = isDrum || ScaleState.isInScale(p)
                val bg = when {
                    isDrum -> if (r % 2 == 0) Pal.panel else Pal.panel2
                    !ScaleState.enabled -> if (BLACK[p % 12]) Pal.field else Pal.panel
                    inSc && ((p - ScaleState.root) % 12 + 12) % 12 == 0 -> Pal.orange.copy(alpha = 0.22f)
                    inSc -> if (BLACK[p % 12]) Pal.panel2 else Pal.panel
                    else -> Pal.field.copy(alpha = 0.72f)
                }
                drawRect(bg, Offset(lw, y), Size(gw, rh))
                drawRect(if (isDrum) Pal.panel2 else if (BLACK[p % 12]) Color.Black else Color(0xFFD8D8DC), Offset(0f, y), Size(lw - 1f, rh - 0.5f))
                if (rh >= 7f) {
                    val nm = if (isDrum) Names.pads[r] else "${if (useFlats) FLAT_NAMES[p % 12] else NOTE_NAMES[p % 12]}${p / 12 - 1}"
                    val col = if (isDrum) Pal.text else if (BLACK[p % 12]) (if (inSc) Pal.orange else Color.White) else Color.Black
                    val lay = measurer.measure(nm, TextStyle(color = col, fontSize = 8.sp))
                    drawText(lay, topLeft = Offset(3f, y + (rh - lay.size.height) / 2f))
                }
                drawLine(Pal.line, Offset(0f, y), Offset(size.width, y), 0.5f)
            }
            val steps = (lenBeats / grid).toInt()
            for (k in 0..steps) {
                val b = k * grid; val x = lw + b / lenBeats * gw
                val col = when { abs(b % 4f) < 1e-4f -> Pal.orange.copy(alpha = 0.6f); abs(b % 1f) < 1e-4f -> Pal.line; else -> Pal.line.copy(alpha = 0.35f) }
                drawLine(col, Offset(x, 0f), Offset(x, size.height), 1f)
            }
            for (n in notes) {
                val r = n.pitch - base; if (r !in 0 until rows) continue
                val x = lw + n.start / lenBeats * gw; val w = max(4f, n.len / lenBeats * gw); val y = (rows - 1 - r) * rh
                val inSc = isDrum || ScaleState.isInScale(n.pitch)
                drawRect(if (inSc) t.colorC else Pal.dim, Offset(x + 0.5f, y + 0.5f), Size(w - 1f, rh - 1f))
                drawRect(Color.White.copy(alpha = 0.4f), Offset(x + 0.5f, y + 0.5f), Size(w - 1f, rh - 1f), style = Stroke(1f))
            }
            val pr = if (t.playing == s) ui.snap[Native.SNAP_HDR + t.id * Native.SNAP_TRK + 4] else -1f
            if (pr >= 0f) drawLine(Pal.red, Offset(lw + pr * gw, 0f), Offset(lw + pr * gw, size.height), 2f)
        }
    }
}
