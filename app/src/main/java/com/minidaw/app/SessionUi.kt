package com.minidaw.app

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

val COL_W = 86.dp
val ROW_H = 38.dp
val SCENE_W = 64.dp

@Composable
fun SessionView(ui: UiState, isPortrait: Boolean = false, modifier: Modifier = Modifier) {
    val vis = ui.visible()
    val hs = rememberScrollState()
    val vs = ui.sessVs
    var ioOpen by remember { mutableStateOf(false) }

    val colW = if (isPortrait) 68.dp else COL_W
    val rowH = if (isPortrait) 44.dp else ROW_H
    val sceneW = if (isPortrait) 50.dp else SCENE_W

    Column(modifier.background(Pal.bg)) {
        Row(Modifier.fillMaxWidth().height(26.dp).background(Pal.panel).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Btn("+Audio", false, Modifier.width(48.dp).height(20.dp), Pal.orange) { ui.addTrack(0, -1) }
            Btn("+MIDI", false, Modifier.width(44.dp).height(20.dp), Pal.blue) { ui.addTrack(1, -1) }
            Btn("+Grp", false, Modifier.width(38.dp).height(20.dp), Pal.yellow) { ui.addTrack(2, -1) }
            Btn("I/O", ioOpen, Modifier.width(30.dp).height(20.dp)) { ioOpen = !ioOpen }
            Spacer(Modifier.weight(1f))
            Btn("+Scene", false, Modifier.width(48.dp).height(20.dp)) { if (ui.sceneCount < Native.MAX_SCENES) ui.sceneCount++ }
            Btn("Capt", false, Modifier.width(38.dp).height(20.dp), Pal.green) { ui.captureScene() }
            Btn("■ All", false, Modifier.width(42.dp).height(20.dp), Pal.red) { ui.stopAll() }
        }
        Row(Modifier.fillMaxWidth().background(Pal.panel2).padding(vertical = 2.dp)) {
            Row(Modifier.weight(1f).horizontalScroll(hs)) {
                for (t in vis) TrackHeader(ui, t, Modifier.width(colW).padding(end = 2.dp))
            }
            Box(Modifier.width(sceneW).height(24.dp).padding(end = 2.dp).background(Pal.panel), contentAlignment = Alignment.Center) {
                Text("SCENE", color = Pal.dim, fontSize = 9.sp)
            }
        }
        Row(Modifier.weight(1f).fillMaxWidth()) {
            Column(Modifier.weight(1f).fillMaxHeight().horizontalScroll(hs).verticalScroll(vs)) {
                for (s in 0 until ui.sceneCount) {
                    Row(Modifier.height(rowH).padding(bottom = 2.dp)) {
                        for (t in vis) ClipSlot(ui, t, s, Modifier.width(colW).fillMaxHeight().padding(end = 2.dp))
                    }
                }
            }
            Column(Modifier.width(sceneW).fillMaxHeight().verticalScroll(vs)) {
                for (s in 0 until ui.sceneCount) {
                    val sel = ui.selScene == s
                    Row(Modifier.fillMaxWidth().height(rowH).padding(bottom = 2.dp, end = 2.dp)
                        .background(if (sel) Pal.orange.copy(alpha = 0.25f) else Pal.panel, RoundedCornerShape(2.dp))
                        .border(1.dp, if (sel) Pal.orange else Pal.line, RoundedCornerShape(2.dp))
                        .clickable { ui.launchScene(s) }.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("▶ ${s + 1}", color = Pal.text, fontSize = 10.sp, modifier = Modifier.weight(1f))
                        val sb = if (s < 32) ui.project[20 + s] else 0f
                        if (sb > 20f) Text("${sb.toInt()}", color = Pal.yellow, fontSize = 8.sp)
                    }
                }
            }
        }
        if (ioOpen) IoStrip(ui)
        LiveMixerStrip(ui, vis, hs, colW, sceneW)
    }
}

