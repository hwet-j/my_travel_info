package io.github.hwetj.travel.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.Role
import io.github.hwetj.travel.data.cover
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import io.github.hwetj.travel.data.OpenKind
import io.github.hwetj.travel.data.costMax
import io.github.hwetj.travel.data.costText
import io.github.hwetj.travel.data.goMinutes
import io.github.hwetj.travel.data.openState
import java.time.LocalDateTime
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.hwetj.travel.data.City
import io.github.hwetj.travel.data.Place
import io.github.hwetj.travel.data.Row as DataRow
import kotlinx.coroutines.delay

fun openUrl(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
    }
}

fun shareText(context: Context, title: String, text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, title).putExtra(Intent.EXTRA_TEXT, text)
    try {
        context.startActivity(Intent.createChooser(send, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
    }
}

fun mapsSearchUrl(query: String) = "https://www.google.com/maps/search/?api=1&query=" + Uri.encode(query)

fun directionsUrl(origin: String, dest: String, walk: Boolean) =
    "https://www.google.com/maps/dir/?api=1&origin=" + Uri.encode(origin) +
        "&destination=" + Uri.encode(dest) + "&travelmode=" + (if (walk) "walking" else "transit")

fun routeUrl(queries: List<String>) = "https://www.google.com/maps/dir/" + queries.joinToString("/") { Uri.encode(it) }

@Composable
fun Pill(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(
        text,
        color = color,
        style = SmallLabel,
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .border(1.dp, color.copy(alpha = 0.5f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

/** 누르면 검색으로 가는 키워드 */
@Composable
fun KeywordChip(text: String, prefix: String = "#", onClick: () -> Unit) {
    Text(
        prefix + text,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
    )
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(top = 24.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        trailing?.invoke()
    }
}

@Composable
fun SearchBox(value: String, onChange: (String) -> Unit, placeholder: String, accent: Color, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        placeholder = { Text(placeholder, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { Icon(Icons.Filled.Search, null) },
        trailingIcon = { if (value.isNotEmpty()) IconButton(onClick = { onChange("") }) { Icon(Icons.Filled.Clear, "지우기") } },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            unfocusedBorderColor = Color.Transparent,
            focusedBorderColor = accent,
        ),
        modifier = modifier.fillMaxWidth(),
    )
}

/** 영업 상태 글자색 */
@Composable
fun openColor(k: OpenKind): Color = when (k) {
    OpenKind.OPEN -> Pro
    OpenKind.SOON -> warnColor()
    OpenKind.HOLIDAY -> Con
    OpenKind.CLOSED -> MaterialTheme.colorScheme.onSurfaceVariant
}

@Composable
fun warnColor() = if (isSystemInDarkTheme()) Color(0xFFFBBF24) else Color(0xFFB45309)

/** 영업 상태와 1인 금액 한 줄 */
@Composable
fun StatusLine(p: Place, modifier: Modifier = Modifier) {
    val st = p.openState(LocalNow.current)
    val cost = p.costText()
    if (st == null && cost.isEmpty()) return
    Text(
        buildAnnotatedString {
            if (st != null) withStyle(SpanStyle(color = openColor(st.kind), fontWeight = FontWeight.SemiBold)) { append(st.text.replace(" · ", " ")) }
            if (cost.isNotEmpty()) {
                if (st != null) withStyle(SpanStyle(color = MaterialTheme.colorScheme.outline)) { append(" | ") }
                withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)) { append(cost) }
            }
        },
        style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier,
    )
}

/** 장소 한 줄: 사진, 이름과 종류, 위치·이동(또는 검색 이유), 영업 상태·1인 금액, 별 */
@Composable
fun PlaceRow(
    city: City,
    p: Place,
    starred: Boolean,
    onStar: () -> Unit,
    onClick: () -> Unit,
    reason: String = "",
    showCity: Boolean = false,
    vm: TravelViewModel? = null,
) {
    val sub = MaterialTheme.colorScheme.onSurfaceVariant
    val haptic = LocalHapticFeedback.current
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 20.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlaceThumb(p)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(p.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                // 이름만으로 무엇을 파는지 모를 때 종류를 덧붙임
                p.tags.firstOrNull()?.takeIf { p.isFood && it !in p.name }?.let {
                    Spacer(Modifier.width(6.dp))
                    Text(it, style = MaterialTheme.typography.bodySmall, color = sub, maxLines = 1)
                }
            }
            if (reason.isNotEmpty()) Text(reason, style = MaterialTheme.typography.bodySmall, color = cityColor(city.color), maxLines = 1, overflow = TextOverflow.Ellipsis)
            else Text(
                listOfNotNull(city.name.takeIf { showCity }, city.district(p.district)?.name ?: p.area, p.go.takeIf { it.isNotEmpty() && !showCity }).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, color = sub, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (p.season.isNotEmpty()) Text("기간 한정 · ${p.period}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = cityColor(city.color), maxLines = 1, overflow = TextOverflow.Ellipsis)
            else StatusLine(p)
            if (vm != null && vm.googleKey.isNotEmpty()) {
                val key = "${city.key}:${p.id}"
                // 빠르게 넘기는 줄까지 조회하지 않도록 잠깐 머문 줄만 불러옴
                LaunchedEffect(key, vm.googleKey) { delay(500); vm.loadGoogle(key, p) }
                RowRating(vm.google[key])
            }
        }
        IconButton(onClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onStar() }) {
            if (starred) Icon(Icons.Filled.Star, "저장 해제", tint = StarGold)
            else Icon(Icons.Outlined.StarBorder, "저장", tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
        }
    }
}

/** 누르면 고를 수 있는 목록이 열리는 필터 */
@Composable
fun MenuChip(label: String, options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val on = selected.isNotEmpty()
    Box {
        FilterChip(
            selected = on, onClick = { open = true }, shape = RoundedCornerShape(50),
            label = { Text(if (on) options.first { it.first == selected }.second else label) },
            trailingIcon = { Icon(Icons.Filled.KeyboardArrowDown, null, modifier = Modifier.size(18.dp)) },
            colors = softChip(),
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { (k, n) ->
                DropdownMenuItem(
                    text = { Text(n, fontWeight = if (k == selected) FontWeight.Bold else FontWeight.Normal) },
                    trailingIcon = { if (k == selected) Icon(Icons.Filled.Check, null) },
                    onClick = { open = false; onSelect(k) },
                )
            }
        }
    }
}

@Composable
fun ToggleChip(label: String, on: Boolean, onClick: () -> Unit) =
    FilterChip(selected = on, onClick = onClick, label = { Text(label) }, shape = RoundedCornerShape(50), colors = softChip())

@Composable
private fun softChip() = FilterChipDefaults.filterChipColors(
    selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.13f),
    selectedLabelColor = MaterialTheme.colorScheme.primary,
    selectedTrailingIconColor = MaterialTheme.colorScheme.primary,
)

/** 목록 거르기·줄 세우기 값 */
val COSTS = listOf("" to "금액 상관없음", "0" to "무료", "1000" to "1인 1,000엔까지", "2000" to "1인 2,000엔까지", "3000" to "1인 3,000엔까지", "5000" to "1인 5,000엔까지")
val SORTS = listOf("" to "추천순", "near" to "가까운 순", "cheap" to "저렴한 순")

fun List<Place>.refine(cost: String, openOnly: Boolean, sort: String, now: LocalDateTime): List<Place> {
    val r = filter { p ->
        (cost.isEmpty() || (p.costMax() ?: Int.MAX_VALUE) <= cost.toInt()) && (!openOnly || p.openState(now)?.open == true)
    }
    return when (sort) { "near" -> r.sortedBy { it.goMinutes() }; "cheap" -> r.sortedBy { it.costMax() ?: Int.MAX_VALUE }; else -> r }
}

/** 항목/내용 표를 카드 하나로 */
@Composable
fun RowsCard(rows: List<DataRow>, modifier: Modifier = Modifier) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer),
    ) {
        rows.forEachIndexed { i, r ->
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(r.label, style = SmallLabel, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(3.dp))
                Text(r.value.replace(" ✔", " ✓"), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/** 작은 정보 칸: 위에 라벨, 아래에 값 */
@Composable
fun Stat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(label, style = SmallLabel, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(2.dp))
        Text(value.ifEmpty { "-" }, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun LabeledLine(label: String, text: String, color: Color) {
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(label, style = SmallLabel, color = color, modifier = Modifier.width(62.dp).padding(top = 3.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    }
}

@Composable
fun EmptyState(title: String, body: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

fun formatDate(iso: String): String =
    if (iso.length >= 10) iso.substring(0, 10).replace("-", ".") else iso

fun formatTime(ms: Long): String {
    if (ms <= 0L) return "아직 없음"
    val f = java.text.SimpleDateFormat("M월 d일 HH:mm", java.util.Locale.KOREA)
    return f.format(java.util.Date(ms))
}

private val WEEK = listOf("월", "화", "수", "목", "금", "토", "일")

fun shortDate(d: java.time.LocalDate): String = "${d.monthValue}.${d.dayOfMonth}(${WEEK[d.dayOfWeek.value - 1]})"

fun metersText(m: Int): String = if (m < 1000) "${m}m" else "%.1fkm".format(m / 1000.0)

fun yen(v: Int) = "%,d엔".format(v)

/** 사진 위에 글자를 얹는 카드의 배경: 사진과 아래로 갈수록 짙어지는 그늘 */
@Composable
fun PhotoShade(city: City?, color: Color, modifier: Modifier = Modifier, top: Float = 0.1f) {
    Box(modifier.background(color)) {
        city?.cover?.let { PlacePhoto(it, Modifier.fillMaxSize(), thumb = false) }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = top), Color.Black.copy(alpha = 0.72f)))))
    }
}

/** 둘 중 하나 고르기 */
@Composable
fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(3.dp)) {
        options.forEachIndexed { i, t ->
            val on = i == selected
            Text(
                t, style = MaterialTheme.typography.bodyMedium, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                color = if (on) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(if (on) MaterialTheme.colorScheme.background else Color.Transparent)
                    .selectable(on, role = Role.Tab) { onSelect(i) }.padding(horizontal = 18.dp, vertical = 9.dp),
            )
        }
    }
}
