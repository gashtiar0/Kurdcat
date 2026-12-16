package com.professor.kurdcat.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.sin

/** Kurdish sun with 21 rays – the app mark. */
@Composable
fun SunLogo(size: Dp, color: Color = KC.Sun, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val c = Offset(this.size.width / 2, this.size.height / 2)
        val r2 = this.size.minDimension / 2
        val r1 = r2 * 0.55f
        val path = Path()
        for (i in 0 until 21) {
            val a = -Math.PI / 2 + i * 2 * Math.PI / 21
            val w = Math.PI / 21 * 0.9
            path.moveTo((c.x + r1 * cos(a - w)).toFloat(), (c.y + r1 * sin(a - w)).toFloat())
            path.lineTo((c.x + r2 * cos(a)).toFloat(), (c.y + r2 * sin(a)).toFloat())
            path.lineTo((c.x + r1 * cos(a + w)).toFloat(), (c.y + r1 * sin(a + w)).toFloat())
            path.close()
        }
        drawPath(path, color)
        drawCircle(color, r1 * 1.05f, c)
    }
}

/** Dark navy pill, like the "4:5" and "G-702" chips of the reference. */
@Composable
fun DarkPill(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    trailing: ImageVector? = null,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier
            .clip(RoundedCornerShape(50))
            .background(KC.Navy)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (icon != null) Icon(icon, null, tint = Color.White, modifier = Modifier.size(15.dp))
        Text(text, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = Vazir)
        if (trailing != null) Icon(trailing, null, tint = Color.White, modifier = Modifier.size(16.dp))
    }
}

/** Light grey pill such as "0:03s / 0:10s" or "My Library". */
@Composable
fun SoftPill(text: String, modifier: Modifier = Modifier, trailing: ImageVector? = null, onClick: (() -> Unit)? = null) {
    Row(
        modifier
            .clip(RoundedCornerShape(50))
            .background(Color(0xFFE6E8F0))
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, color = KC.Muted, fontSize = 12.sp, fontWeight = FontWeight.Medium, fontFamily = Vazir)
        if (trailing != null) {
            Spacer(Modifier.width(2.dp))
            Icon(trailing, null, tint = KC.Muted, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
fun RoundIconButton(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    bg: Color = Color.Transparent,
    tint: Color = KC.Ink,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(bg)
            .clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = if (enabled) tint else tint.copy(alpha = 0.3f), modifier = Modifier.size(size * 0.55f))
    }
}

@Composable
fun WhiteCard(modifier: Modifier = Modifier, radius: Dp = 28.dp, content: @Composable () -> Unit) {
    Box(
        modifier
            .shadow(10.dp, RoundedCornerShape(radius), ambientColor = Color(0x22000000), spotColor = Color(0x22000000))
            .clip(RoundedCornerShape(radius))
            .background(KC.Card)
    ) { content() }
}

/** Label – slider – percentage row, like "Image Settings" in the reference. */
@Composable
fun SettingSlider(
    label: String,
    value: Float,
    onChange: (Float) -> Unit,
    range: ClosedFloatingPointRange<Float> = -1f..1f,
    display: (Float) -> String = { "${(it * 100).toInt()}%" },
    onFinished: (() -> Unit)? = null,
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 0.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = KC.Muted, modifier = Modifier.width(78.dp))
        KSlider(value, onChange, range, Modifier.weight(1f), onFinished)
        Text(
            display(value),
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.width(48.dp),
            maxLines = 1,
        )
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun KSlider(
    value: Float,
    onChange: (Float) -> Unit,
    range: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    onFinished: (() -> Unit)? = null,
) {
    Slider(
        value = value,
        onValueChange = onChange,
        valueRange = range,
        modifier = modifier,
        onValueChangeFinished = onFinished,
        colors = SliderDefaults.colors(
            thumbColor = KC.Navy,
            activeTrackColor = KC.Navy,
            inactiveTrackColor = Color(0xFFE1E3EA),
        ),
        thumb = {
            Box(
                Modifier
                    .size(18.dp)
                    .shadow(3.dp, CircleShape)
                    .clip(CircleShape)
                    .background(KC.Navy)
                    .border(3.dp, Color.White, CircleShape)
            )
        },
    )
}

@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, trailing: @Composable () -> Unit = {}) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        trailing()
    }
}

@Composable
fun ToolItem(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = if (selected) KC.Ink else KC.Muted, modifier = Modifier.size(24.dp))
        Spacer(Modifier.size(3.dp))
        Text(
            label,
            fontFamily = Vazir,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) KC.Ink else KC.Muted,
            maxLines = 1,
        )
    }
}
