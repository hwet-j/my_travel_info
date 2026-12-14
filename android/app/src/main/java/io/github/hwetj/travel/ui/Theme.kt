package io.github.hwetj.travel.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val Brand = Color(0xFFD93A26)

private val Light = lightColorScheme(
    primary = Brand,
    onPrimary = Color.White,
    background = Color.White,
    onBackground = Color(0xFF15171C),
    surface = Color.White,
    onSurface = Color(0xFF15171C),
    surfaceVariant = Color(0xFFF4F5F7),
    onSurfaceVariant = Color(0xFF5B606B),
    surfaceContainer = Color(0xFFF4F5F7),
    surfaceContainerHigh = Color(0xFFEEF0F3),
    outline = Color(0xFFD5D8DE),
    outlineVariant = Color(0xFFE6E8EC),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFFF7A66),
    onPrimary = Color(0xFF2A0600),
    background = Color(0xFF121418),
    onBackground = Color(0xFFECEEF2),
    surface = Color(0xFF121418),
    onSurface = Color(0xFFECEEF2),
    surfaceVariant = Color(0xFF1C1F25),
    onSurfaceVariant = Color(0xFFA8ADB8),
    surfaceContainer = Color(0xFF1C1F25),
    surfaceContainerHigh = Color(0xFF242830),
    outline = Color(0xFF3A3F48),
    outlineVariant = Color(0xFF2B2F37),
)

private val Type = Typography().let { t ->
    t.copy(
        headlineLarge = t.headlineLarge.copy(fontWeight = FontWeight.ExtraBold, fontSize = 32.sp, letterSpacing = (-0.5).sp),
        headlineMedium = t.headlineMedium.copy(fontWeight = FontWeight.ExtraBold, fontSize = 26.sp, letterSpacing = (-0.4).sp),
        titleLarge = t.titleLarge.copy(fontWeight = FontWeight.Bold),
        titleMedium = t.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        labelLarge = t.labelLarge.copy(fontWeight = FontWeight.SemiBold),
    )
}

/** 분류별 색: 관광, 맛집, 온천, 쇼핑, 치이카와, 근교 */
@Composable
fun catColor(cat: String): Color {
    val dark = isSystemInDarkTheme()
    return when (cat) {
        "s" -> if (dark) Color(0xFF7AA2FF) else Color(0xFF2457C5)
        "f" -> if (dark) Color(0xFFFF9A52) else Color(0xFFD4570B)
        "h" -> if (dark) Color(0xFF4FD1BD) else Color(0xFF0B8A78)
        "p" -> if (dark) Color(0xFFB590FF) else Color(0xFF7442C0)
        "c" -> if (dark) Color(0xFFFF7FAE) else Color(0xFFD4336F)
        else -> if (dark) Color(0xFFA6B0C2) else Color(0xFF5A6475)
    }
}

/** 흰 글자를 올리는 배지용: 밝기와 상관없이 진한 색 */
fun badgeColor(cat: String): Color = when (cat) {
    "s" -> Color(0xFF2457C5)
    "f" -> Color(0xFFC94F06)
    "h" -> Color(0xFF0B8A78)
    "p" -> Color(0xFF7442C0)
    "c" -> Color(0xFFC92D66)
    else -> Color(0xFF5A6475)
}

val Pro: Color @Composable get() = if (isSystemInDarkTheme()) Color(0xFF5FD39A) else Color(0xFF0B7A4B)
val Con: Color @Composable get() = if (isSystemInDarkTheme()) Color(0xFFFF8A8F) else Color(0xFFB4232C)

fun cityColor(hex: String): Color = runCatching {
    Color(android.graphics.Color.parseColor(hex))
}.getOrDefault(Brand)

val SmallLabel = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.2.sp)

@Composable
fun TravelTheme(content: @Composable () -> Unit) {
    val scheme = if (isSystemInDarkTheme()) Dark else Light
    MaterialTheme(colorScheme = scheme, typography = Type) {
        // 화면 전체 글자색을 테마에 맞춤 (다크 모드에서 검은 글자 방지)
        Surface(color = scheme.background, contentColor = scheme.onBackground, content = content)
    }
}
