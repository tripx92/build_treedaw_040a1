package com.minidaw.app

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val presets = listOf(
    "DnB Beat" to "s(\"bd ~ [~ bd] ~, ~ sn ~ sn, hh*8\").s(\"drums\")",
    "F Minor Reese" to "note(\"f1 ~ ab1 f1, f1 [c2 db2] eb2 f1\").s(\"sawtooth\").lpf(sine.range(180, 1400).slow(2))",
    "Arp F Min" to "note(\"f3 ab3 c4 eb4 f4 eb4 c4 ab3\").s(\"fm\").fast(2)",
    "Euclid 5/8" to "note(\"f2(5,8) c3(3,8)\").s(\"pluck\").every(4, \"rev\")",
    "Dark Chords" to "note(\"<f2 db2 ab1 eb2>\").s(\"wavetable\").lpf(900)")

private data class Span(val s: Int, val e: Int, val start: Float, val end: Float)

@Composable
fun CodeView(ui: UiState) {
    val t = ui.selectedTrack; val s = ui.selScene
    Column(Modifier.fillMaxSize().background(Pal.bg).padding(6.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        if (t == null || s < 0 || s >= ui.sceneCount) { Text("Select a clip in SESSION", color = Pal.dim, fontSize = 12.sp); return@Column }
        if (!t.isInst) { Text("Select a MIDI track in SESSION (tap +MIDI)", color = Pal.dim, fontSize = 12.sp); return@Column }
        val clip = t.clips[s]
        var code by remember(t.id, s) { mutableStateOf(clip.code.ifEmpty { presets[0].second }) }
        var err by remember(t.id, s) { mutableStateOf("") }
        var spans by remember(t.id, s) { mutableStateOf(emptyList<Span>()) }
        var lenBeats by remember(t.id, s) { mutableFloatStateOf(4f) }

        fun apply(run: Boolean) {
            clip.code = code
            val meta = FloatArray(16); val raw = FloatArray(512 * 6)
            val msg = Native.evalStrudel(code, meta, raw)
            err = msg
            if (meta[0] < 0.5f) return
            lenBeats = meta[1]; val cnt = meta[12].toInt()
            val notes = FloatArray(cnt * 4); val sp = ArrayList<Span>(cnt)
            for (i in 0 until cnt) {
                notes[i * 4] = raw[i * 6]; notes[i * 4 + 1] = raw[i * 6 + 1]; notes[i * 4 + 2] = raw[i * 6 + 2]; notes[i * 4 + 3] = raw[i * 6 + 3]
                sp.add(Span(raw[i * 6 + 4].toInt(), raw[i * 6 + 5].toInt(), raw[i * 6], raw[i * 6] + raw[i * 6 + 1]))
            }
            spans = sp
            if (clip.name.isEmpty()) clip.name = "Strudel ${s + 1}"
            Native.setClipNotes(t.id, s, notes, cnt, lenBeats)
            ui.setClip(t, s, Native.C_LEGATO, 2f)
            val voice = meta[2].toInt()
            if (voice >= 0 && t.instType != voice) ui.setInstType(t, voice)
            ui.scope.launch {
                if (voice >= 0) delay(50)
                if (voice == 0) ui.setInst(t, 0, meta / 13.99f + 0.01f)
                ui.setInst(t, 15, (meta * 0.7f).coerceIn(0f, 1f))
                if (meta > 0f) { ui.setTrack(t, Native.T_STRIP, 1f); ui.setTrack(t, Native.T_CUT, (kotlin.math.ln(meta / 20f) / kotlin.math.ln(1000f)).toFloat().coerceIn(0f, 1f)) }
                else if (meta > 0f) { ui.setTrack(t, Native.T_STRIP, 2f); ui.setTrack(t, Native.T_CUT, (kotlin.math.ln(meta / 20f) / kotlin.math.ln(1000f)).toFloat().coerceIn(0f, 1f)) }
                if (meta > 0.5f) {
                    val div = floatArrayOf(16f, 8f, 4f, 2f, 1f, 0.5f, 0.25f, 0.125f)
                    val target = meta * 4f
                    val di = div.indices.minByOrNull { kotlin.math.abs(div[it] - target) } ?: 4
                    ui.setTrack(t, Native.T_STRIP, 1f); ui.setTrack(t, Native.T_CUT, 0.1f)
                    ui.setMod(t, 0, 0, 1f); ui.setMod(t, 0, 1, (di + 0.5f) / 8f); ui.setMod(t, 0, 2, meta); ui.setMod(t, 0, 3, 1f)
                    val amt = ((kotlin.math.ln(meta.coerceAtLeast(25f) / 20f) / kotlin.math.ln(1000f)) - 0.1f).toFloat().coerceIn(0.05f, 0.9f)
                    ui.setRoute(t, 0, 0, 5, 0, 0, amt)
                }
            }
            if (run && t.playing != s) ui.press(t, s)
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("${t.name} › slot ${s + 1}", color = Pal.orange, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Btn("EVAL", false, Modifier.width(50.dp).height(26.dp)) { apply(false) }
            Btn("▶ RUN", t.playing == s, Modifier.width(62.dp).height(26.dp), Pal.green) { apply(true) }
            Btn("■", false, Modifier.width(28.dp).height(26.dp)) { ui.stopTrack(t) }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            for ((name, src) in presets) Btn(name, false, Modifier.width(74.dp).height(22.dp)) { code = src; apply(false) }
        }
        ui.tick
        val cb = if (t.playing == s) (ui.snap[Native.SNAP_HDR + t.id * Native.SNAP_TRK + 4] * lenBeats) else -1f
        val hl = spans.filter { cb >= 0f && cb >= it.start && cb < it.end }
        val vt = remember(hl) {
            VisualTransformation { text ->
                TransformedText(buildAnnotatedString {
                    append(text)
                    for (sp in hl) if (sp.s >= 0 && sp.e <= text.length && sp.s < sp.e) addStyle(SpanStyle(color = Color.Black, background = Pal.orange), sp.s, sp.e)
                }, OffsetMapping.Identity)
            }
        }
        Box(Modifier.fillMaxWidth().height(110.dp).background(Pal.panel, RoundedCornerShape(3.dp)).padding(8.dp)) {
            BasicTextField(value = code, onValueChange = { code = it }, textStyle = TextStyle(color = Pal.text, fontSize = 13.sp, fontFamily = FontFamily.Monospace),
                cursorBrush = SolidColor(Pal.orange), visualTransformation = vt, modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()))
        }
        Text(if (err.isEmpty()) "notes: ${spans.size} · ${lenBeats / 4f} bars" else err, color = if (err.isEmpty()) Pal.green else Pal.red, fontSize = 11.sp)
        PianoRoll(ui, t, s, true, Modifier.weight(1f).fillMaxWidth())
    }
}
