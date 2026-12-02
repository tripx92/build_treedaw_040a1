package com.minidaw.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt

// ---------------- Тема оформления (по умолчанию Live 11 Grey; переключение в ☰) ----------------
object Pal {
    var darkHud by mutableStateOf(false)

    val bg get() = if (darkHud) Color(0xFF0A0F18) else Color(0xFF3E3E42)
    val panel get() = if (darkHud) Color(0xFF101826) else Color(0xFF47474B)
    val panel2 get() = if (darkHud) Color(0xFF152033) else Color(0xFF535358)
    val field get() = if (darkHud) Color(0xFF1B293E) else Color(0xFF2D2D30)
    val line get() = if (darkHud) Color(0xFF22374E) else Color(0xFF2B2B2E)
    val text get() = if (darkHud) Color(0xFFE6F6FF) else Color(0xFFF3F3F5)
    val dim get() = if (darkHud) Color(0xFF7CA4BA) else Color(0xFFB8B8BE)

    val orange get() = if (darkHud) Color(0xFFFF8822) else Color(0xFFFF8A1E)
    val green get() = if (darkHud) Color(0xFF2EE68A) else Color(0xFF39D977)
    val red get() = if (darkHud) Color(0xFFFF4060) else Color(0xFFEF4D4D)
    val blue get() = if (darkHud) Color(0xFF45A8FF) else Color(0xFF4DA3FF)
    val yellow get() = if (darkHud) Color(0xFFFFCA3A) else Color(0xFFF3C63B)
    val cyan = Color(0xFF3CE8FF)

    val trackColors = listOf(
        Color(0xFFEB5757), Color(0xFFF2994A), Color(0xFFF2C94C), Color(0xFF27AE60),
        Color(0xFF219653), Color(0xFF2D9CDB), Color(0xFF56CCF2), Color(0xFF2F80ED),
        Color(0xFF9B51E0), Color(0xFFBB6BD9), Color(0xFFE84393), Color(0xFF00B894),
    )
}

// ---------------- Тональность и гармония (Ableton Live 32 лада + М. Хьюитт) ----------------
object ScaleState {
    var enabled by mutableStateOf(true)
    var root by mutableIntStateOf(5) // 5 = F (по умолчанию F Minor)
    var scaleIdx by mutableIntStateOf(1) // 1 = Minor
    var foldToScale by mutableStateOf(false)

    val noteNames = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")

