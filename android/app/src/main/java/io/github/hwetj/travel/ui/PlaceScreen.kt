package io.github.hwetj.travel.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import io.github.hwetj.travel.data.City
import io.github.hwetj.travel.data.Place
import io.github.hwetj.travel.data.TravelData

@Composable
fun PlaceScreen(vm: TravelViewModel, data: TravelData, city: City, place: Place, onBack: () -> Unit) {
    val context = LocalContext.current
    val key = "${city.key}:${place.id}"
    val starred = key in vm.stars
    val accent = cityColor(city.color)
    val cc = catColor(place.cat)

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "뒤로") }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { vm.toggleStar(key) }) {
                if (starred) Icon(Icons.Filled.Star, "저장 해제", tint = Color(0xFFF2A900))
                else Icon(Icons.Outlined.StarBorder, "저장", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CodeBadge(place.id, badgeColor(place.cat))
                Spacer(Modifier.width(8.dp))
                Text(data.categories[place.cat] ?: "", style = SmallLabel, color = cc)
            }
            Spacer(Modifier.height(10.dp))
            Text(place.name, style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(4.dp))
            Text(place.area, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (place.season.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Pill("${data.seasons[place.season] ?: place.season} 한정 · ${place.period}", accent)
            }

            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Stat("${city.base.label}에서", place.go, Modifier.weight(1f))
                Stat("머무는 시간", place.stay, Modifier.weight(1f))
            }
            if (place.whenText.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Stat("추천 시간", place.whenText, Modifier.fillMaxWidth())
            }

            val biz = listOf("영업" to place.hours, "휴무" to place.closed, "요금" to place.price).filter { it.second.isNotEmpty() }
            SectionTitle("영업 정보")
            if (biz.isEmpty()) {
                Text("아직 확인하지 못했어요. 방문 전에 구글 지도에서 확인하세요.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    biz.forEach { (l, v) -> LabeledLine(l, v, MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }

            if (place.note.isNotEmpty()) {
                SectionTitle("메모")
                Text(place.note, style = MaterialTheme.typography.bodyMedium)
            }

            SectionTitle("좋은 점 · 아쉬운 점")
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                LabeledLine("좋은 점", place.pro, Pro)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                LabeledLine("아쉬운 점", place.con, Con)
            }

            SectionTitle("확인")
            Text(
                (data.levels[place.level] ?: "미확인") + if (place.checked.isNotEmpty()) " · ${place.checked.replace("-", ".")}" else "",
                style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
            )
            place.sources.forEach { s ->
                Text(
                    s.label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = accent,
                    textDecoration = TextDecoration.Underline,
                    modifier = Modifier.padding(top = 6.dp).clickable { openUrl(context, s.url) },
                )
            }
            Spacer(Modifier.height(28.dp))
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Button(
                onClick = { openUrl(context, mapsSearchUrl(place.query)) },
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White),
                modifier = Modifier.weight(1f).height(52.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Icon(Icons.Filled.LocationOn, null)
                Spacer(Modifier.width(6.dp))
                Text("구글 지도")
            }
            OutlinedButton(
                onClick = { openUrl(context, directionsUrl(city.base.query, place.query, place.walk)) },
                modifier = Modifier.weight(1f).height(52.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text("${city.base.label}에서 길찾기")
            }
        }
    }
}
