package com.minidaw.app

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

val CLIP_IDX = mapOf(
    Native.C_GAIN to 6, Native.C_TRANSPOSE to 7, Native.C_LOOP to 17, Native.C_WARP to 8,
    Native.C_LEN to 1, Native.C_LMODE to 9, Native.C_LEGATO to 10, Native.C_LQ to 11,
    Native.C_ACTA to 12, Native.C_ACTB to 13, Native.C_CHANCE to 14, Native.C_REPEATS to 15,
    Native.C_RELEASE to 16, Native.C_START to 4, Native.C_REVERSE to 18, Native.C_BPM to 2, Native.C_DETUNE to 19
)

fun UiState.setClip(t: TrackUi, s: Int, p: Int, v: Float) {
    Native.clip(t.id, s, p, v)
    val c = t.clips[s]; val idx = CLIP_IDX[p]
    if (idx != null) { val a = c.info.copyOf(); a[idx] = v; c.info = a }
    if (p == Native.C_LEN && c.type == 2) {
        val f = FloatArray(512 * 4); val n = Native.getNotes(t.id, s, f)
        Native.setClipNotes(t.id, s, f, n, v)
    }
    if (p == Native.C_LEN && c.type == 1) {
        val b = c.info[2]; if (b > 20f && c.frames > 0) {
            val nb = 60f * v * 48000f / c.frames
            Native.clip(t.id, s, Native.C_BPM, nb)
            val a = c.info.copyOf(); a[2] = nb; c.info = a
        }
    }
}

fun UiState.bounceToNewTrack(t: TrackUi, s: Int) {
    val cl = t.clips[s]; if (cl.empty) return
    val nt = addTrack(0, -1) ?: return
    nt.name = "${t.name} bounce"
    scope.launch {
        delay(60)
        val ok = withContext(Dispatchers.IO) { Native.bounce(1, t.id, s, cl.lenBeats.toDouble(), 1.5, false, nt.id, s) > 0 }
        if (ok) { nt.clips[s].name = cl.name; nt.clips[s].src = cl.src; syncClips() }
        message = if (ok) "Bounced to ${nt.name}" else "Bounce failed"
    }
}

fun UiState.bounceInPlace(t: TrackUi, s: Int) {
    val cl = t.clips[s]; if (cl.empty || t.type != 0) return
    scope.launch {
        val ok = withContext(Dispatchers.IO) { Native.bounce(1, t.id, s, cl.lenBeats.toDouble(), 0.0, false, t.id, s) > 0 }
        if (ok) { for (k in 0..3) setFxBypass(t, k, true); syncClips(); message = "Bounced in place (FX bypassed)" }
    }
}

fun UiState.loadInstSample(tid: Int, uri: Uri) {
    scope.launch {
        val r = withContext(Dispatchers.IO) { AudioDecoder.decode(ctx, uri, 30) }
        if (r == null) { message = "Could not decode sample"; return@launch }
        Native.setInstrumentSample(tid, r.data, r.frames, r.channels, r.rate, 60)
        message = "Sample: ${r.name}"
    }
}

fun UiState.splitStems(t: TrackUi, s: Int) {
    val cl = t.clips[s]; if (cl.type != 1 || cl.empty) { message = "Select an audio clip first"; return }
    val g = addTrack(2, -1) ?: return
    g.name = "${cl.name} Stems"
    val names = arrayOf("Drums", "Bass", "Vocals", "Other")
    val dst = IntArray(4) { i -> (addTrack(0, g.id)?.also { it.name = names[i]; it.color = t.color + i + 1 })?.id ?: -1 }
    if (dst.any { it < 0 }) { message = "Track limit reached"; return }
    message = "Splitting stems…"
    scope.launch {
        delay(60)
        val ok = withContext(Dispatchers.IO) { Native.splitStems(t.id, s, dst) }
        if (ok) { for (i in 0..3) track(dst[i])?.clips?.get(s)?.name = "${cl.name} [${names[i]}]"; syncClips() }
        message = if (ok) "Split into 4 stems" else "Stem split failed (clip too short)"
    }
}