    // Полный список из 32 ладов Ableton Live + гармония по М. Хьюитту
    val scales: List<Pair<String, Set<Int>>> = listOf(
        "Major" to setOf(0, 2, 4, 5, 7, 9, 11),
        "Minor" to setOf(0, 2, 3, 5, 7, 8, 10),
        "Dorian" to setOf(0, 2, 3, 5, 7, 9, 10),
        "Mixolydian" to setOf(0, 2, 4, 5, 7, 9, 10),
        "Lydian" to setOf(0, 2, 4, 6, 7, 9, 11),
        "Phrygian" to setOf(0, 1, 3, 5, 7, 8, 10),
        "Locrian" to setOf(0, 1, 3, 5, 6, 8, 10),
        "Harmonic Minor" to setOf(0, 2, 3, 5, 7, 8, 11),
        "Melodic Minor" to setOf(0, 2, 3, 5, 7, 9, 11),
        "Major Pentatonic" to setOf(0, 2, 4, 7, 9),
        "Minor Pentatonic" to setOf(0, 3, 5, 7, 10),
        "Blues" to setOf(0, 3, 5, 6, 7, 10),
        "Whole Tone" to setOf(0, 2, 4, 6, 8, 10),
        "Half-Whole Dim" to setOf(0, 1, 3, 4, 6, 7, 9, 10),
        "Whole-Half Dim" to setOf(0, 2, 3, 5, 6, 8, 9, 11),
        "Chromatic" to setOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11),
        "Phrygian Dominant" to setOf(0, 1, 4, 5, 7, 8, 10),
        "Double Harmonic" to setOf(0, 1, 4, 5, 7, 8, 11),
        "Hungarian Minor" to setOf(0, 2, 3, 6, 7, 8, 11),
        "Super Locrian" to setOf(0, 1, 3, 4, 6, 8, 10),
        "Lydian Dominant" to setOf(0, 2, 4, 6, 7, 9, 10),
        "Lydian Augmented" to setOf(0, 2, 4, 6, 8, 9, 11),
        "Dorian #4" to setOf(0, 2, 3, 6, 7, 9, 10),
        "Mixolydian b6" to setOf(0, 2, 4, 5, 7, 8, 10),
        "Locrian #2" to setOf(0, 2, 3, 5, 6, 8, 10),
        "Insen" to setOf(0, 1, 5, 7, 10),
        "Hirajoshi" to setOf(0, 2, 3, 7, 8),
        "Iwato" to setOf(0, 1, 5, 6, 10),
        "Pelog" to setOf(0, 1, 3, 7, 8),
        "Kumoi" to setOf(0, 2, 3, 7, 9),
        "Bhairav" to setOf(0, 1, 4, 5, 7, 8, 11),
        "Spanish 8-Tone" to setOf(0, 1, 3, 4, 5, 6, 8, 10)
    )

    val scaleNames: List<String> get() = scales.map { it.first }

    fun activeDegrees(): Set<Int> = scales[scaleIdx.coerceIn(0, scales.lastIndex)].second

    fun isInScale(midiPitch: Int): Boolean {
        if (!enabled) return true
        val rel = ((midiPitch - root) % 12 + 12) % 12
        return rel in activeDegrees()
    }

    fun snapToScale(midiPitch: Int): Int {
        if (!enabled) return midiPitch.coerceIn(0, 127)
        val degs = activeDegrees()
        if (degs.isEmpty()) return midiPitch
        for (d in 0..6) {
            if (isInScale(midiPitch + d) && midiPitch + d <= 127) return midiPitch + d
            if (isInScale(midiPitch - d) && midiPitch - d >= 0) return midiPitch - d
        }
        return midiPitch.coerceIn(0, 127)
    }

    fun stepInScale(midiPitch: Int, steps: Int): Int {
        if (!enabled) return (midiPitch + steps).coerceIn(0, 127)
        val dir = if (steps >= 0) 1 else -1
        var p = snapToScale(midiPitch)
        var rem = abs(steps)
        while (rem > 0 && p in 1..126) {
            p += dir
            if (isInScale(p)) rem--
        }
        return p.coerceIn(0, 127)
    }

    fun degreeName(midiPitch: Int): String {
        val rel = ((midiPitch - root) % 12 + 12) % 12
        val names = listOf("I (Тоника)", "bII", "II (Супертон.)", "bIII (Медианта)", "III (Медианта)", "IV (Субдом.)", "#IV/bV", "V (Доминанта)", "bVI (Субмед.)", "VI (Субмед.)", "bVII (Вводн.)", "VII (Вводн.)")
        return "${noteNames[midiPitch % 12]}${midiPitch / 12 - 1} · ${names[rel]}"
    }
}
object Names {
    val quant = listOf("Off", "1/16", "1/8", "1/4", "1/2", "1 Bar", "2 Bar", "4 Bar", "8 Bar")
    val launchMode = listOf("Trigger", "Gate", "Toggle", "Repeat")
    val legato = listOf("Off", "Continue", "Synced")
    val warp = listOf("Off", "Re-Pitch", "Beats", "Tones", "Texture", "Complex")
    val actions = listOf("None", "Stop", "Again", "Prev", "Next", "First", "Last", "Any", "Other")
    val release = listOf("None", "Stop", "Return", "Next", "Prev")
    val inst = listOf("Analog", "Hybrid", "Wavetable", "FM Four", "Drum Kit", "Sampler", "Pluck")
    val waves = listOf("Saw", "Pulse", "Tri", "Sine", "SuperSaw", "FM", "Noise",
        "WT Organ", "WT Bell", "WT Glass", "WT Hollow", "WT Reed", "WT Fifth", "WT Chaos")
    val instParams: List<List<String>> = listOf(
        listOf("Osc1", "Osc2", "Mix", "Detune", "Sub", "Unison", "Spread", "Cutoff", "Reso", "EnvAmt", "Attack", "Decay", "Sustain", "Release", "PulseW", "Volume"),
        listOf("Wave1", "Wave2", "Mix", "Detune", "Sub", "Unison", "Spread", "Cutoff", "Reso", "EnvAmt", "Attack", "Decay", "Sustain", "Release", "Morph", "Volume"),
        listOf("Table1", "Table2", "Mix", "Detune", "Sub", "Unison", "Spread", "Cutoff", "Reso", "EnvAmt", "Attack", "Decay", "Sustain", "Release", "Pos", "Volume"),
        listOf("Algo", "Ratio1", "Ratio2", "Ratio3", "Ratio4", "Level2", "Level3", "Level4", "Feedback", "Attack", "Decay", "Sustain", "Release", "ModEnv", "Detune", "Volume"),
        listOf("KickTune", "KickDec", "SnrTone", "SnrDec", "HatDec", "TomTune", "PercTune", "Drive", "Volume"),
        listOf("Start", "Loop", "Tune", "Cutoff", "Reso", "EnvAmt", "Attack", "Decay", "Sustain", "Release", "Volume"),
        listOf("Bright", "Decay", "Damp", "Width", "Volume")
    )
    val fx = listOf("Filter", "Compressor", "EQ Three", "Saturator", "Bitcrush", "Chorus", "Phaser", "Flanger",
        "Delay", "Reverb", "Tremolo", "Gate", "Pump", "Utility", "Stutter", "RingMod", "Limiter")
    val fxParams: List<List<String>> = listOf(
        listOf("Cutoff", "Reso", "Mode", "LFO", "Rate", "Drive", "Mix"),
        listOf("Thresh", "Ratio", "Attack", "Release", "Makeup", "Mix"),
        listOf("Low", "Mid", "MidFreq", "MidQ", "High", "LowCut"),
        listOf("Drive", "Curve", "Tone", "Output", "Mix"),
        listOf("Bits", "Down", "Mix"),
        listOf("Rate", "Depth", "Delay", "Mix"),
        listOf("Rate", "Depth", "Fdbk", "Center", "Mix"),
        listOf("Rate", "Depth", "Fdbk", "Mix"),
        listOf("Time", "Fdbk", "Tone", "PingPong", "Mix"),
        listOf("Size", "Damp", "Width", "Mix"),
        listOf("Rate", "Depth", "AutoPan", "Shape"),
        listOf("Thresh", "Release", "Floor"),
        listOf("Rate", "Depth", "Curve", "Offset"),
        listOf("Gain", "Width", "Pan", "Mono"),
        listOf("Grid", "Chance", "Interval", "Mix"),
        listOf("Freq", "Mix"),
        listOf("Gain", "Ceiling", "Release")
    )
    val modTypes = listOf("Off", "LFO", "StepSeq", "EnvFollow", "Macro", "Velocity", "ClipPos")
    val modShapes = listOf("Sine", "Tri", "Saw", "Square", "S&H", "SmoothRnd")
    val modTargets = listOf("Off", "Volume", "Pan", "Send A", "Send B", "Strip Cut", "FX Param", "Inst Param")
    val stripType = listOf("Off", "LP", "HP")
    val monitor = listOf("In", "Auto", "Off")
    val pads = listOf("Kick", "Sub", "Snare", "Rim", "Clap", "CHat", "OHat", "Open2", "Shaker", "Crash", "TomL", "TomM", "TomH", "Cowbell", "Perc", "Zap")
    val sliceModes = listOf("Off", "4 Slices", "8 Slices", "16 Slices", "Transients")
    val clipEnvs = listOf("Off", "Fade In", "Fade Out", "Duck (SC)", "Tremolo 1/8", "Gate 1/16")
}

