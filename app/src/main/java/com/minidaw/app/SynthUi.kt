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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.*

@Composable
fun SynthView(ui: UiState) {
    val t = ui.selectedTrack
    var sub by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize().background(Pal.bg).padding(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (t == null) { Text("Select a track in SESSION", color = Pal.dim, fontSize = 12.sp); return@Column }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(t.name, color = t.colorC, fontSize = 12.sp)
            if (t.isInst) Chooser(Names.inst, t.instType.coerceIn(0, Names.inst.lastIndex), { ui.setInstType(t, it) }, Modifier.width(120.dp))
            Spacer(Modifier.weight(1f))
            val tabs = if (t.isInst) listOf("Inst", "Notes", "FX", "Mod") else listOf("FX", "Mod")
            val cur = sub.coerceIn(0, tabs.lastIndex)
            tabs.forEachIndexed { idx, lb ->
                Btn(lb, cur == idx, Modifier.width(50.dp).height(22.dp), Pal.orange) { sub = idx }
            }
        }
        val tab = if (t.isInst) sub else sub + 2
        when (tab) {
            0 -> InstrumentPage(ui, t)
            1 -> NotesPage(ui, t)
            2 -> FxPage(ui, t)
            else -> ModPage(ui, t)
        }
    }
}

@Composable
private fun InstrumentPage(ui: UiState, t: TrackUi) {
    val type = t.instType
    if (type < 0) { Text("No instrument", color = Pal.dim, fontSize = 11.sp); return }
    val names = Names.instParams[type]
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (type in 0..2) {
            AbletonWavetableModule(ui, t, type)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            if (type == 5) {
                Btn("Load sample into Sampler…", false, Modifier.fillMaxWidth().height(26.dp), Pal.orange) { ui.requestLoad(t, -2) }
            }
            names.forEachIndexed { i, nm ->
                if (type in 0..2 && i in listOf(0, 1, 7, 8, 10, 11, 12, 13)) return@forEachIndexed
                val v = t.instParam(i)
                when {
                    type <= 2 && (i == 0 || i == 1) -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(nm, color = Pal.dim, fontSize = 10.sp, modifier = Modifier.width(68.dp))
                        Chooser(Names.waves, (v * 13.99f).toInt(), { ui.setInst(t, i, it / 13.99f + 0.01f) }, Modifier.weight(1f))
                    }
                    type == 3 && i == 0 -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Algorithm", color = Pal.dim, fontSize = 10.sp, modifier = Modifier.width(68.dp))
                        Chooser(listOf("1: 2→1", "2: 2→1 + 3", "3: 4→3→2→1", "4: 2→1 + 4→3", "5: 4→(1,2,3)", "6: 1+2+3+4"), (v * 5.99f).toInt(), { ui.setInst(t, 0, it / 5.99f + 0.01f) }, Modifier.weight(1f))
                    }
                    type == 5 && i == 1 -> Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Loop", color = Pal.dim, fontSize = 10.sp, modifier = Modifier.width(68.dp))
                        Btn(if (v > 0.5f) "On" else "Off", v > 0.5f, Modifier.width(56.dp).height(22.dp)) { ui.setInst(t, 1, if (v > 0.5f) 0f else 1f) }
                    }
                    else -> {
                        val txt = when {
                            i == 7 && type <= 2 || i == 3 && type == 5 -> cutHz(v)
                            i == 3 && type <= 2 -> String.format("%+.0f ct", (v - 0.5f) * 100f)
                            i == 5 && type <= 2 -> "${1 + (v * 4.99f).toInt()}x"
                            else -> "${(v * 100).roundToInt()}%"
                        }
                        ParamRow(nm, v, txt, { ui.setInst(t, i, it) }, t.colorC)
                    }
                }
            }
        }
        if (type == 4) DrumPads(t) else ScaleKeyboardAndChords(t)
    }
}