fun UiState.pushMarkers(t: TrackUi, s: Int) {
    val ms = t.clips[s].markers
    ms.forEachIndexed { i, m -> Native.warpMk(t.id, s, i, m.first, m.second) }
    Native.warpMk(t.id, s, 255, ms.size.toFloat(), 0f)
}

suspend fun UiState.exportFile(name: String, bits: Int, source: Int, trackId: Int, startScene: Int,
                               beats: Double, tail: Double, pre: Boolean, ign: Boolean, dither: Boolean, norm: Boolean): Int =
    withContext(Dispatchers.IO) {
        val fn = (name.trim().ifEmpty { "MiniDAW" }).replace(Regex("[^a-zA-Z0-9_.-]"), "_") + ".wav"
        val r = ctx.contentResolver
        if (Build.VERSION.SDK_INT >= 29) {
            val cv = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fn)
                put(MediaStore.MediaColumns.MIME_TYPE, "audio/wav")
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_MUSIC + "/MiniDAW")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = r.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, cv) ?: return@withContext -1
            val res = r.openFileDescriptor(uri, "w")?.use { pfd ->
                Native.exportToFd(pfd.fd, source, trackId, startScene, beats, tail, pre, ign, bits, dither, norm)
            } ?: -1
            cv.clear(); cv.put(MediaStore.MediaColumns.IS_PENDING, 0); r.update(uri, cv, null, null)
            if (res <= 0) r.delete(uri, null, null)
            res
        } else {
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), "MiniDAW").apply { mkdirs() }
            val f = File(dir, fn)
            android.os.ParcelFileDescriptor.open(f, android.os.ParcelFileDescriptor.MODE_CREATE or android.os.ParcelFileDescriptor.MODE_TRUNCATE or android.os.ParcelFileDescriptor.MODE_WRITE_ONLY).use { pfd ->
                Native.exportToFd(pfd.fd, source, trackId, startScene, beats, tail, pre, ign, bits, dither, norm)
            }
        }
    }
// ---------------- Сохранение / загрузка проекта ----------------
private fun sessionDir(ctx: Context) = File(ctx.filesDir, "sessions").apply { mkdirs() }
fun UiState.sessionList(): List<File> = sessionDir(ctx).listFiles { f -> f.extension == "json" }?.sortedByDescending { it.lastModified() } ?: emptyList()

