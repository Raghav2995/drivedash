package com.drivedash.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.drivedash.domain.WidgetStyle

/** Selectable row in Appearance → Widget style, with a small schematic preview of the widget. */
@Composable
fun WidgetStyleOption(style: WidgetStyle, selected: Boolean, onClick: () -> Unit) {
    val (title, description) = when (style) {
        WidgetStyle.CLASSIC -> "Classic" to "Four tiles: commute, mileage, trip cost and weather."
        WidgetStyle.MINIMAL -> "Minimal" to "One large commute time with quiet stats beneath. Follows your palette."
    }
    val shape = RoundedCornerShape(16.dp)
    val outline = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    Row(
        Modifier.fillMaxWidth().clip(shape).border(if (selected) 2.dp else 1.dp, outline, shape)
            .clickable(onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(width = 116.dp, height = 68.dp)) {
            if (style == WidgetStyle.CLASSIC) ClassicPreview() else MinimalPreview()
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        RadioButton(selected = selected, onClick = null)
    }
}

@Composable
private fun ClassicPreview() {
    Column(Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp)).background(Color(0xFF151C27)).padding(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(2) {
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(2) { Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(7.dp)).background(Color(0xFF263040))) }
            }
        }
    }
}

@Composable
private fun MinimalPreview() {
    val accent = MaterialTheme.colorScheme.primary
    Column(Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp)).background(Color(0xFF0F1115)).padding(horizontal = 9.dp, vertical = 6.dp)) {
        Text("TO HOME", fontSize = 6.sp, color = Color(0xFF9AA3B5))
        Text("32 min", fontSize = 20.sp, fontWeight = FontWeight.Medium, color = Color.White)
        Box(Modifier.fillMaxWidth().height(2.dp).clip(RoundedCornerShape(1.dp)).background(Color(0xFF2A303B))) {
            Box(Modifier.fillMaxWidth(0.35f).fillMaxHeight().background(accent))
        }
        Spacer(Modifier.weight(1f))
        Row(Modifier.fillMaxWidth()) {
            listOf("11.8", "₹154", "27°").forEach { Text(it, fontSize = 8.sp, color = Color.White, modifier = Modifier.weight(1f)) }
        }
    }
}
