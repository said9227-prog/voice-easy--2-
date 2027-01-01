package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun VoiceWaveform(
    bars: List<Float>,
    isActive: Boolean,
    modifier: Modifier = Modifier,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    inactiveColor: Color = MaterialTheme.colorScheme.outlineVariant,
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp),
    ) {
        if (bars.isEmpty()) return@Canvas
        val barCount = bars.size
        val slotWidth = size.width / barCount
        val barWidth = (slotWidth * 0.56f).coerceIn(3f, 10f)
        val centerY = size.height / 2f

        for (i in bars.indices) {
            val raw = if (isActive) bars[i] else 0.12f
            val h = (raw.coerceIn(0.08f, 1f) * size.height * 0.92f).coerceAtLeast(6f)
            val x = i * slotWidth + (slotWidth - barWidth) / 2f
            val top = centerY - h / 2f
            drawRoundRect(
                color = if (isActive) activeColor else inactiveColor,
                topLeft = Offset(x, top),
                size = Size(barWidth, h),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
            )
        }
    }
}

@Composable
fun VoiceEasyBrandMark(
    size: Dp = 36.dp,
    modifier: Modifier = Modifier,
) {
    val bg = MaterialTheme.colorScheme.primary
    val fg = MaterialTheme.colorScheme.onPrimary
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(10.dp))
            .background(bg),
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val w = this.size.width
            val h = this.size.height
            val cx = w / 2f
            val cy = h / 2f
            val capW = w * 0.20f
            val capH = h * 0.42f
            drawRoundRect(
                color = fg,
                topLeft = Offset(cx - capW / 2f, cy - capH / 2f),
                size = Size(capW, capH),
                cornerRadius = CornerRadius(capW / 2f, capW / 2f),
            )
            val barW = w * 0.075f
            val heights = listOf(0.32f, 0.20f)
            val offsets = listOf(0.20f, 0.33f)
            for (idx in heights.indices) {
                val bh = h * heights[idx]
                val dx = w * offsets[idx]
                drawRoundRect(
                    color = fg,
                    topLeft = Offset(cx - dx - barW / 2f, cy - bh / 2f),
                    size = Size(barW, bh),
                    cornerRadius = CornerRadius(barW / 2f, barW / 2f),
                )
                drawRoundRect(
                    color = fg,
                    topLeft = Offset(cx + dx - barW / 2f, cy - bh / 2f),
                    size = Size(barW, bh),
                    cornerRadius = CornerRadius(barW / 2f, barW / 2f),
                )
            }
        }
    }
}

fun formatDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return "%02d:%02d".format(mins, secs)
}

@Composable
fun AnimatedPulseScale(active: Boolean): Float {
    val scale by animateFloatAsState(
        targetValue = if (active) 1.07f else 1.0f,
        animationSpec = spring(stiffness = 220f),
        label = "micPulse",
    )
    return scale
}