fun UiState.saveSession(rawName: String) {
    val safe = rawName.trim().ifEmpty { "session" }.replace(Regex("[^a-zA-Z0-9_\-.]"), "_")
    val dir = sessionDir(ctx)
    val media = File(dir, "${safe}_media").apply { mkdirs() }
    val root = JSONObject()
    root.put("bpm", bpm.toDouble()); root.put("scenes", sceneCount)
    val proj = JSONArray(); project.forEach { proj.put(it.toDouble()) }; root.put("project", proj)
    val ta = JSONArray()
    for (t in tracks) {
        val o = JSONObject().put("id", t.id).put("name", t.name).put("type", t.type).put("parent", t.parent).put("color", t.color).put("folded", t.folded)
        val cfg = JSONArray(); t.cfg.forEach { cfg.put(it.toDouble()) }; o.put("cfg", cfg)
        val ca = JSONArray()
        for (s in 0 until sceneCount) {
            val c = t.clips[s]; if (c.empty) continue
            val co = JSONObject().put("s", s).put("type", c.type).put("name", c.name).put("code", c.code)
            val inf = JSONArray(); c.info.forEach { inf.put(it.toDouble()) }; co.put("info", inf)
            if (c.type == 2) {
                val f = FloatArray(512 * 4); val n = Native.getNotes(t.id, s, f)
                val na = JSONArray(); for (i in 0 until n * 4) na.put(f[i].toDouble()); co.put("notes", na)
            } else if (c.type == 1) {
                val wf = File(media, "t${t.id}_s${s}.wav")
                if (Native.bounce(1, t.id, s, c.lenBeats.toDouble(), 0.0, true, t.id, s) > 0) {
                    android.os.ParcelFileDescriptor.open(wf, android.os.ParcelFileDescriptor.MODE_CREATE or android.os.ParcelFileDescriptor.MODE_TRUNCATE or android.os.ParcelFileDescriptor.MODE_WRITE_ONLY).use {
                        Native.exportToFd(it.fd, 1, t.id, s, c.lenBeats.toDouble(), 0.0, true, true, 16, false, false)
                    }
                    co.put("wav", wf.name)
                }
            }
            ca.put(co)
        }
        o.put("clips", ca); ta.put(o)
    }
    root.put("tracks", ta)
    val aa = JSONArray(); arr.places.forEach { aa.put(JSONArray().put(it.track).put(it.scene).put(it.start.toDouble()).put(it.len.toDouble())) }; root.put("arr", aa)
    val la = JSONArray(); arr.lanes.forEach { entry -> val k = entry.key; val pts = entry.value

        val pa = JSONArray(); pts.forEach { pa.put(it.beat.toDouble()); pa.put(it.value.toDouble()) }
        la.put(JSONObject().put("t", k.first).put("p", k.second).put("pts", pa))
    }; root.put("lanes", la)
    File(dir, "$safe.json").writeText(root.toString())
    message = "Saved: $safe"
}

private fun readWav16(f: File): Triple<FloatArray, Int, Int>? {
    if (!f.exists()) return null
    val bytes = FileInputStream(f).use { it.readBytes() }
    if (bytes.size < 44) return null
    val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    val ch = bb.getShort(22).toInt(); val rate = bb.getInt(24)
    val sb = ByteBuffer.wrap(bytes, 44, bytes.size - 44).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
    val n = sb.remaining(); val fl = FloatArray(n) { sb.get(it) / 32768f }
    return Triple(fl, if (ch > 0) n / ch else 0, rate)
}

