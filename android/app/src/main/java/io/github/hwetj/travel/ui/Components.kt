package io.github.hwetj.travel.ui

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
fun CodeBadge(code: String, color: Color, modifier: Modifier = Modifier) {
    Text(
        code,
        color = Color.White,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        modifier = modifier
            .clip(RoundedCornerShape(7.dp))
            .background(color)
            .widthIn(min = 34.dp)
            .padding(horizontal = 7.dp, vertical = 4.dp),
        maxLines = 1,
    )
}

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
fun KeywordChip(text: String, onClick: () -> Unit) {
    Text(
        "#$text",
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
        placeholder = { Text(placeholder) },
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

/** 장소 한 줄: 코드 배지, 이름, 위치·이동, 영업시간(또는 검색 이유), 별 */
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
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlaceThumb(p)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(p.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            val where = listOfNotNull(
                city.name.takeIf { showCity },
                city.district(p.district)?.name ?: p.area,
                p.go.takeIf { it.isNotEmpty() && !showCity },
            ).joinToString(" · ")
            Text(where, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val extra = when {
                reason.isNotEmpty() -> reason
                p.season.isNotEmpty() -> "기간 한정 · ${p.period}"
                p.items.isNotEmpty() -> p.items.take(2).joinToString(" · ") { it.name }
                p.hours.isNotEmpty() -> p.hours
                else -> ""
            }
            if (extra.isNotEmpty()) Text(
                extra, style = MaterialTheme.typography.bodySmall,
                color = if (reason.isNotEmpty() || p.season.isNotEmpty()) cityColor(city.color) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (vm != null && vm.googleKey.isNotEmpty()) {
                val key = "${city.key}:${p.id}"
                // 빠르게 넘기는 줄까지 조회하지 않도록 잠깐 머문 줄만 불러옴
                LaunchedEffect(key, vm.googleKey) { delay(500); vm.loadGoogle(key, p) }
                RowRating(vm.google[key])
            }
        }
        IconButton(onClick = onStar) {
            if (starred) Icon(Icons.Filled.Star, "저장 해제", tint = Color(0xFFF2A900))
            else Icon(Icons.Outlined.StarBorder, "저장", tint = MaterialTheme.colorScheme.outline)
        }
    }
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

fun walkText(km: Double): String {
    val m = (km * 1000).toInt()
    val min = (km * 1000 / 80).toInt().coerceAtLeast(1)
    return if (m < 1000) "${m}m · 도보 약 ${min}분" else "%.1fkm · 도보 약 %d분".format(km, min)
}