fun faderDb(v: Float): String {
    if (v <= 0.002f) return "-inf"
    val db = if (v >= 0.85f) (v - 0.85f) / 0.15f * 6f else 60f * (v / 0.85f - 1f)
    return String.format("%+.1f dB", db)
}
fun cutHz(v: Float): String {
    val hz = 20.0 * Math.pow(1000.0, v.toDouble())
    return if (hz >= 1000.0) String.format("%.1fk", hz / 1000.0) else "${hz.roundToInt()}"
}

class ClipUi {
    var type by mutableIntStateOf(0)
    var lenBeats by mutableFloatStateOf(4f)
    var name by mutableStateOf("")
    var src by mutableStateOf("")
    var code by mutableStateOf("")
    var info by mutableStateOf(FloatArray(24))
    val markers = mutableStateListOf<Pair<Float, Float>>()
    var sliceMode by mutableIntStateOf(0)
    var envType by mutableIntStateOf(0)
    var envDepth by mutableFloatStateOf(0.5f)
    val empty get() = type == 0
    val frames get() = info[3].toInt()
}

class TrackUi(val id: Int, name0: String, val type: Int, parent0: Int, color0: Int) {
    var name by mutableStateOf(name0)
    var parent by mutableIntStateOf(parent0)
    var color by mutableIntStateOf(color0)
    var folded by mutableStateOf(false)
    var cfg by mutableStateOf(FloatArray(176))
    val clips = Array(Native.MAX_SCENES) { ClipUi() }
    var playing by mutableIntStateOf(-1)
    var queued by mutableIntStateOf(-1)
    var progress by mutableFloatStateOf(0f)
    var recState by mutableIntStateOf(0)
    var hasBuffer by mutableStateOf(false)
    var midiRec by mutableStateOf(false)
    var recSlot by mutableIntStateOf(-1)
    var modOut by mutableFloatStateOf(0f)