fun UiState.loadSession(file: File) {
    try {
        val root = JSONObject(file.readText())
        val media = File(file.parentFile, "${file.nameWithoutExtension}_media")
        Native.c(Native.OP_STOP, 1)
        for (t in tracks.toList()) Native.c(Native.OP_TRK_DELETE, t.id)
        tracks.clear()
        val sc = root.optInt("scenes", 8); sceneCount = sc
        val ta = root.getJSONArray("tracks")
        for (i in 0 until ta.length()) {
            val o = ta.getJSONObject(i); val id = o.getInt("id")
            Native.c(Native.OP_TRK_CREATE, id, o.getInt("type"), o.getInt("parent"))
            val t = TrackUi(id, o.getString("name"), o.getInt("type"), o.getInt("parent"), o.getInt("color")).apply { folded = o.optBoolean("folded") }
            val cfg = o.getJSONArray("cfg"); t.cfg = FloatArray(176) { if (it < cfg.length()) cfg.getDouble(it).toFloat() else 0f }
            tracks.add(t)
        }
        val proj = root.optJSONArray("project")
        setBpm(root.optDouble("bpm", 175.0).toFloat())
        if (proj != null && proj.length() > 1) setQuant(proj.getDouble(1).toInt())
        for (i in 0 until ta.length()) {
            val o = ta.getJSONObject(i); val id = o.getInt("id"); val t = track(id) ?: continue; val c = t.cfg
            for (k in 0..12) Native.c(Native.OP_TRK_SET, id, k, f1 = c[3 + k])
            if (c[16].toInt() >= 0) { Native.setInstrument(id, c[16].toInt()); for (k in 0..15) Native.c(Native.OP_INST_SET, id, k, f1 = c[25 + k]) }
            for (sl in 0..3) if (c[17 + sl].toInt() >= 0) { Native.setEffect(id, sl, c[17 + sl].toInt()); for (k in 0..7) Native.c(Native.OP_FX_SET, id, sl, k, c[41 + sl * 8 + k]) }
            val ca = o.getJSONArray("clips")
            for (j in 0 until ca.length()) {
                val co = ca.getJSONObject(j); val s = co.getInt("s"); val ty = co.getInt("type")
                val inf = co.getJSONArray("info"); val arrI = FloatArray(24) { if (it < inf.length()) inf.getDouble(it).toFloat() else 0f }
                if (ty == 2) {
                    val na = co.getJSONArray("notes"); val fl = FloatArray(na.length()) { na.getDouble(it).toFloat() }
                    Native.setClipNotes(id, s, fl, fl.size / 4, arrI[1])
                } else if (ty == 1 && co.has("wav")) {
                    readWav16(File(media, co.getString("wav")))?.let { (fl, fr, rt) -> Native.setClipAudio(id, s, fl, fr, 2, rt, arrI[1] / 4f) }
                }
                CLIP_IDX.forEach { (p, idx) -> Native.clip(id, s, p, arrI[idx]) }
                t.clips[s].name = co.optString("name"); t.clips[s].code = co.optString("code")
            }
        }
        arr.places.clear(); arr.lanes.clear()
        val aa = root.optJSONArray("arr") ?: JSONArray()
        for (i in 0 until aa.length()) { val p = aa.getJSONArray(i); arr.places.add(Placement(p.getInt(0), p.getInt(1), p.getDouble(2).toFloat(), p.getDouble(3).toFloat())) }
        val la = root.optJSONArray("lanes") ?: JSONArray()
        for (i in 0 until la.length()) {
            val lo = la.getJSONObject(i); val pa = lo.getJSONArray("pts")
            val pts = androidx.compose.runtime.mutableStateListOf<AutoPt>()
            var k = 0; while (k + 1 < pa.length()) { pts.add(AutoPt(pa.getDouble(k).toFloat(), pa.getDouble(k + 1).toFloat())); k += 2 }
            arr.lanes[lo.getInt("t") to lo.getInt("p")] = pts
        }
        pushArrangement()
        selTrack = tracks.firstOrNull()?.id ?: -1
        scope.launch { delay(80); syncClips() }
        message = "Opened: ${file.nameWithoutExtension}"
    } catch (e: Throwable) { message = "Open failed: ${e.message}" }
}

private const val MAX_HISTORY = 10
private fun historyDir(ctx: Context) = File(ctx.filesDir, "history").apply { mkdirs() }

fun UiState.historyList(): List<Pair<String, File>> {
    val fmt = java.text.SimpleDateFormat("dd.MM HH:mm:ss", java.util.Locale.getDefault())
    return (historyDir(ctx).listFiles { f -> f.extension == "json" }?.sortedByDescending { it.lastModified() } ?: emptyList())
        .map { fmt.format(java.util.Date(it.lastModified())) to it }
}

fun UiState.autoSaveHistory() {
    if (tracks.isEmpty()) return
    val hd = historyDir(ctx)
    val stamp = System.currentTimeMillis().toString()
    val sd = sessionDir(ctx)
    saveSession("_tmp_$stamp")
    message = null
    val jf = File(sd, "_tmp_$stamp.json"); val mf = File(sd, "_tmp_${stamp}_media")
    if (jf.exists()) jf.renameTo(File(hd, "$stamp.json"))
    if (mf.exists()) mf.renameTo(File(hd, "${stamp}_media"))
    val all = hd.listFiles { f -> f.extension == "json" }?.sortedByDescending { it.lastModified() } ?: return
    all.drop(MAX_HISTORY).forEach { old -> old.delete(); File(hd, "${old.nameWithoutExtension}_media").deleteRecursively() }
}

fun UiState.restoreVersion(file: File) {
    loadSession(file)
    message = "Восстановлено из истории"
}
