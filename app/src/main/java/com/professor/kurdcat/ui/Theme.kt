package com.professor.kurdcat.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import com.professor.kurdcat.R

object KC {
    // Palette taken from the reference design: soft lavender top, lime-cream bottom,
    // white cards, dark navy pills and purple audio tracks.
    val BgTop = Color(0xFFE9ECF6)
    val BgBottom = Color(0xFFEAF5D3)
    val Lime = Color(0xFFDDF0B8)
    val LimeSoft = Color(0xFFF1F8E2)
    val Card = Color(0xFFFFFFFF)
    val CardSoft = Color(0xFFF3F4F8)
    val Navy = Color(0xFF1B2232)
    val NavySoft = Color(0xFF2B3447)
    val Ink = Color(0xFF1B2232)
    val Muted = Color(0xFF8A90A0)
    val Line = Color(0xFFE2E5EE)
    val Purple = Color(0xFF8E7BF0)
    val PurpleLight = Color(0xFFC9B8FF)
    val Pink = Color(0xFFE59CF2)
    val Blue = Color(0xFF5B6CF0)
    val BlueLight = Color(0xFFC7CEFF)
    val Green = Color(0xFF2FB36B)
    val Sun = Color(0xFFF6B92B)
    val Red = Color(0xFFE0475B)

    val audioBrush = Brush.horizontalGradient(listOf(Color(0xFF9F8BFF), Color(0xFFD8A6F7)))
    val textBrush = Brush.horizontalGradient(listOf(Color(0xFF6F86FF), Color(0xFFA9B6FF)))
    val bgBrush = Brush.verticalGradient(listOf(BgTop, Color(0xFFEFF2F2), BgBottom))
}

val Vazir = FontFamily(
    Font(R.font.vazirmatn_regular, FontWeight.Normal),
    Font(R.font.vazirmatn_medium, FontWeight.Medium),
    Font(R.font.vazirmatn_bold, FontWeight.Bold),
    Font(R.font.vazirmatn_extrabold, FontWeight.ExtraBold),
)

private val base = TextStyle(fontFamily = Vazir, color = KC.Ink)

private val typography = Typography(
    displaySmall = base.copy(fontSize = 30.sp, fontWeight = FontWeight.ExtraBold),
    headlineSmall = base.copy(fontSize = 22.sp, fontWeight = FontWeight.Bold),
    titleLarge = base.copy(fontSize = 19.sp, fontWeight = FontWeight.Bold),
    titleMedium = base.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
    titleSmall = base.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
    bodyLarge = base.copy(fontSize = 15.sp),
    bodyMedium = base.copy(fontSize = 13.sp),
    bodySmall = base.copy(fontSize = 11.sp, color = KC.Muted),
    labelLarge = base.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
    labelMedium = base.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium),
    labelSmall = base.copy(fontSize = 10.sp, fontWeight = FontWeight.Medium),
)

@Composable
fun KurdcatTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = KC.Navy,
            onPrimary = Color.White,
            secondary = KC.Purple,
            background = KC.BgTop,
            surface = KC.Card,
            onSurface = KC.Ink,
            surfaceVariant = KC.CardSoft,
        ),
        typography = typography,
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            content()
        }
    }
}

@Composable
fun GradientBg(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.background(KC.bgBrush), content = content)
}