    val isGroup get() = type == 2
    val isInst get() = type == 1
    val colorC get() = Pal.trackColors[(color % Pal.trackColors.size + Pal.trackColors.size) % Pal.trackColors.size]
    val instType get() = cfg[16].toInt()
    fun fxType(s: Int) = cfg[17 + s].toInt()
    fun fxOn(s: Int) = cfg[21 + s] > 0.5f
    fun fxParam(s: Int, p: Int) = cfg[41 + s * 8 + p]
    fun instParam(p: Int) = cfg[25 + p]
    fun modCfg(s: Int) = FloatArray(13) { cfg[80 + s * 13 + it] }
    fun routeCfg(r: Int) = FloatArray(5) { cfg[132 + r * 5 + it] }
    val arm get() = cfg[10] > 0.5f
}
class UiState(val ctx: Context, val scope: CoroutineScope) {
    val tracks = mutableStateListOf<TrackUi>()
    var selTrack by mutableIntStateOf(0)
    var selScene by mutableIntStateOf(0)
    var detailTab by mutableIntStateOf(0)
    var detailOpen by mutableStateOf(true)
    var browserOpen by mutableStateOf(false)
    var arrange by mutableStateOf(false)
    var telemetry by mutableStateOf(false)
    var themeDark by mutableStateOf(false)
    val browser = BrowserState()
    val arr = ArrState()
    val sessVs = ScrollState(0)
    val arrVs = ScrollState(0)
    var sceneCount by mutableIntStateOf(8)
    @set:JvmName("setBpmState") var bpm by mutableFloatStateOf(175f)

    var beat by mutableFloatStateOf(0f)
    var playing by mutableStateOf(false)
    var metroOn by mutableStateOf(false)
    var globalQ by mutableIntStateOf(5)
    var masterL by mutableFloatStateOf(0f)
    var masterR by mutableFloatStateOf(0f)
    var progress by mutableFloatStateOf(0f)
    var cpu by mutableFloatStateOf(0f)
    var project by mutableStateOf(FloatArray(64))
    val snap = FloatArray(Native.SNAP_SIZE)
    var tick by mutableIntStateOf(0)
    var dialog by mutableStateOf<String?>(null)
    var message by mutableStateOf<String?>(null)
    var pendingLoadTrack = -1
    var pendingLoadSlot = -1
    private var lastClipRev = -1
    private var tapTimes = ArrayList<Long>()
    private var inputOn = false

