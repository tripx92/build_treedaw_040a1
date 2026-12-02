package com.minidaw.app

import android.content.res.Configuration
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun LiveScreen(ui: UiState) {
    val cfg = LocalConfiguration.current
    val isPortrait = cfg.orientation == Configuration.ORIENTATION_PORTRAIT

    Column(Modifier.fillMaxSize().background(Pal.bg)) {
        LiveControlBar(ui)
        HelpCard()
        if (ui.telemetry) TelemetryDrawer(ui)
        Row(Modifier.weight(1f).fillMaxWidth()) {
            if (ui.browserOpen && !isPortrait) {
                BrowserPane(ui, Modifier.width(172.dp).fillMaxHeight())
                Box(Modifier.width(1.dp).fillMaxHeight().background(Pal.line))
            }
            Box(Modifier.weight(1f).fillMaxHeight()) {
                if (ui.arrange) ArrangeView(ui, Modifier.fillMaxSize())
                else SessionView(ui, isPortrait = isPortrait, modifier = Modifier.fillMaxSize())
            }
        }
        if (ui.detailOpen) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(Pal.line))
            DetailDeck(ui, Modifier.fillMaxWidth().height(if (isPortrait) 270.dp else 224.dp))
        }
        LiveStatusBar(ui)
    }
    if (ui.dialog == "bpm") BpmDialog(ui) { ui.dialog = null }
    if (ui.dialog == "rename") RenameDialog(ui) { ui.dialog = null }
    if (ui.dialog == "export") ExportDialog(ui) { ui.dialog = null }
    if (ui.dialog == "save") SessionDialog(ui, true) { ui.dialog = null }
    if (ui.dialog == "open") SessionDialog(ui, false) { ui.dialog = null }
    if (ui.dialog == "history") HistoryDialog(ui) { ui.dialog = null }
    if (ui.dialog == "menu") MenuDialog(ui) { ui.dialog = null }
}

@Composable
private fun LiveControlBar(ui: UiState) {
    ui.tick
    Row(Modifier.fillMaxWidth().height(34.dp).background(Pal.panel).horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Btn("☰", false, Modifier.width(26.dp).height(26.dp), hint = "Меню проекта: сохранение, экспорт, история версий, тема оформления.") { ui.dialog = "menu" }
        Btn("BRW", ui.browserOpen, Modifier.width(34.dp).height(26.dp), Pal.orange, hint = "Браузер аудиофайлов: импорт с телефона и поиск по папкам.") { ui.browserOpen = !ui.browserOpen }
        Btn("TAP", false, Modifier.width(32.dp).height(26.dp), hint = "Настучать темп вручную: нажимайте в ритм.") { ui.tapTempo() }
        Btn(String.format("%.1f", ui.bpm), false, Modifier.width(46.dp).height(26.dp), hint = "Темп проекта в ударах в минуту (BPM). Нажмите, чтобы ввести число.") { ui.dialog = "bpm" }
        Btn("●", ui.metroOn, Modifier.width(24.dp).height(26.dp), Pal.orange, hint = "Метроном: отбивает доли такта.") { ui.toggleMetro() }
        Chooser(Names.quant, ui.globalQ, { ui.setQuant(it) }, Modifier.width(56.dp), hint = "Квантование запуска: клипы стартуют ровно в выбранную долю.")
        Btn("▶", ui.playing, Modifier.width(30.dp).height(26.dp), Pal.green, hint = "Пуск транспорта.") { Native.c(Native.OP_PLAY) }
        Btn("■", false, Modifier.width(28.dp).height(26.dp), hint = "Стоп. Повторное нажатие возвращает в начало.") { Native.c(Native.OP_STOP, if (ui.playing) 0 else 1) }
        Btn("●", ui.arr.recording, Modifier.width(26.dp).height(26.dp), Pal.red, hint = "Запись живого выступления в аранжировку (Arrangement).") { ui.arrSetRecord(!ui.arr.recording) }
        val bi = ui.beat.toInt(); val bar = bi / 4 + 1; val bt = bi % 4 + 1; val sx = ((ui.beat - bi) * 4).toInt() + 1
        Text("$bar.$bt.$sx", color = Pal.text, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 4.dp))
        Btn("TEL", ui.telemetry, Modifier.width(32.dp).height(26.dp), Pal.orange, hint = "Анализаторы мастера: осциллограф, гониометр, спектр и громкость LUFS.") { ui.telemetry = !ui.telemetry }
        Btn("?", Help.on, Modifier.width(24.dp).height(26.dp), Pal.yellow, hint = "Режим подсказок: включите и нажмите на любую кнопку.") { Help.on = !Help.on; if (!Help.on) Help.card = null }
        Btn(if (ui.arrange) "ARR" else "SES", ui.arrange, Modifier.width(34.dp).height(26.dp), Pal.orange, hint = "Переключение экрана: Session (сетка клипов) / Arrangement (таймлайн).") { ui.arrange = !ui.arrange }
    }
}