@Composable
private fun AbletonWavetableModule(ui: UiState, t: TrackUi, type: Int) {
    val w1 = (t.instParam(0) * 13.99f).toInt()
    val w2 = (t.instParam(1) * 13.99f).toInt()
    val pos = t.instParam(14)
    val cut = t.instParam(7)
    val res = t.instParam(8)
    val atk = t.instParam(10)
    val dec = t.instParam(11)
    val sus = t.instParam(12)
    val rel = t.instParam(13)

    Row(
        Modifier.fillMaxWidth().height(92.dp).background(Pal.panel, RoundedCornerShape(4.dp)).border(1.dp, Pal.line, RoundedCornerShape(4.dp)).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Column(Modifier.weight(1.2f).fillMaxHeight().background(Pal.field, RoundedCornerShape(3.dp)).padding(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (type == 2) "WAVETABLE OSC" else "OSC 1 / 2", color = Pal.cyan, fontSize = 8.sp, modifier = Modifier.weight(1f))
                Text(Names.waves.getOrElse(w1) { "Saw" }, color = Pal.orange, fontSize = 8.sp, modifier = Modifier.clickable {
                    ui.setInst(t, 0, ((w1 + 1) % Names.waves.size) / 13.99f + 0.01f)
                })
            }
            Canvas(Modifier.weight(1f).fillMaxWidth()) {
                val mid = size.height / 2f
                val path = Path()
                for (i in 0..48) {
                    val x = i / 48f * size.width
                    val ph = i / 48f
                    val y1 = sin(2.0 * PI * ph + pos * PI).toFloat()
                    val y2 = (2f * ph - 1f) * (1f - pos) + sin(6.0 * PI * ph).toFloat() * pos
                    val y = mid - (y1 * 0.5f + y2 * 0.5f) * mid * 0.85f
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, Pal.cyan, style = Stroke(1.8f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Pos", color = Pal.dim, fontSize = 8.sp)
                HSlider(pos, { ui.setInst(t, 14, it) }, Modifier.weight(1f).height(10.dp), Pal.cyan)
                Text("W2", color = Pal.dim, fontSize = 8.sp, modifier = Modifier.clickable {
                    ui.setInst(t, 1, ((w2 + 1) % Names.waves.size) / 13.99f + 0.01f)
                })
            }
        }

        Column(Modifier.weight(1.1f).fillMaxHeight().background(Pal.field, RoundedCornerShape(3.dp)).padding(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("FILTER LP24", color = Pal.orange, fontSize = 8.sp, modifier = Modifier.weight(1f))
                Text(cutHz(cut), color = Pal.text, fontSize = 8.sp)
            }
            Canvas(Modifier.weight(1f).fillMaxWidth()) {
                val path = Path()
                val cx = cut.coerceIn(0.05f, 0.95f) * size.width
                val peakY = size.height * (0.65f - res * 0.55f)
                path.moveTo(0f, size.height * 0.65f)
                path.lineTo((cx - 18f).coerceAtLeast(0f), size.height * 0.65f)
                path.quadraticTo(cx, peakY, (cx + 14f).coerceAtMost(size.width), size.height * 0.85f)
                path.lineTo(size.width, size.height)
                drawPath(path, Pal.orange, style = Stroke(1.8f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                HSlider(cut, { ui.setInst(t, 7, it) }, Modifier.weight(1f).height(10.dp), Pal.orange)
                HSlider(res, { ui.setInst(t, 8, it) }, Modifier.weight(0.7f).height(10.dp), Pal.yellow)
            }
        }

        Column(Modifier.weight(1.1f).fillMaxHeight().background(Pal.field, RoundedCornerShape(3.dp)).padding(4.dp)) {
            Text("AMP ENV (ADSR)", color = Pal.green, fontSize = 8.sp)
            Canvas(Modifier.weight(1f).fillMaxWidth()) {
                val w = size.width; val h = size.height
                val ax = atk * w * 0.25f
                val dx = ax + dec * w * 0.25f
                val sx = w * 0.72f
                val rx = sx + rel * w * 0.28f
                val sy = h * (1f - sus * 0.85f)
                val path = Path()
                path.moveTo(0f, h)
                path.lineTo(ax, h * 0.1f)
                path.lineTo(dx, sy)
                path.lineTo(sx, sy)
                path.lineTo(rx.coerceAtMost(w), h)
                drawPath(path, Pal.green, style = Stroke(1.8f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                HSlider(atk, { ui.setInst(t, 10, it) }, Modifier.weight(1f).height(10.dp), Pal.green)
                HSlider(dec, { ui.setInst(t, 11, it) }, Modifier.weight(1f).height(10.dp), Pal.green)
                HSlider(sus, { ui.setInst(t, 12, it) }, Modifier.weight(1f).height(10.dp), Pal.green)
                HSlider(rel, { ui.setInst(t, 13, it) }, Modifier.weight(1f).height(10.dp), Pal.green)
            }
        }
    }
}
@Composable
private fun DrumPads(t: TrackUi) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        for (row in 3 downTo 0) {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                for (col in 0..3) {
                    val pad = row * 4 + col
                    val note = 36 + pad
                    Box(Modifier.weight(1f).height(26.dp).clip(RoundedCornerShape(2.dp)).background(Pal.panel2)
                        .border(1.dp, t.colorC.copy(alpha = 0.6f), RoundedCornerShape(2.dp))
                        .pointerInput(t.id, pad) {
                            detectTapGestures(onPress = {
                                Native.c(Native.OP_NOTE_ON, t.id, note, 115)
                                tryAwaitRelease()
                                Native.c(Native.OP_NOTE_OFF, t.id, note)
                            })
                        }, contentAlignment = Alignment.Center) {
                        Text(Names.pads[pad], color = Pal.text, fontSize = 9.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun ScaleKeyboardAndChords(t: TrackUi) {
    var oct by remember { mutableIntStateOf(3) }
    var chordMode by remember { mutableStateOf(true) }
    var useSeventh by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Btn("Oct−", false, Modifier.width(36.dp).height(20.dp)) { oct = max(1, oct - 1) }
            Text("C$oct", color = Pal.text, fontSize = 10.sp)
            Btn("Oct+", false, Modifier.width(36.dp).height(20.dp)) { oct = min(6, oct + 1) }
            Btn("Chords", chordMode, Modifier.width(50.dp).height(20.dp), Pal.orange) { chordMode = !chordMode }
            if (chordMode) {
                Btn(if (useSeventh) "7th" else "Triad", useSeventh, Modifier.width(42.dp).height(20.dp), Pal.blue) { useSeventh = !useSeventh }
            }
            Text("${ScaleState.noteNames[ScaleState.root]} ${ScaleState.scales[ScaleState.scaleIdx].first}", color = Pal.dim, fontSize = 9.sp, modifier = Modifier.weight(1f))
        }

        if (chordMode) {
            val baseRoot = (oct + 1) * 12 + ScaleState.root
            val roman = listOf("I", "II", "III", "IV", "V", "VI", "VII")
            Row(Modifier.fillMaxWidth().height(28.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                for (deg in 0..6) {
                    val p0 = ScaleState.stepInScale(baseRoot, deg)
                    val p1 = ScaleState.stepInScale(baseRoot, deg + 2)
                    val p2 = ScaleState.stepInScale(baseRoot, deg + 4)
                    val p3 = ScaleState.stepInScale(baseRoot, deg + 6)
                    val chord = if (useSeventh) listOf(p0, p1, p2, p3) else listOf(p0, p1, p2)
                    Box(
                        Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(3.dp))
                            .background(if (deg == 0 || deg == 3 || deg == 4) Pal.panel2 else Pal.panel)
                            .border(1.dp, Pal.orange.copy(alpha = 0.7f), RoundedCornerShape(3.dp))
                            .pointerInput(t.id, oct, ScaleState.root, ScaleState.scaleIdx, useSeventh, deg) {
                                detectTapGestures(onPress = {
                                    chord.forEach { Native.c(Native.OP_NOTE_ON, t.id, it, 100) }
                                    tryAwaitRelease()
                                    chord.forEach { Native.c(Native.OP_NOTE_OFF, t.id, it) }
                                })
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("${roman[deg]}${if (useSeventh) "7" else ""}", color = Pal.text, fontSize = 10.sp)
                    }
                }
            }
        }

        val keys = (0 until 14).map { i ->
            val raw = (oct + 1) * 12 + i
            if (ScaleState.enabled) ScaleState.stepInScale((oct + 1) * 12 + ScaleState.root, i) else raw
        }
        val activeNotes = remember { mutableStateMapOf<Int, Int>() }
        Row(
            Modifier.fillMaxWidth().height(42.dp)
                .pointerInput(t.id, oct, ScaleState.root, ScaleState.scaleIdx, ScaleState.enabled) {
                    awaitPointerEventScope {
                        while (true) {
                            val ev = awaitPointerEvent()
                            val kw = size.width / keys.size
                            val nowDown = HashMap<Int, Int>()
                            for (ch in ev.changes) {
                                if (ch.pressed) {
                                    val idx = (ch.position.x / kw).toInt().coerceIn(0, keys.lastIndex)
                                    nowDown[ch.id.value.toInt()] = keys[idx]
                                }
                                ch.consume()
                            }
                            for ((pid, note) in activeNotes.toMap()) {
                                if (nowDown[pid] != note) {
                                    Native.c(Native.OP_NOTE_OFF, t.id, note)
                                    activeNotes.remove(pid)
                                }
                            }
                            for ((pid, note) in nowDown) {
                                if (activeNotes[pid] != note) {
                                    Native.c(Native.OP_NOTE_ON, t.id, note, 110)
                                    activeNotes[pid] = note
                                }
                            }
                        }
                    }
                },
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            keys.forEachIndexed { idx, p ->
                val isRoot = ((p - ScaleState.root) % 12 + 12) % 12 == 0
                val isDown = activeNotes.containsValue(p)
                val bg = when {
                    isDown -> Pal.orange
                    isRoot -> Pal.panel2
                    else -> Color(0xFFD8D8DC)
                }
                val fg = if (isDown || isRoot) Pal.text else Color.Black
                Box(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(bg)
                        .border(1.dp, if (isRoot) Pal.orange else Pal.line, RoundedCornerShape(2.dp)),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Text("${ScaleState.noteNames[p % 12]}${p / 12 - 1}", color = fg, fontSize = 8.sp, modifier = Modifier.padding(bottom = 2.dp))
                }
            }
        }
    }
}
@Composable
private fun NotesPage(ui: UiState, t: TrackUi) {
    val s = ui.selScene
    if (s < 0 || s >= ui.sceneCount) { Text("Select a slot in SESSION", color = Pal.dim, fontSize = 11.sp); return }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Slot ${s + 1}: ${t.clips[s].name.ifEmpty { "empty" }}", color = Pal.text, fontSize = 11.sp, modifier = Modifier.weight(1f))
            Btn("Rec MIDI", t.midiRec && t.playing == s, Modifier.width(66.dp).height(24.dp), Pal.red) {
                if (t.midiRec && t.playing == s) Native.c(Native.OP_MIDI_REC, t.id, 0)
                else ui.press(t, s)
            }
            Btn("Play", t.playing == s, Modifier.width(44.dp).height(24.dp), Pal.green) { Native.c(Native.OP_LAUNCH, t.id, s, 0) }
            Btn("Stop", false, Modifier.width(44.dp).height(24.dp)) { ui.stopTrack(t) }
        }
        PianoRoll(ui, t, s, false, Modifier.fillMaxWidth())
        if (t.instType == 4) DrumPads(t) else ScaleKeyboardAndChords(t)
    }
}

@Composable
private fun FxPage(ui: UiState, t: TrackUi) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        for (slot in 0..3) {
            val type = t.fxType(slot)
            val on = t.fxOn(slot)
            Column(Modifier.fillMaxWidth().background(Pal.panel, RoundedCornerShape(3.dp)).padding(5.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("FX ${slot + 1}", color = Pal.orange, fontSize = 10.sp)
                    Chooser(listOf("Empty") + Names.fx, if (type < 0) 0 else type + 1, { ui.setFxType(t, slot, it - 1) }, Modifier.weight(1f))
                    if (type >= 0) Btn(if (on) "ON" else "BYP", on, Modifier.width(38.dp).height(22.dp), Pal.green) { ui.setFxBypass(t, slot, on) }
                }
                if (type >= 0) {
                    val ps = Names.fxParams[type]
                    ps.forEachIndexed { idx, nm ->
                        val v = t.fxParam(slot, idx)
                        val txt = if (type == 0 && idx == 0 || type == 15 && idx == 0) cutHz(v) else "${(v * 100).roundToInt()}%"
                        ParamRow(nm, v, txt, { ui.setFx(t, slot, idx, it) }, if (on) Pal.orange else Pal.dim)
                    }
                }
            }
        }
    }
}

@Composable
private fun ModPage(ui: UiState, t: TrackUi) {
    ui.tick
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        for (s in 0..3) {
            val m = t.modCfg(s)
            val ty = m[0].toInt()
            Column(Modifier.fillMaxWidth().background(Pal.panel, RoundedCornerShape(3.dp)).padding(5.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("MOD ${s + 1}", color = Pal.yellow, fontSize = 10.sp)
                    Chooser(Names.modTypes, ty, { ui.setMod(t, s, 0, it.toFloat()) }, Modifier.weight(1f))
                    if (s == 0) Text(String.format("%+.2f", t.modOut), color = Pal.green, fontSize = 10.sp)
                }
                if (ty == 1) {
                    Chooser(Names.modShapes, m.toInt(), { ui.setMod(t, s, 2, it.toFloat()) })
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Btn(if (m > 0.5f) "Sync" else "Hz", m > 0.5f, Modifier.width(46.dp).height(22.dp)) { ui.setMod(t, s, 3, if (m > 0.5f) 0f else 1f) }
                        HSlider(m, { ui.setMod(t, s, 1, it) }, Modifier.weight(1f).height(14.dp), Pal.yellow)
                    }
                } else if (ty == 2) {
                    ParamRow("Rate", m, "", { ui.setMod(t, s, 1, it) }, Pal.yellow)
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        for (k in 0..7) {
                            val st = (m[5 + k] + 1f) / 2f
                            VSlider(st, { ui.setMod(t, s, 10 + k, it * 2f - 1f) }, Modifier.weight(1f).height(46.dp), Pal.yellow)
                        }
                    }
                } else if (ty == 4) {
                    ParamRow("Macro", m, "${(m * 100).roundToInt()}%", { ui.setMod(t, s, 4, it) }, Pal.yellow)
                }
            }
        }
        Text("MODULATION MATRIX", color = Pal.orange, fontSize = 10.sp)
        for (r in 0..7) {
            val ro = t.routeCfg(r)
            val src = ro[0].toInt(); val tgt = ro[1].toInt(); val sl = ro[2].toInt(); val pr = ro[3].toInt(); val amt = ro[4]
            Column(Modifier.fillMaxWidth().background(Pal.panel2, RoundedCornerShape(3.dp)).padding(4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Chooser(listOf("M1", "M2", "M3", "M4"), src, { ui.setRoute(t, r, it, tgt, sl, pr, amt) }, Modifier.width(48.dp))
                    Chooser(Names.modTargets, tgt, { ui.setRoute(t, r, src, it, sl, pr, amt) }, Modifier.weight(1f))
                    if (tgt != 0) Btn("×", false, Modifier.width(24.dp).height(22.dp), Pal.red) { ui.clearRoute(t, r) }
                }
                if (tgt == 6) Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    Chooser(listOf("FX1", "FX2", "FX3", "FX4"), sl, { ui.setRoute(t, r, src, tgt, it, pr, amt) }, Modifier.width(56.dp))
                    Chooser((1..8).map { "P$it" }, pr, { ui.setRoute(t, r, src, tgt, sl, it, amt) }, Modifier.weight(1f))
                }
                if (tgt == 7) Chooser((1..16).map { "Inst P$it" }, pr, { ui.setRoute(t, r, src, tgt, sl, it, amt) })
                if (tgt != 0) ParamRow("Amt", (amt + 1f) / 2f, String.format("%+.0f%%", amt * 100f), { ui.setRoute(t, r, src, tgt, sl, pr, it * 2f - 1f) }, Pal.yellow, 0.5f)
            }
        }
    }
}