    val selectedTrack get() = tracks.firstOrNull { it.id == selTrack }
    fun track(id: Int) = tracks.firstOrNull { it.id == id }

    fun boot() {
        Native.buildDemo()
        tracks.clear()
        val demo = listOf(
            TrackUi(7, "1 Drums", 2, -1, 0),
            TrackUi(0, "2 Kick & Snare", 0, 7, 1),
            TrackUi(1, "3 Breaks & Hats", 0, 7, 2),
            TrackUi(2, "4 Reese Bass", 0, -1, 5),
            TrackUi(3, "5 Dark Pad", 0, -1, 8),
            TrackUi(4, "6 Sub / Neuro", 1, -1, 6),
            TrackUi(5, "7 DnB Kit", 1, -1, 3),
            TrackUi(6, "8 FM Arp", 1, -1, 10)
        )
        tracks.addAll(demo)
        val names = arrayOf(
            arrayOf("Metallic Intro", "Break Build", "Neuro Drop"),
            arrayOf("Minimal Hats", "16th Shuffle", "Full Roll"),
            arrayOf("Deep Reese", "Wobble Rise", "Neuro Tear"),
            arrayOf("Dark Fm7", "Tension Pad", "High Atmos"),
            arrayOf("Sub Drone", "Pulse F1", "Neuro Bassline"),
            arrayOf("Minimal Kick", "Breakbeat", "Full DnB"),
            arrayOf("Arp Low", "Arp Motion", "Arp Octave")
        )
        for (i in 0..6) for (s in 0..2) track(i)?.clips?.get(s)?.name = names[i][s]
        selTrack = 0
        scope.launch { delay(120); refreshAll() }
    }

    fun resetDemo() {
        Native.c(Native.OP_STOP, 1)
        for (t in tracks.toList()) Native.c(Native.OP_TRK_DELETE, t.id)
        boot()
        message = "Demo reloaded (175 BPM · F minor)"
    }

    fun newEmpty() {
        Native.c(Native.OP_STOP, 1)
        for (t in tracks.toList()) Native.c(Native.OP_TRK_DELETE, t.id)
        tracks.clear()
        sceneCount = 8; Native.c(Native.OP_BPM, f1 = 175f)
        addTrack(0, -1)?.name = "1 Audio"
        addTrack(1, -1)?.apply { name = "2 Synth"; setInstType(this, 0) }
        selTrack = tracks.first().id; selScene = 0
        message = "New empty project"
    }

    fun visible(): List<TrackUi> {
        val foldedGroups = tracks.filter { it.isGroup && it.folded }.map { it.id }.toSet()
        return tracks.filter { t ->
            var p = t.parent; var hide = false; var g = 0
            while (p >= 0 && g++ < 16) {
                if (p in foldedGroups) { hide = true; break }
                p = track(p)?.parent ?: -1
            }
            !hide
        }
    }

    fun depth(t: TrackUi): Int {
        var d = 0; var p = t.parent
        while (p >= 0 && d < 16) { d++; p = track(p)?.parent ?: -1 }
        return d
    }

    fun refreshAll() {
        Native.projectCfg(project); project = project.copyOf()
        for (t in tracks) { Native.trackCfg(t.id, t.cfg); t.cfg = t.cfg.copyOf() }
        syncClips()
    }

    fun syncClips() {
        val info = FloatArray(24)
        for (t in tracks) {
            for (s in 0 until sceneCount) {
                if (Native.getClipInfo(t.id, s, info)) {
                    val c = t.clips[s]; c.type = info[0].toInt(); c.lenBeats = info[1]; c.info = info.copyOf()
                    c.envType = info[20].toInt(); c.envDepth = info[21]
                    if (c.type == 0) { c.name = ""; c.src = "" }
                    else if (c.name.isEmpty()) c.name = if (c.type == 1) "Audio ${s + 1}" else "Clip ${s + 1}"
                }
            }
        }
    }