@Composable
private fun DetailDeck(ui: UiState, modifier: Modifier = Modifier) {
    Column(modifier.background(Pal.panel2)) {
        Row(Modifier.fillMaxWidth().height(26.dp).background(Pal.panel).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            val t = ui.selectedTrack
            Text(t?.name ?: "No track", color = t?.colorC ?: Pal.dim, fontSize = 11.sp, modifier = Modifier.padding(end = 6.dp))
            listOf("Clip", "Device", "Code").forEachIndexed { i, n ->
                Btn(n, ui.detailTab == i, Modifier.width(54.dp).height(20.dp), Pal.orange) { ui.detailTab = i }
            }
            Spacer(Modifier.weight(1f))
            Btn("×", false, Modifier.width(24.dp).height(20.dp)) { ui.detailOpen = false }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (ui.detailTab) {
                0 -> ClipWarpView(ui)
                1 -> SynthView(ui)
                else -> CodeView(ui)
            }
        }
    }
}

@Composable
private fun LiveStatusBar(ui: UiState) {
    ui.tick
    Row(Modifier.fillMaxWidth().height(20.dp).background(Pal.panel).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(ui.message ?: "48 kHz  •  TreeDAW 0.3.2", color = if (ui.message != null) Pal.orange else Pal.dim, fontSize = 10.sp, modifier = Modifier.weight(1f))
        Text("DSP ${(ui.cpu * 100).toInt()}%", color = if (ui.cpu > 0.7f) Pal.red else Pal.dim, fontSize = 10.sp, modifier = Modifier.padding(end = 8.dp))
        Text(if (ui.detailOpen) "▼" else "▲", color = Pal.text, fontSize = 11.sp, modifier = Modifier.clickable { ui.detailOpen = !ui.detailOpen }.padding(horizontal = 4.dp))
    }
}

@Composable
private fun MenuDialog(ui: UiState, onDismiss: () -> Unit) {
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.background(Pal.panel, RoundedCornerShape(6.dp)).border(1.dp, Pal.line, RoundedCornerShape(6.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("TREEDAW", color = Pal.orange, fontSize = 13.sp)
            Btn("New empty project", false, Modifier.fillMaxWidth().height(30.dp)) { ui.newEmpty(); onDismiss() }
            Btn("Reload demo project", false, Modifier.fillMaxWidth().height(30.dp)) { ui.resetDemo(); onDismiss() }
            Btn("Save session…", false, Modifier.fillMaxWidth().height(30.dp)) { ui.dialog = "save" }
            Btn("Open session…", false, Modifier.fillMaxWidth().height(30.dp)) { ui.dialog = "open" }
            Btn("Version history…", false, Modifier.fillMaxWidth().height(30.dp)) { ui.dialog = "history" }
            Btn("Export WAV…", false, Modifier.fillMaxWidth().height(30.dp), Pal.green) { ui.dialog = "export" }
            Btn("Theme: ${if (Pal.darkHud) "Sci-Fi HUD" else "Live 11 Grey"}", false, Modifier.fillMaxWidth().height(30.dp)) {
                Pal.darkHud = !Pal.darkHud; ui.themeDark = Pal.darkHud; onDismiss()
            }
            Btn("Close", false, Modifier.fillMaxWidth().height(28.dp)) { onDismiss() }
        }
    }
}

@Composable
private fun HistoryDialog(ui: UiState, onDismiss: () -> Unit) {
    val list = remember { ui.historyList() }
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.background(Pal.panel, RoundedCornerShape(6.dp)).border(1.dp, Pal.line, RoundedCornerShape(6.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("VERSION HISTORY", color = Pal.orange, fontSize = 13.sp)
            if (list.isEmpty()) Text("Автосохранения появятся при сворачивании приложения.", color = Pal.dim, fontSize = 11.sp)
            else Column(Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for ((label, file) in list) {
                    Row(Modifier.fillMaxWidth().background(Pal.panel2, RoundedCornerShape(4.dp)).clickable { ui.restoreVersion(file); onDismiss() }.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(label, color = Pal.text, fontSize = 12.sp, modifier = Modifier.weight(1f))
                        Text("Restore", color = Pal.green, fontSize = 11.sp)
                    }
                }
            }
            Btn("Close", false, Modifier.fillMaxWidth().height(28.dp)) { onDismiss() }
        }
    }
}