@Composable
private fun TrackHeader(ui: UiState, t: TrackUi, modifier: Modifier) {
    val sel = ui.selTrack == t.id
    val d = ui.depth(t)
    Column(modifier.background(if (sel) Pal.panel else Pal.panel2, RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
        .border(1.dp, if (sel) Color.White else Pal.line, RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
        .pointerInput(t.id) { detectTapGestures(onTap = { ui.selTrack = t.id }, onLongPress = { ui.selTrack = t.id; ui.dialog = "rename" }) }) {
        Box(Modifier.fillMaxWidth().height(3.dp).background(t.colorC))
        Row(Modifier.fillMaxWidth().padding(start = (3 + d * 6).dp, end = 3.dp, top = 2.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            if (t.isGroup) Text(if (t.folded) "▸ " else "▾ ", color = Pal.text, fontSize = 11.sp, modifier = Modifier.clickable { t.folded = !t.folded })
            Text(t.name, color = Pal.text, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        }
    }
}
@Composable
private fun ClipSlot(ui: UiState, t: TrackUi, s: Int, modifier: Modifier) {
    ui.tick
    val clip = t.clips[s]
    val isPlay = t.playing == s
    val isQ = t.queued == s
    val isRec = t.recState == 2 && t.recSlot == s || (t.midiRec && isPlay)
    val sel = ui.selTrack == t.id && ui.selScene == s
    val blink = ((ui.beat * 4f).toInt() and 1) == 0

    val bg = when {
        isRec -> if (blink) Pal.red else Pal.red.copy(alpha = 0.45f)
        isPlay -> if (clip.empty) Pal.green.copy(alpha = 0.5f) else t.colorC
        isQ && blink -> Pal.green.copy(alpha = 0.55f)
        !clip.empty -> t.colorC.copy(alpha = 0.34f)
        else -> Pal.panel.copy(alpha = 0.75f)
    }

    Box(modifier.clip(RoundedCornerShape(2.dp)).background(bg)
        .border(if (sel) 1.5.dp else 0.5.dp, if (sel) Color.White else Pal.line, RoundedCornerShape(2.dp))
        .pointerInput(t.id, s, clip.type, t.arm) {
            detectTapGestures(
                onPress = {
                    val mode = clip.info[9].toInt()
                    ui.press(t, s)
                    tryAwaitRelease()
                    if (mode == 1) ui.release(t, s)
                },
                onLongPress = {
                    ui.selTrack = t.id; ui.selScene = s; ui.detailOpen = true
                    if (clip.empty && t.type == 0) ui.requestLoad(t, s)
                    else if (clip.empty && t.isInst) { Native.setClipNotes(t.id, s, FloatArray(0), 0, 8f); ui.detailTab = 1 }
                    else ui.detailTab = if (clip.type == 2) 1 else 0
                }
            )
        }) {
        if (isPlay && !clip.empty) {
            Box(Modifier.fillMaxWidth(t.progress.coerceIn(0f, 1f)).height(3.dp).align(Alignment.BottomStart).background(Pal.green))
        }
        Row(Modifier.fillMaxSize().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            val icon = when {
                isRec -> "●"; isPlay -> "▶"; isQ -> "◔"
                t.isGroup -> "▶"; !clip.empty -> "▸"; t.arm && t.type == 0 -> "●"; else -> "■"
            }
            val icCol = when {
                isRec || (t.arm && t.type == 0 && clip.empty) -> Pal.red
                isPlay || isQ -> Pal.green
                !clip.empty -> t.colorC
                else -> Pal.dim.copy(alpha = 0.5f)
            }
            Text(icon, color = icCol, fontSize = 9.sp, modifier = Modifier.padding(end = 3.dp))
            Text(if (t.isGroup) "Scene ${s + 1}" else clip.name, color = Pal.text, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun IoStrip(ui: UiState) {
    val t = ui.selectedTrack ?: return
    val c = t.cfg
    val groups = ui.tracks.filter { it.isGroup && it.id != t.id }
    Row(Modifier.fillMaxWidth().height(26.dp).background(Pal.panel2).horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("${t.name}:", color = t.colorC, fontSize = 10.sp)
        if (t.type == 0) Chooser(Names.monitor.map { "Mon $it" }, c[11].toInt(), { ui.setTrack(t, Native.T_MON, it.toFloat()) }, Modifier.width(72.dp))
        Chooser(listOf("→ Master") + groups.map { "→ ${it.name}" },
            if (t.parent < 0) 0 else groups.indexOfFirst { it.id == t.parent }.let { if (it < 0) 0 else it + 1 },
            { idx -> val p = if (idx == 0) -1 else groups[idx - 1].id; t.parent = p; Native.c(Native.OP_TRK_SET, t.id, Native.T_PARENT, f1 = p.toFloat()) }, Modifier.width(96.dp))
        Btn("Rename", false, Modifier.width(48.dp).height(20.dp)) { ui.dialog = "rename" }
        if (ui.tracks.size > 1) Btn("Delete", false, Modifier.width(44.dp).height(20.dp), Pal.red) { ui.deleteTrack(t) }
    }
}

@Composable
private fun LiveMixerStrip(ui: UiState, vis: List<TrackUi>, hs: ScrollState, colW: androidx.compose.ui.unit.Dp, sceneW: androidx.compose.ui.unit.Dp) {
    ui.tick
    Box(Modifier.fillMaxWidth().height(1.dp).background(Pal.line))
    Row(Modifier.fillMaxWidth().height(104.dp).background(Pal.panel)) {
        Row(Modifier.weight(1f).fillMaxHeight().horizontalScroll(hs).padding(vertical = 3.dp)) {
            for (t in vis) {
                val c = t.cfg
                Column(Modifier.width(colW).fillMaxHeight().padding(end = 2.dp)
                    .background(if (ui.selTrack == t.id) Pal.panel2 else Pal.bg, RoundedCornerShape(2.dp)).padding(3.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        Btn("■", false, Modifier.weight(1f).height(17.dp)) { ui.stopTrack(t) }
                        Btn("${t.id + 1}", c[7] > 0.5f, Modifier.weight(1f).height(17.dp), Pal.yellow) { ui.setTrack(t, Native.T_ACTIVE, if (c[7] > 0.5f) 0f else 1f) }
                        Btn("S", c[8] > 0.5f, Modifier.weight(1f).height(17.dp), Pal.blue) { ui.setTrack(t, Native.T_SOLO, if (c[8] > 0.5f) 0f else 1f) }
                        if (!t.isGroup) Btn("●", c[10] > 0.5f, Modifier.weight(1f).height(17.dp), Pal.red) { ui.toggleArm(t) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("A", color = Pal.dim, fontSize = 8.sp)
                        HSlider(c[5], { ui.setTrack(t, Native.T_SENDA, it) }, Modifier.weight(1f).height(10.dp), Pal.blue)
                        Text("B", color = Pal.dim, fontSize = 8.sp)
                        HSlider(c[6], { ui.setTrack(t, Native.T_SENDB, it) }, Modifier.weight(1f).height(10.dp), Pal.blue)
                    }
                    HSlider((c[4] + 1f) / 2f, { ui.setTrack(t, Native.T_PAN, it * 2f - 1f) }, Modifier.fillMaxWidth().height(10.dp), Pal.orange, 0.5f)
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        VSlider(c[3], { ui.setTrack(t, Native.T_VOL, it) }, Modifier.weight(1f).fillMaxHeight(), t.colorC, 0.85f)
                        val l = ui.snap[Native.SNAP_HDR + t.id * Native.SNAP_TRK]; val r = ui.snap[Native.SNAP_HDR + t.id * Native.SNAP_TRK + 1]
                        Meter(l, r, Modifier.width(8.dp).fillMaxHeight())
                    }
                }
            }
        }
        val p = ui.project
        Column(Modifier.width(sceneW).fillMaxHeight().background(Pal.panel2).padding(3.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("MST", color = Pal.green, fontSize = 9.sp)
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                VSlider(p[10], { ui.setMaster(0, it) }, Modifier.weight(1f).fillMaxHeight(), Pal.green, 0.85f)
                Meter(ui.masterL, ui.masterR, Modifier.width(9.dp).fillMaxHeight())
            }
            Text(faderDb(p[10]), color = Pal.dim, fontSize = 8.sp, maxLines = 1)
        }
    }
}