    fun poll() {
        Native.snapshot(snap)
        beat = snap[0]; bpm = snap[1]; playing = snap[2] > 0.5f; metroOn = snap[3] > 0.5f
        masterL = snap[4]; masterR = snap[5]; progress = snap[11]; cpu = snap[12]; globalQ = snap[14].toInt()
        val rev = snap[10].toInt()
        if (rev != lastClipRev) { lastClipRev = rev; syncClips() }
        for (t in tracks) {
            val o = Native.SNAP_HDR + t.id * Native.SNAP_TRK
            t.playing = snap[o + 2].toInt(); t.queued = snap[o + 3].toInt(); t.progress = snap[o + 4]
            val rs = snap[o + 5].toInt()
            t.midiRec = rs >= 20; val r2 = rs % 20
            t.hasBuffer = r2 >= 10; t.recState = r2 % 10; t.recSlot = snap[o + 6].toInt(); t.modOut = snap[o + 7]
        }
        pollArrEvents()
        tick++
    }

    fun press(t: TrackUi, s: Int, alt: Boolean = false) {
        selTrack = t.id; selScene = s
        if (t.isGroup) { Native.c(Native.OP_LAUNCH_SCENE, s); return }
        val c = t.clips[s]
        val rec = c.empty && (t.arm || t.isInst)
        if (rec && t.isInst) {
            val len = 8f
            Native.setClipNotes(t.id, s, FloatArray(0), 0, len)
            c.name = "MIDI ${s + 1}"
            scope.launch { delay(40); Native.c(Native.OP_LAUNCH, t.id, s, 2) }
            return
        }
        if (rec && t.type == 0) {
            if (!hasMic()) { dialog = "mic"; return }
            if (!t.hasBuffer) Native.armBuffer(t.id)
            updateInputNeed()
        }
        Native.c(Native.OP_LAUNCH, t.id, s, (if (alt) 1 else 0) or (if (rec) 2 else 0))
    }
    fun release(t: TrackUi, s: Int) = Native.c(Native.OP_RELEASE, t.id, s)
    fun launchScene(s: Int) { selScene = s; Native.c(Native.OP_LAUNCH_SCENE, s) }
    fun stopTrack(t: TrackUi) = Native.c(Native.OP_STOP_TRACK, t.id)
    fun stopAll() = Native.c(Native.OP_STOP_ALL)
    fun setBpm(v: Float) { val b = v.coerceIn(20f, 300f); Native.c(Native.OP_BPM, f1 = b); bpm = b }
    fun setQuant(q: Int) { Native.c(Native.OP_GLOBALQ, q); globalQ = q }
    fun toggleMetro() = Native.c(Native.OP_METRO, if (metroOn) 0 else 1)

    fun tapTempo() {
        val now = SystemClock.elapsedRealtime()
        if (tapTimes.isNotEmpty() && now - tapTimes.last() > 2200) tapTimes.clear()
        tapTimes.add(now)
        if (tapTimes.size > 6) tapTimes.removeAt(0)
        if (tapTimes.size >= 2) {
            val avg = (tapTimes.last() - tapTimes.first()).toFloat() / (tapTimes.size - 1)
            if (avg > 150f) setBpm(60000f / avg)
        }
    }

