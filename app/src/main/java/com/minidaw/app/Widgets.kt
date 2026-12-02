package com.minidaw.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.max
import kotlin.math.min

fun Modifier.noRippleClick(onClick: () -> Unit): Modifier = composed {
    clickable(indication = null, interactionSource = remember { MutableInteractionSource() }, onClick = onClick)
}

@Composable
fun Btn(text: String, on: Boolean = false, modifier: Modifier = Modifier, accent: Color = Pal.orange, hint: String? = null, onClick: () -> Unit) {
    Box(modifier.clip(RoundedCornerShape(3.dp))
        .background(if (on) accent else Pal.panel2)
        .border(1.dp, if (on) accent else Pal.line, RoundedCornerShape(3.dp))
        .noRippleClick {
            if (Help.on && hint != null) Help.show(hint) else onClick()
        }
        .padding(horizontal = 4.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center) {
        Text(text, color = if (on) Color.Black else Pal.text, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun HSlider(value: Float, onChange: (Float) -> Unit, modifier: Modifier = Modifier, accent: Color = Pal.orange, defaultVal: Float = 0.5f, label: String? = null, fmt: ((Float) -> String)? = null) {
    var cur by remember { mutableFloatStateOf(value) }
    SideEffect { cur = value }
    var lastTap by remember { mutableLongStateOf(0L) }
    Canvas(modifier.pointerInput(Unit) {
        awaitPointerEventScope {
            var dragging = false
            while (true) {
                val ev = awaitPointerEvent()
                val ch = ev.changes.firstOrNull() ?: continue
                if (ch.pressed && !dragging) {
                    val now = android.os.SystemClock.elapsedRealtime()
                    if (now - lastTap < 270) { cur = defaultVal; onChange(defaultVal); lastTap = 0; ch.consume(); continue }
                    lastTap = now; dragging = true
                }
                if (dragging && ch.pressed) {
                    val v = (ch.position.x / max(1f, size.width.toFloat())).coerceIn(0f, 1f)
                    cur = v; onChange(v)
                    if (label != null) Help.knob("$label: ${fmt?.invoke(v) ?: "${(v * 100).toInt()}%"}")
                }
                if (!ch.pressed) dragging = false
                ch.consume()
            }
        }
    }) {
        val h = size.height; val w = size.width
        drawRect(Pal.field, Offset.Zero, Size(w, h))
        drawRect(accent, Offset.Zero, Size(w * cur.coerceIn(0f, 1f), h))
        drawRect(Pal.line, Offset.Zero, Size(w, h), style = androidx.compose.ui.graphics.drawscope.Stroke(1f))
    }
}

@Composable
fun VSlider(value: Float, onChange: (Float) -> Unit, modifier: Modifier = Modifier, accent: Color = Pal.orange, defaultVal: Float = 0.85f, label: String? = null, fmt: ((Float) -> String)? = null) {
    var cur by remember { mutableFloatStateOf(value) }
    SideEffect { cur = value }
    var lastTap by remember { mutableLongStateOf(0L) }
    Canvas(modifier.pointerInput(Unit) {
        awaitPointerEventScope {
            var dragging = false
            while (true) {
                val ev = awaitPointerEvent()
                val ch = ev.changes.firstOrNull() ?: continue
                if (ch.pressed && !dragging) {
                    val now = android.os.SystemClock.elapsedRealtime()
                    if (now - lastTap < 270) { cur = defaultVal; onChange(defaultVal); lastTap = 0; ch.consume(); continue }
                    lastTap = now; dragging = true
                }
                if (dragging && ch.pressed) {
                    val v = (1f - ch.position.y / max(1f, size.height.toFloat())).coerceIn(0f, 1f)
                    cur = v; onChange(v)
                    if (label != null) Help.knob("$label: ${fmt?.invoke(v) ?: "${(v * 100).toInt()}%"}")
                }
                if (!ch.pressed) dragging = false
                ch.consume()
            }
        }
    }) {
        val h = size.height; val w = size.width
        drawRect(Pal.field, Offset.Zero, Size(w, h))
        val fh = h * cur.coerceIn(0f, 1f)
        drawRect(accent, Offset(0f, h - fh), Size(w, fh))
        val unityY = h * (1f - 0.85f)
        drawLine(Pal.dim, Offset(0f, unityY), Offset(w, unityY), 1f)
        drawRect(Pal.line, Offset.Zero, Size(w, h), style = androidx.compose.ui.graphics.drawscope.Stroke(1f))
    }
}

@Composable
fun Meter(l: Float, r: Float, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width; val h = size.height; val bw = (w - 1f) / 2f
        fun bar(v: Float, x: Float) {
            drawRect(Pal.field, Offset(x, 0f), Size(bw, h))
            val lvl = min(1f, v).coerceAtLeast(0f)
            val bh = h * lvl
            val col = when { lvl > 0.96f -> Pal.red; lvl > 0.78f -> Pal.yellow; else -> Pal.green }
            drawRect(col, Offset(x, h - bh), Size(bw, bh))
        }
        bar(l, 0f); bar(r, bw + 1f)
    }
}

@Composable
fun Chooser(items: List<String>, index: Int, onPick: (Int) -> Unit, modifier: Modifier = Modifier, bg: Color = Pal.panel2, hint: String? = null) {
    var open by remember { mutableStateOf(false) }
    Box(modifier.clip(RoundedCornerShape(3.dp)).background(bg).border(1.dp, Pal.line, RoundedCornerShape(3.dp))
        .noRippleClick { if (Help.on && hint != null) Help.show(hint) else open = true }
        .padding(horizontal = 6.dp, vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(items.getOrElse(index) { "—" }, color = Pal.text, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(" ▾", color = Pal.dim, fontSize = 10.sp)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.background(Pal.panel2)) {
            items.forEachIndexed { idx, label ->
                DropdownMenuItem(text = { Text(label, color = if (idx == index) Pal.orange else Pal.text, fontSize = 12.sp) },
                    onClick = { open = false; onPick(idx) })
            }
        }
    }
}

@Composable
fun ParamRow(name: String, value: Float, text: String, onChange: (Float) -> Unit, accent: Color = Pal.orange, defaultVal: Float = 0.5f, bipolar: Boolean = false) {
    Row(Modifier.fillMaxWidth().height(26.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(name, color = Pal.dim, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(68.dp))
        Box(Modifier.weight(1f).height(14.dp)) {
            HSlider(value, onChange, Modifier.fillMaxSize(), accent, defaultVal, name) { text }
            if (bipolar) Canvas(Modifier.fillMaxSize()) {
                drawLine(Color.White.copy(alpha = 0.6f), Offset(size.width / 2f, 0f), Offset(size.width / 2f, size.height), 1f)
            }
        }
        Text(text, color = Pal.text, fontSize = 10.sp, maxLines = 1, modifier = Modifier.width(50.dp))
    }
}
