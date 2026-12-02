package com.minidaw.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

@Composable
fun MixerView(ui: UiState) {
    val vis = ui.visible()
    Row(Modifier.fillMaxSize().background(Pal.bg)) {
        Row(Modifier.weight(1f).fillMaxHeight().horizontalScroll(rememberScrollState()).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (t in vis) TrackStrip(ui, t)
        }
        Column(Modifier.width(126.dp).fillMaxHeight().background(Pal.panel).verticalScroll(rememberScrollState()).padding(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("RETURN A • REVERB", color = Pal.orange, fontSize = 9.sp)
            ReturnBlock(ui, 0, listOf("Size", "Damp"))
            Text("RETURN B • DELAY", color = Pal.orange, fontSize = 9.sp)
            ReturnBlock(ui, 1, listOf("Time", "Feedback", "Tone"))
            Box(Modifier.fillMaxWidth().height(1.dp).background(Pal.line))
            Text("MASTER", color = Pal.green, fontSize = 10.sp)
            val p = ui.project
            Row(Modifier.height(90.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                VSlider(p, { ui.setMaster(0, it) }, Modifier.width(34.dp).fillMaxHeight(), Pal.green)
                Meter(ui.masterL, ui.masterR, Modifier.width(14.dp).fillMaxHeight())
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(faderDb(p), color = Pal.text, fontSize = 10.sp)
                    Btn("Lim", p > 0.5f, Modifier.fillMaxWidth().height(22.dp), Pal.orange) { ui.setMaster(3, if (p > 0.5f) 0f else 1f) }
                    Btn("EmptyStop", p > 0.5f, Modifier.fillMaxWidth().height(22.dp)) { ui.setMaster(5, if (p > 0.5f) 0f else 1f) }
                    Btn("RecQ", p > 0.5f, Modifier.fillMaxWidth().height(22.dp)) { ui.setMaster(6, if (p > 0.5f) 0f else 1f) }
                }
            }
            Text("Crossfader A ↔ B", color = Pal.dim, fontSize = 9.sp)
            HSlider(p, { ui.setMaster(1, it) }, Modifier.fillMaxWidth().height(14.dp), Pal.orange, 0.5f)
            Text("Ceiling ${String.format("%.1f", p)} dB", color = Pal.dim, fontSize = 9.sp)
            HSlider((p + 12f) / 12f, { ui.setMaster(2, -12f + it * 12f) }, Modifier.fillMaxWidth().height(14.dp), Pal.red)
            Text("Click ${(p * 100).roundToInt()}%", color = Pal.dim, fontSize = 9.sp)
            HSlider(p, { ui.setMaster(4, it) }, Modifier.fillMaxWidth().height(14.dp))
        }
    }
}

@Composable
private fun TrackStrip(ui: UiState, t: TrackUi) {
    val c = t.cfg
    val sel = ui.selTrack == t.id
    Column(Modifier.width(96.dp).fillMaxHeight().background(if (sel) Pal.panel2 else Pal.panel).padding(4.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(Modifier.fillMaxWidth().background(t.colorC).clickable { ui.selTrack = t.id }.padding(horizontal = 4.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(t.name, color = Color.White, fontSize = 10.sp, maxLines = 1, modifier = Modifier.weight(1f))
            if (t.isGroup) Text(if (t.folded) "▸" else "▾", color = Color.White, fontSize = 11.sp, modifier = Modifier.clickable { t.folded = !t.folded })
        }
        Chooser(Names.stripType, c.toInt(), { ui.setTrack(t, Native.T_STRIP, it.toFloat()) }, Modifier.fillMaxWidth())
        ParamRow("Cut", c, "", { ui.setTrack(t, Native.T_CUT, it) }, Pal.orange)
        ParamRow("Res", c, "", { ui.setTrack(t, Native.T_RES, it) })
        ParamRow("Drv", c, "", { ui.setTrack(t, Native.T_DRIVE, it) }, Pal.red)
        ParamRow("SndA", c, "", { ui.setTrack(t, Native.T_SENDA, it) }, Pal.blue)
        ParamRow("SndB", c, "", { ui.setTrack(t, Native.T_SENDB, it) }, Pal.blue)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Pan", color = Pal.dim, fontSize = 9.sp)
            HSlider((c + 1f) / 2f, { ui.setTrack(t, Native.T_PAN, it * 2f - 1f) }, Modifier.weight(1f).height(12.dp), Pal.orange, 0.5f)
        }
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            VSlider(c, { ui.setTrack(t, Native.T_VOL, it) }, Modifier.width(34.dp).fillMaxHeight(), t.colorC, 0.85f)
            val l = ui.snap[Native.SNAP_HDR + t.id * Native.SNAP_TRK]; val r = ui.snap[Native.SNAP_HDR + t.id * Native.SNAP_TRK + 1]
            Meter(l, r, Modifier.width(12.dp).fillMaxHeight())
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(faderDb(c), color = Pal.text, fontSize = 9.sp)
                Btn("M", c < 0.5f, Modifier.fillMaxWidth().height(22.dp), Pal.yellow) { ui.setTrack(t, Native.T_ACTIVE, if (c > 0.5f) 0f else 1f) }
                Btn("S", c > 0.5f, Modifier.fillMaxWidth().height(22.dp), Pal.blue) { ui.setTrack(t, Native.T_SOLO, if (c > 0.5f) 0f else 1f) }
                if (!t.isGroup) Btn("R", c > 0.5f, Modifier.fillMaxWidth().height(22.dp), Pal.red) { ui.toggleArm(t) }
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    listOf("A", "·", "B").forEachIndexed { idx, lb ->
                        Btn(lb, c.toInt() == idx, Modifier.weight(1f).height(20.dp), Pal.orange) { ui.setTrack(t, Native.T_XF, idx.toFloat()) }
                    }
                }
            }
        }
        if (t.type == 0) Chooser(Names.monitor, c.toInt(), { ui.setTrack(t, Native.T_MON, it.toFloat()) })
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            Btn("Ren", false, Modifier.weight(1f).height(20.dp)) { ui.selTrack = t.id; ui.dialog = "rename" }
            if (ui.tracks.size > 1) Btn("Del", false, Modifier.weight(1f).height(20.dp), Pal.red) { ui.deleteTrack(t) }
        }
    }
}

@Composable
private fun ReturnBlock(ui: UiState, r: Int, names: List<String>) {
    val p = ui.project
    val off = if (r == 0) 4 else 7
    ParamRow("Vol", p[2 + r], faderDb(p[2 + r]), { ui.setReturn(r, 0, it) }, Pal.orange, 0.85f)
    names.forEachIndexed { i, n -> ParamRow(n, p[off + i], "${(p[off + i] * 100).roundToInt()}%", { ui.setReturn(r, i + 1, it) }) }
}
