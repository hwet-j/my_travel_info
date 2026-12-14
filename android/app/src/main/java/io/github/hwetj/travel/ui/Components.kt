package io.github.hwetj.travel.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.hwetj.travel.data.Row as DataRow

fun openUrl(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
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

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        modifier = modifier.padding(top = 24.dp, bottom = 10.dp),
    )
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

fun formatDate(iso: String): String =
    if (iso.length >= 10) iso.substring(0, 10).replace("-", ".") else iso

fun formatTime(ms: Long): String {
    if (ms <= 0L) return "아직 없음"
    val f = java.text.SimpleDateFormat("M월 d일 HH:mm", java.util.Locale.KOREA)
    return f.format(java.util.Date(ms))
}