    fun setTrack(t: TrackUi, p: Int, v: Float) {
        Native.c(Native.OP_TRK_SET, t.id, p, f1 = v)
        val a = t.cfg.copyOf(); a[3 + p] = v; t.cfg = a
        arrRecordAuto(t.id, p, v)
        if (p == Native.T_ARM || p == Native.T_MON) updateInputNeed()
    }
    fun setReturn(r: Int, p: Int, v: Float) {
        Native.c(Native.OP_RET_SET, r, p, f1 = v)
        val a = project.copyOf(); a[if (p == 0) 2 + r else (if (r == 0) 4 else 7) + p - 1] = v; project = a
    }
    fun setMaster(p: Int, v: Float) {
        Native.c(Native.OP_MASTER_SET, 0, p, f1 = v)
        val a = project.copyOf(); val idx = intArrayOf(10, 11, 13, 14, 12, 15, 16)[p]; a[idx] = v; project = a
    }
    fun setSceneBpm(s: Int, v: Float) {
        Native.c(Native.OP_SCENE_BPM, s, f1 = v)
        if (s < 32) { val a = project.copyOf(); a[20 + s] = v; project = a }
    }
    fun setInstType(t: TrackUi, type: Int) {
        Native.setInstrument(t.id, type)
        scope.launch { delay(50); Native.trackCfg(t.id, t.cfg); t.cfg = t.cfg.copyOf() }
    }
    fun setInst(t: TrackUi, p: Int, v: Float) { Native.c(Native.OP_INST_SET, t.id, p, f1 = v); val a = t.cfg.copyOf(); a[25 + p] = v; t.cfg = a }
    fun setFxType(t: TrackUi, slot: Int, type: Int) {
        Native.setEffect(t.id, slot, type)
        scope.launch { delay(50); Native.trackCfg(t.id, t.cfg); t.cfg = t.cfg.copyOf() }
    }
    fun setFx(t: TrackUi, slot: Int, p: Int, v: Float) { Native.c(Native.OP_FX_SET, t.id, slot, p, f1 = v); val a = t.cfg.copyOf(); a[41 + slot * 8 + p] = v; t.cfg = a }
    fun setFxBypass(t: TrackUi, slot: Int, byp: Boolean) { Native.c(Native.OP_FX_BYPASS, t.id, slot, if (byp) 1 else 0); val a = t.cfg.copyOf(); a[21 + slot] = if (byp) 0f else 1f; t.cfg = a }
    fun setMod(t: TrackUi, s: Int, p: Int, v: Float) {
        Native.c(Native.OP_MOD_SET, t.id, s, p, f1 = v)
        val a = t.cfg.copyOf(); val o = 80 + s * 13
        if (p in 0..4) a[o + p] = v else if (p in 10..17) a[o + 5 + p - 10] = v
        t.cfg = a
    }
    fun setRoute(t: TrackUi, r: Int, src: Int, tgt: Int, slot: Int, param: Int, amt: Float) {
        val pk = (src and 3) or ((tgt and 7) shl 2) or ((slot and 3) shl 5) or ((param and 15) shl 7)
        Native.c(Native.OP_ROUTE_SET, t.id, r, pk, amt)
        val a = t.cfg.copyOf(); val o = 132 + r * 5; a[o] = src.toFloat(); a[o + 1] = tgt.toFloat(); a[o + 2] = slot.toFloat(); a[o + 3] = param.toFloat(); a[o + 4] = amt; t.cfg = a
    }
    fun clearRoute(t: TrackUi, r: Int) { Native.c(Native.OP_ROUTE_CLEAR, t.id, r); val a = t.cfg.copyOf(); for (i in 0..4) a[132 + r * 5 + i] = 0f; t.cfg = a }

    fun addTrack(type: Int, parent: Int = -1): TrackUi? {
        val used = tracks.map { it.id }.toSet()
        val id = (0 until Native.MAX_TRACKS).firstOrNull { it !in used } ?: return null
        Native.c(Native.OP_TRK_CREATE, id, type, parent)
        val label = when (type) { 0 -> "Audio"; 1 -> "MIDI"; else -> "Group" }
        val t = TrackUi(id, "${tracks.size + 1} $label", type, parent, tracks.size)
        if (parent >= 0) {
            val idx = tracks.indexOfLast { it.id == parent || it.parent == parent }
            tracks.add(if (idx >= 0) idx + 1 else tracks.size, t)
        } else tracks.add(t)
        if (type == 1) setInstType(t, 0)
        selTrack = id
        scope.launch { delay(50); Native.trackCfg(id, t.cfg); t.cfg = t.cfg.copyOf() }
        return t
    }

