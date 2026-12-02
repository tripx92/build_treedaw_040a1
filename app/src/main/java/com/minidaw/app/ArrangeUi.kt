package com.minidaw.app

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class Placement(val track: Int, val scene: Int, val start: Float, val len: Float)
data class AutoPt(val beat: Float, val value: Float)

class ArrState {
    var active by mutableStateOf(false)
    var recording by mutableStateOf(false)
    var bars by mutableIntStateOf(32)
    var snap by mutableFloatStateOf(1f)
    var zoom by mutableFloatStateOf(1f)
    var autoTrack by mutableIntStateOf(-1)
    var autoParam by mutableIntStateOf(0)
    val places = mutableStateListOf<Placement>()
    val lanes = mutableStateMapOf<Pair<Int, Int>, SnapshotStateList<AutoPt>>()
    var rev by mutableIntStateOf(0)
    val openRec = HashMap<Int, Pair<Int, Float>>()
}

private val AUTO_NAMES = listOf("Volume", "Pan", "Send A", "Send B", "Cutoff")

fun UiState.pushArrangement() {
    val pl = FloatArray(arr.places.size * 4)
    arr.places.forEachIndexed { i, p -> pl[i * 4] = p.track.toFloat(); pl[i * 4 + 1] = p.scene.toFloat(); pl[i * 4 + 2] = p.start; pl[i * 4 + 3] = p.len }
    val lf = ArrayList<Float>()
    for ((k, pts) in arr.lanes) if (pts.isNotEmpty()) {
        lf.add(k.first.toFloat()); lf.add(k.second.toFloat()); lf.add(pts.size.toFloat())
        for (p in pts) { lf.add(p.beat); lf.add(p.value) }
    }
    Native.setArrangement(pl, arr.places.size, lf.toFloatArray(), lf.size)
    arr.rev++
}

fun UiState.arrSetActive(on: Boolean) { arr.active = on; if (on) arr.recording = false; Native.c(Native.OP_ARR_ON, if (on) 1 else 0) }
fun UiState.arrSetRecord(on: Boolean) {
    arr.recording = on
    if (on) {
        arr.active = false; Native.c(Native.OP_ARR_REC, 1); arr.openRec.clear()
        val b = ui.beat
        for (t in tracks) if (!t.isGroup && t.playing >= 0) arr.openRec[t.id] = t.playing to b
        if (!playing) Native.c(Native.OP_PLAY)
    } else {
        val b = ui.beat
        for ((tid, pr) in arr.openRec) { val l = b - pr.second; if (l > 0.05f) arr.places.add(Placement(tid, pr.first, pr.second, l)) }
        arr.openRec.clear(); Native.c(Native.OP_ARR_REC, 0); pushArrangement()
    }
}
fun UiState.arrSeek(beat: Float) { Native.c(Native.OP_SEEK, f1 = max(0f, beat)) }

fun UiState.pollArrEvents() {
    val buf = FloatArray(192); val n = Native.pollArrEvents(buf)
    if (n <= 0) return
    var changed = false
    for (i in 0 until n) {
        val tid = buf[i * 3].toInt(); val slot = buf[i * 3 + 1].toInt(); val b = buf[i * 3 + 2]
        val prev = arr.openRec.remove(tid)
        if (prev != null) { val l = b - prev.second; if (l > 0.05f) { arr.places.add(Placement(tid, prev.first, prev.second, l)); changed = true } }
        if (slot >= 0) arr.openRec[tid] = slot to b
    }
    if (changed) pushArrangement()
}

fun UiState.arrRecordAuto(tid: Int, param: Int, raw: Float) {
    if (!arr.recording || param !in 0..4) return
    val v = if (param == 1) (raw + 1f) / 2f else raw
    val b = ui.beat; val list = arr.lanes.getOrPut(tid to param) { mutableStateListOf() }
    val i = list.indexOfFirst { abs(it.beat - b) < 0.06f }
    if (i >= 0) list[i] = AutoPt(b, v) else list.add(AutoPt(b, v))
    list.sortBy { it.beat }; pushArrangement()
}

