package com.minidaw.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.*

private val HUD_BG = Color(0xFF070C14)
private val HUD_FRAME = Color(0xFF0A101B)
private val HUD_LINE = Color(0xFF193244)
private val HUD_DIM = Color(0xFF6B8EA3)

@Composable
fun TelemetryDrawer(ui: UiState) {
    DisposableEffect(Unit) {
        Native.analyzerSetEnabled(true)
        onDispose { Native.analyzerSetEnabled(false) }
    }
    val l = remember { FloatArray(2048) }
    val r = remember { FloatArray(2048) }
    val stats = remember { FloatArray(4) }
    val fft = remember { FloatArray(96) }
    var corr by remember { mutableFloatStateOf(1f) }
    ui.tick
    Native.analyzerStats(stats)
    Native.analyzerScope(l, r, 2048)
    corr = computeFftAndCorr(l, r, fft)

    Row(
        Modifier.fillMaxWidth().height(152.dp).background(HUD_FRAME).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        HudBox("OSCILLOSCOPE", Modifier.weight(1.1f).fillMaxHeight()) {
            Canvas(Modifier.fillMaxSize()) {
                val mid = size.height / 2f
                drawLine(HUD_LINE, Offset(0f, mid), Offset(size.width, mid), 1f)
                var trig = 0
                for (i in 256 until 1024) if (l[i - 1] <= 0f && l[i] > 0f) { trig = i; break }
                val span = 768
                val pl = Path(); val pr = Path()
                for (i in 0 until span) {
                    val x = i.toFloat() / span * size.width
                    val yl = mid - l[trig + i].coerceIn(-1f, 1f) * mid * 0.9f
                    val yr = mid - r[trig + i].coerceIn(-1f, 1f) * mid * 0.9f
                    if (i == 0) { pl.moveTo(x, yl); pr.moveTo(x, yr) } else { pl.lineTo(x, yl); pr.lineTo(x, yr) }
                }
                drawPath(pr, Pal.orange.copy(alpha = 0.6f), style = Stroke(1.2f))
                drawPath(pl, Pal.cyan, style = Stroke(1.6f))
            }
        }

        HudBox("GONIOMETER", Modifier.width(126.dp).fillMaxHeight()) {
            Column(Modifier.fillMaxSize()) {
                Canvas(Modifier.weight(1f).fillMaxWidth()) {
                    val cx = size.width / 2f; val cy = size.height / 2f; val rad = min(cx, cy) * 0.92f
                    drawCircle(HUD_LINE, rad, Offset(cx, cy), style = Stroke(1f))
                    drawLine(HUD_LINE, Offset(cx - rad * 0.7f, cy - rad * 0.7f), Offset(cx + rad * 0.7f, cy + rad * 0.7f), 1f)
                    drawLine(HUD_LINE, Offset(cx - rad * 0.7f, cy + rad * 0.7f), Offset(cx + rad * 0.7f, cy - rad * 0.7f), 1f)
                    var i = 1536
                    while (i < 2048) {
                        val m = (l[i] + r[i]) * 0.707f
                        val s = (l[i] - r[i]) * 0.707f
                        val x = cx + s.coerceIn(-1f, 1f) * rad
                        val y = cy - m.coerceIn(-1f, 1f) * rad
                        drawCircle(Pal.cyan.copy(alpha = 0.55f), 1.5f, Offset(x, y))
                        i += 2
                    }
                }
                Row(Modifier.fillMaxWidth().height(12.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("-1", color = HUD_DIM, fontSize = 8.sp)
                    Box(Modifier.weight(1f).height(4.dp).padding(horizontal = 3.dp).background(HUD_BG)) {
                        val p = ((corr + 1f) * 0.5f).coerceIn(0f, 1f)
                        Canvas(Modifier.fillMaxSize()) {
                            drawCircle(if (corr < 0f) Pal.red else Pal.green, 3.5f, Offset(p * size.width, size.height / 2f))
                        }
                    }
                    Text("+1", color = HUD_DIM, fontSize = 8.sp)
                }
            }
        }

        HudBox("SPECTRUM", Modifier.weight(1.3f).fillMaxHeight()) {
            Canvas(Modifier.fillMaxSize()) {
                val n = fft.size; val bw = size.width / n
                for (db in listOf(-60f, -40f, -20f, -6f)) {
                    val y = size.height * (1f - (db + 72f) / 72f)
                    drawLine(HUD_LINE, Offset(0f, y), Offset(size.width, y), 1f)
                }
                val path = Path()
                for (i in 0 until n) {
                    val v = ((fft[i] + 72f) / 72f).coerceIn(0f, 1f)
                    val x = (i + 0.5f) * bw; val y = size.height * (1f - v)
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, Pal.cyan, style = Stroke(1.8f))
            }
        }

        HudBox("LOUDNESS", Modifier.width(124.dp).fillMaxHeight(), right = {
            Text("RST", color = Pal.cyan, fontSize = 9.sp, modifier = Modifier.noRippleClick { Native.analyzerReset() })
        }) {
            Column(Modifier.fillMaxSize().padding(4.dp), verticalArrangement = Arrangement.SpaceBetween) {
                LufsRow("M", stats[0])
                LufsRow("S", stats[1])
                LufsRow("I", stats[2])
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("TRUE PEAK", color = HUD_DIM, fontSize = 8.sp)
                    Text(
                        if (stats[3] < -90f) "—" else String.format("%+.1f dBTP", stats[3]),
                        color = if (stats[3] > -1f) Pal.red else Pal.green, fontSize = 10.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun LufsRow(tag: String, v: Float) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(tag, color = HUD_DIM, fontSize = 9.sp, modifier = Modifier.width(12.dp))
        val norm = ((v + 48f) / 48f).coerceIn(0f, 1f)
        Box(Modifier.weight(1f).height(7.dp).background(HUD_BG)) {
            Box(Modifier.fillMaxWidth(norm).fillMaxHeight().background(if (v > -9f) Pal.orange else Pal.cyan))
        }
        Text(if (v < -90f) "—" else String.format("%.1f", v), color = Pal.cyan, fontSize = 10.sp, modifier = Modifier.width(34.dp))
    }
}

@Composable
private fun HudBox(title: String, modifier: Modifier = Modifier, right: (@Composable () -> Unit)? = null, content: @Composable BoxScope.() -> Unit) {
    Column(modifier.background(HUD_BG, RoundedCornerShape(3.dp)).border(1.dp, HUD_LINE, RoundedCornerShape(3.dp))) {
        Row(Modifier.fillMaxWidth().height(16.dp).background(HUD_FRAME).padding(horizontal = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = Pal.cyan, fontSize = 8.sp, letterSpacing = 1.2.sp, modifier = Modifier.weight(1f))
            right?.invoke()
        }
        Box(Modifier.weight(1f).fillMaxWidth(), content = content)
    }
}

private val hann = FloatArray(1024) { i -> (0.5 - 0.5 * cos(2.0 * PI * i / 1024.0)).toFloat() }

private fun computeFftAndCorr(l: FloatArray, r: FloatArray, out: FloatArray): Float {
    val N = 1024
    val re = FloatArray(N); val im = FloatArray(N)
    var slr = 0.0; var sll = 0.0; var srr = 0.0
    for (i in 0 until N) {
        val a = l[1024 + i]; val b = r[1024 + i]
        slr += a * b; sll += a * a; srr += b * b
        re[i] = 0.5f * (a + b) * hann[i]
    }
    var j = 0
    for (i in 1 until N) {
        var bit = N shr 1
        while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
        j = j xor bit
        if (i < j) { val tr = re[i]; re[i] = re[j]; re[j] = tr; val ti = im[i]; im[i] = im[j]; im[j] = ti }
    }
    var len = 2
    while (len <= N) {
        val ang = (-2.0 * PI / len).toFloat()
        val wlr = cos(ang); val wli = sin(ang)
        var i = 0
        while (i < N) {
            var wr = 1f; var wi = 0f
            for (k in 0 until len / 2) {
                val u = i + k; val v = u + len / 2
                val tr = re[v] * wr - im[v] * wi; val ti = re[v] * wi + im[v] * wr
                re[v] = re[u] - tr; im[v] = im[u] - ti; re[u] += tr; im[u] += ti
                val nw = wr * wlr - wi * wli; wi = wr * wli + wi * wlr; wr = nw
            }
            i += len
        }
        len = len shl 1
    }
    val bins = out.size
    for (b in 0 until bins) {
        val f0 = 25.0 * (20000.0 / 25.0).pow(b.toDouble() / bins)
        val f1 = 25.0 * (20000.0 / 25.0).pow((b + 1).toDouble() / bins)
        val k0 = (f0 * N / 48000.0).toInt().coerceIn(1, N / 2 - 1)
        val k1 = max(k0 + 1, (f1 * N / 48000.0).toInt().coerceIn(2, N / 2))
        var mx = 1e-12f
        for (k in k0 until k1) mx = max(mx, hypot(re[k], im[k]) / (N / 2f))
        out[b] = 20f * log10(mx)
    }
    val d = sqrt(sll * srr)
    return if (d > 1e-12) (slr / d).toFloat().coerceIn(-1f, 1f) else 1f
}
