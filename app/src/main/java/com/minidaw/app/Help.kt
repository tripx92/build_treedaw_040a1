package com.minidaw.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object Help {
    var on by mutableStateOf(false)
    var card by mutableStateOf<String?>(null)
    var tip by mutableStateOf<String?>(null)
    var tipSeq by mutableStateOf(0)

    fun show(text: String) { card = text }
    fun knob(text: String) { tip = text; tipSeq++ }
}

@Composable
fun HelpCard() {
    val text = Help.card ?: return
    Box(
        Modifier.fillMaxWidth().background(Pal.panel2, RoundedCornerShape(4.dp)).border(1.dp, Pal.orange, RoundedCornerShape(4.dp))
            .clickable { Help.card = null }.padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(text, color = Pal.text, fontSize = 11.sp, modifier = Modifier.weight(1f))
            Text(" ×", color = Pal.dim, fontSize = 14.sp)
        }
    }
}

@Composable
fun KnobTip() {
    val text = Help.tip ?: return
    androidx.compose.runtime.LaunchedEffect(Help.tipSeq) {
        kotlinx.coroutines.delay(1400)
        Help.tip = null
    }
    Box(
        Modifier.background(Pal.panel2.copy(alpha = 0.95f), RoundedCornerShape(4.dp))
            .border(1.dp, Pal.orange, RoundedCornerShape(4.dp)).padding(horizontal = 10.dp, vertical = 4.dp)
    ) { Text(text, color = Pal.text, fontSize = 12.sp) }
}