fun UiState.captureArrToScene(beat: Float) {
    val dst = sceneCount; if (dst >= Native.MAX_SCENES) return
    for (p in arr.places) if (beat >= p.start && beat < p.start + p.len) Native.duplicateClip(p.track, p.scene, p.track, dst)
    Native.c(Native.OP_SCENE_BPM, dst, f1 = bpm)
    sceneCount = dst + 1; message = "Captured to scene ${dst + 1}"
}

private fun snapB(b: Float, s: Float) = if (s <= 0f) b else (b / s).roundToInt() * s
@Composable
fun ArrangeView(ui: UiState, modifier: Modifier = Modifier) {
    val vis = ui.visible()
    val totalBeats = ui.arr.bars * 4f
    val beatDp = 18.dp * ui.arr.zoom
    val dens = LocalDensity.current
    val beatPx = with(dens) { beatDp.toPx() }
    val rowPx = with(dens) { ROW_H.toPx() }
    val hs = rememberScrollState()
    var lastPos by remember { mutableFloatStateOf(0f) }

    Column(modifier.background(Pal.bg)) {
        Row(Modifier.fillMaxWidth().height(30.dp).background(Pal.panel).horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Btn("BACK TO SESSION", ui.arr.active, Modifier.width(104.dp).height(22.dp), Pal.orange) { ui.arrSetActive(!ui.arr.active) }
            Btn("REC", ui.arr.recording, Modifier.width(38.dp).height(22.dp), Pal.red) { ui.arrSetRecord(!ui.arr.recording) }
            Btn("|<", false, Modifier.width(26.dp).height(22.dp)) { ui.arrSeek(0f) }
            Chooser(listOf("Free", "1/4", "1", "4"), listOf(0f, 0.25f, 1f, 4f).indexOf(ui.arr.snap).coerceAtLeast(0), { ui.arr.snap = floatArrayOf(0f, 0.25f, 1f, 4f)[it] }, Modifier.width(54.dp))
            Chooser(listOf("16 b", "32 b", "64 b", "128 b"), listOf(16, 32, 64, 128).indexOf(ui.arr.bars).coerceAtLeast(1), { ui.arr.bars = intArrayOf(16, 32, 64, 128)[it] }, Modifier.width(58.dp))
            Btn("−", false, Modifier.width(24.dp).height(22.dp)) { ui.arr.zoom = max(0.35f, ui.arr.zoom / 1.4f) }
            Btn("+", false, Modifier.width(24.dp).height(22.dp)) { ui.arr.zoom = min(4f, ui.arr.zoom * 1.4f) }
            Btn("→Scene", false, Modifier.width(52.dp).height(22.dp), Pal.green) { ui.captureArrToScene(lastPos) }
            Btn("Clear", false, Modifier.width(42.dp).height(22.dp), Pal.red) { ui.arr.places.clear(); ui.arr.lanes.clear(); ui.pushArrangement() }
        }
        Row(Modifier.fillMaxWidth().height(18.dp)) {
            Spacer(Modifier.width(COL_W))
            Box(Modifier.weight(1f).fillMaxHeight().horizontalScroll(hs)) {
                Canvas(Modifier.width(beatDp * totalBeats).fillMaxHeight().pointerInput(beatPx) {
                    detectTapGestures(onTap = { o -> lastPos = snapB(o.x / beatPx, ui.arr.snap); ui.arrSeek(lastPos) })
                }) {
                    drawRect(Pal.panel2)
                    var b = 0f; var bar = 1
                    while (b < totalBeats) {
                        val x = b * beatPx
                        drawLine(Pal.line, Offset(x, 0f), Offset(x, size.height), 1f)
                        b += 4f; bar++
                    }
                    ui.tick; val ph = ui.beat * beatPx
                    drawLine(Pal.orange, Offset(ph, 0f), Offset(ph, size.height), 2f)
                }
            }
        }
        Row(Modifier.weight(1f).fillMaxWidth()) {
            Column(Modifier.width(COL_W).fillMaxHeight().verticalScroll(ui.arrVs)) {
                for (t in vis) {
                    val auto = ui.arr.autoTrack == t.id
                    Row(Modifier.fillMaxWidth().height(ROW_H).padding(bottom = 1.dp).background(if (ui.selTrack == t.id) Pal.panel2 else Pal.panel)
                        .clickable { ui.selTrack = t.id }.padding(horizontal = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(4.dp).fillMaxHeight().background(t.colorC))
                        Text(t.name, color = Pal.text, fontSize = 10.sp, maxLines = 1, modifier = Modifier.weight(1f).padding(start = 3.dp))
                        Btn("A", auto, Modifier.width(18.dp).height(18.dp), Pal.yellow) { ui.arr.autoTrack = if (auto) -1 else t.id }
                    }
                    if (auto) Box(Modifier.fillMaxWidth().height(54.dp).background(Pal.panel2).padding(2.dp), contentAlignment = Alignment.Center) {
                        Chooser(AUTO_NAMES, ui.arr.autoParam, { ui.arr.autoParam = it }, Modifier.fillMaxWidth())
                    }
                }
            }
            Box(Modifier.weight(1f).fillMaxHeight().horizontalScroll(hs).verticalScroll(ui.arrVs)) {
                val h = vis.sumOf { (if (ui.arr.autoTrack == it.id) ROW_H.value + 54f else ROW_H.value).toDouble() }.dp
                var dragIdx by remember { mutableIntStateOf(-1) }; var dragResize by remember { mutableStateOf(false) }; var dragOff by remember { mutableFloatStateOf(0f) }
                fun rowTrack(y: Float): Int {
                    var yy = 0f
                    for (t in vis) { val rh = rowPx + (if (ui.arr.autoTrack == t.id) with(dens) { 54.dp.toPx() } else 0f); if (y >= yy && y < yy + rh) return t.id; yy += rh }
                    return -1
                }
                fun hitPlace(x: Float, y: Float): Int {
                    val tid = rowTrack(y); if (tid < 0) return -1; val b = x / beatPx
                    return ui.arr.places.indexOfLast { it.track == tid && b >= it.start && b <= it.start + it.len }
                }
                Canvas(Modifier.width(beatDp * totalBeats).height(max(200f, h.value).dp)
                    .pointerInput(beatPx, ui.arr.snap, ui.selScene, ui.arr.rev) {
                        detectTapGestures(onTap = { o ->
                            val idx = hitPlace(o.x, o.y)
                            if (idx >= 0) return@detectTapGestures
                            val tid = rowTrack(o.y); val t = ui.track(tid) ?: return@detectTapGestures
                            if (t.isGroup) return@detectTapGestures
                            val sc = ui.selScene.coerceIn(0, ui.sceneCount - 1)
                            val cl = t.clips[sc]; if (cl.empty) { ui.message = "Select a non-empty clip slot in SESSION first"; return@detectTapGestures }
                            val st = snapB(o.x / beatPx, ui.arr.snap).coerceIn(0f, totalBeats - 0.25f)
                            ui.arr.places.add(Placement(tid, sc, st, max(0.25f, cl.lenBeats))); ui.pushArrangement()
                        }, onLongPress = { o -> val idx = hitPlace(o.x, o.y); if (idx >= 0) { ui.arr.places.removeAt(idx); ui.pushArrangement() } })
                    }
                    .pointerInput(beatPx, ui.arr.snap, ui.arr.rev) {
                        detectDragGestures(onDragStart = { o ->
                            dragIdx = hitPlace(o.x, o.y)
                            if (dragIdx >= 0) { val p = ui.arr.places[dragIdx]; val b = o.x / beatPx; dragResize = (p.start + p.len - b) * beatPx < 14f; dragOff = b - p.start }
                        }, onDragEnd = { dragIdx = -1; ui.pushArrangement() }) { ch, _ ->
                            ch.consume()
                            if (dragIdx in ui.arr.places.indices) {
                                val p = ui.arr.places[dragIdx]; val b = ch.position.x / beatPx
                                ui.arr.places[dragIdx] = if (dragResize) p.copy(len = max(0.25f, snapB(b - p.start, ui.arr.snap)))
                                    else p.copy(start = max(0f, snapB(b - dragOff, ui.arr.snap)))
                            }
                        }
                    }) {
                    ui.tick; ui.arr.rev
                    val laneH = with(dens) { 54.dp.toPx() }
                    val rowY = HashMap<Int, Float>()
                    var yy = 0f
                    for (t in vis) {
                        rowY[t.id] = yy
                        drawRect(Pal.panel.copy(alpha = 0.6f), Offset(0f, yy), Size(size.width, rowPx - 1f))
                        yy += rowPx
                        if (ui.arr.autoTrack == t.id) {
                            drawRect(Pal.panel2, Offset(0f, yy), Size(size.width, laneH - 1f))
                            val pts = ui.arr.lanes[t.id to ui.arr.autoParam]
                            if (pts != null && pts.isNotEmpty()) {
                                val path = Path(); val defY = yy + laneH * 0.5f
                                path.moveTo(0f, yy + laneH * (1f - pts[0].value))
                                for (pt in pts) path.lineTo(pt.beat * beatPx, yy + laneH * (1f - pt.value))
                                path.lineTo(size.width, yy + laneH * (1f - pts.last().value))
                                drawPath(path, Pal.yellow, style = Stroke(2f))
                                for (pt in pts) drawCircle(Pal.yellow, 4f, Offset(pt.beat * beatPx, yy + laneH * (1f - pt.value)))
                                if (pts.isEmpty()) drawLine(Pal.dim, Offset(0f, defY), Offset(size.width, defY), 1f)
                            }
                            yy += laneH
                        }
                    }
                    var b = 0f
                    while (b <= totalBeats) {
                        drawLine(if (b % 4f == 0f) Pal.line else Pal.line.copy(alpha = 0.25f), Offset(b * beatPx, 0f), Offset(b * beatPx, size.height), 1f)
                        b += 1f
                    }
                    for (p in ui.arr.places) {
                        val y = rowY[p.track] ?: continue; val t = ui.track(p.track) ?: continue
                        val x = p.start * beatPx; val w = max(4f, p.len * beatPx)
                        drawRect(t.colorC.copy(alpha = 0.85f), Offset(x, y + 1f), Size(w, rowPx - 3f))
                        drawRect(Color.White.copy(alpha = 0.5f), Offset(x, y + 1f), Size(w, rowPx - 3f), style = Stroke(1f))
                        drawRect(Color.White, Offset(x + w - 4f, y + 3f), Size(3f, rowPx - 7f))
                    }
                    val ph = ui.beat * beatPx
                    drawLine(Pal.orange, Offset(ph, 0f), Offset(ph, size.height), 2f)
                }
            }
        }
        val aid = ui.arr.autoTrack; val at = ui.track(aid)
        if (at != null) {
            Row(Modifier.fillMaxWidth().height(26.dp).background(Pal.panel2).padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("${at.name} · ${AUTO_NAMES[ui.arr.autoParam]}", color = Pal.yellow, fontSize = 10.sp)
                Btn("+ Point at playhead", false, Modifier.width(120.dp).height(20.dp), Pal.yellow) {
                    val c = at.cfg; val raw = floatArrayOf(c[3], (c[4] + 1f) / 2f, c[5], c[6], c[13])[ui.arr.autoParam]
                    val list = ui.arr.lanes.getOrPut(aid to ui.arr.autoParam) { mutableStateListOf() }
                    list.add(AutoPt(ui.snap, raw)); list.sortBy { it.beat }; ui.pushArrangement()
                }
                Btn("Clear lane", false, Modifier.width(74.dp).height(20.dp)) { ui.arr.lanes.remove(aid to ui.arr.autoParam); ui.pushArrangement() }
            }
        }
    }
}