    fun deleteTrack(t: TrackUi) {
        if (tracks.size <= 1) return
        for (c in tracks) if (c.parent == t.id) { c.parent = -1; Native.c(Native.OP_TRK_SET, c.id, Native.T_PARENT, f1 = -1f) }
        Native.c(Native.OP_TRK_DELETE, t.id); tracks.remove(t)
        if (selTrack == t.id) selTrack = tracks.first().id
        updateInputNeed()
    }

    fun duplicateClip(t: TrackUi, s: Int) {
        val dst = (s + 1 until sceneCount).firstOrNull { t.clips[it].empty } ?: (if (sceneCount < Native.MAX_SCENES) sceneCount++ else return)
        if (Native.duplicateClip(t.id, s, t.id, dst)) { t.clips[dst].name = t.clips[s].name; t.clips[dst].code = t.clips[s].code; selScene = dst; syncClips() }
    }
    fun deleteClip(t: TrackUi, s: Int) { Native.c(Native.OP_CLIP_CLEAR, t.id, s); t.clips[s].type = 0; t.clips[s].name = ""; t.clips[s].code = "" }
    fun captureScene() {
        if (sceneCount >= Native.MAX_SCENES) return
        val dst = sceneCount; Native.captureScene(dst); sceneCount++
        for (t in tracks) if (t.playing >= 0) t.clips[dst].name = t.clips[t.playing].name
        selScene = dst; syncClips(); message = "Captured to scene ${dst + 1}"
    }

    fun hasMic() = ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    fun toggleArm(t: TrackUi) {
        val next = t.cfg[10] < 0.5f
        if (next && !hasMic()) { dialog = "mic"; return }
        if (next && !t.hasBuffer) Native.armBuffer(t.id)
        setTrack(t, Native.T_ARM, if (next) 1f else 0f)
    }
    fun updateInputNeed() {
        val need = hasMic() && tracks.any { it.type == 0 && (it.cfg[10] > 0.5f || it.cfg[11].toInt() == 0) }
        if (need != inputOn) { inputOn = need; Native.nativeSetInput(need) }
    }

    fun requestLoad(t: TrackUi, s: Int) { pendingLoadTrack = t.id; pendingLoadSlot = s; dialog = "openAudio" }
    fun loadAudio(tid: Int, slot: Int, uri: Uri) {
        message = "Decoding audio…"
        scope.launch {
            val r = withContext(Dispatchers.IO) { AudioDecoder.decode(ctx, uri) }
            if (r == null) { message = "Could not decode file"; return@launch }
            if (Native.setClipAudio(tid, slot, r.data, r.frames, r.channels, r.rate, 0f)) {
                val nm = r.name.substringBeforeLast('.')
                track(tid)?.clips?.get(slot)?.apply { name = nm; src = uri.toString() }
                syncClips(); message = "Loaded: $nm"
            } else message = "Load failed"
        }
    }

    fun importMultiple(uris: List<Uri>) {
        val t = selectedTrack
        val targetTrack = if (t != null && t.type == 0) t else addTrack(0, -1) ?: return
        var slot = selScene.coerceIn(0, Native.MAX_SCENES - 1)
        scope.launch {
            var ok = 0
            for (u in uris) {
                while (slot < Native.MAX_SCENES && !targetTrack.clips[slot].empty) slot++
                if (slot >= Native.MAX_SCENES) break
                if (slot >= sceneCount) sceneCount = slot + 1
                val r = withContext(Dispatchers.IO) { AudioDecoder.decode(ctx, u) } ?: continue
                if (Native.setClipAudio(targetTrack.id, slot, r.data, r.frames, r.channels, r.rate, 0f)) {
                    targetTrack.clips[slot].apply { name = r.name.substringBeforeLast('.'); src = u.toString() }
                    ok++; slot++
                }
            }
            syncClips()
            message = if (ok > 0) "Imported $ok sample(s) to ${targetTrack.name}" else "Could not decode files"
        }
    }
}
