package io.github.hwetj.travel.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.Add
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.hwetj.travel.data.City
import io.github.hwetj.travel.data.Place
import io.github.hwetj.travel.data.PlanStop
import io.github.hwetj.travel.data.TravelData
import io.github.hwetj.travel.data.nearby
import io.github.hwetj.travel.data.newId

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlaceScreen(vm: TravelViewModel, data: TravelData, city: City, place: Place, nav: Nav) {
    val context = LocalContext.current
    val key = "${city.key}:${place.id}"
    val starred = key in vm.stars
    val accent = cityColor(city.color)
    val cc = catColor(place.cat)
    var adding by remember { mutableStateOf(false) }
    val near = remember(place.id, city.key, data.version) { nearby(city, place) }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = nav.back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "뒤로") }
            Text(city.name, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            IconButton(onClick = { vm.toggleStar(key) }) {
                if (starred) Icon(Icons.Filled.Star, "저장 해제", tint = Color(0xFFF2A900))
                else Icon(Icons.Outlined.StarBorder, "저장", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            PlaceHero(place)
            Row(verticalAlignment = Alignment.CenterVertically) {
                CodeBadge(place.id, badgeColor(place.cat))
                Spacer(Modifier.width(8.dp))
                Text(data.categories[place.cat] ?: "", style = SmallLabel, color = cc)
                city.district(place.district)?.let {
                    Text("  ·  ${it.name}", style = SmallLabel, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(place.name, style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(2.dp))
            Text(place.query, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (place.season.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Pill("${data.seasons[place.season] ?: place.season} 한정 · ${place.period}", accent)
            }
            if (place.tags.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    place.tags.forEach { t -> KeywordChip(t) { nav.search(t) } }
                }
            }

            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Stat("${city.base.label}에서", place.go, Modifier.weight(1f))
                Stat("머무는 시간", place.stay, Modifier.weight(1f))
            }
            if (place.whenText.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Stat("추천 시간", place.whenText, Modifier.fillMaxWidth())
            }

            GoogleSection(vm, city.key, place) { nav.tab(4) }

            if (place.items.isNotEmpty()) {
                SectionTitle(if (place.isFood) "대표 메뉴" else "볼거리 · 요금")
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainer)) {
                    place.items.forEachIndexed { i, it ->
                        if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(it.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            if (it.price.isNotEmpty()) Text(it.price, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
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

            SectionTitle("가는 법")
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (place.station.isNotEmpty()) LabeledLine("가까운 역", place.station, MaterialTheme.colorScheme.onSurfaceVariant)
                LabeledLine("위치", place.area, MaterialTheme.colorScheme.onSurfaceVariant)
                if (place.address.isNotEmpty()) LabeledLine("주소", place.address, MaterialTheme.colorScheme.onSurfaceVariant)
                if (place.phone.isNotEmpty()) {
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable {
                        runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + intlPhone(place.phone)))) }
                    }, verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("전화", style = SmallLabel, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(62.dp).padding(top = 3.dp))
                        Text(place.phone, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline, modifier = Modifier.weight(1f))
                    }
                }
            }

            if (place.tip.isNotEmpty() || place.note.isNotEmpty()) {
                SectionTitle("알아두면 좋은 점")
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(accent.copy(alpha = 0.1f)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (place.tip.isNotEmpty()) Text("💡 ${place.tip}", style = MaterialTheme.typography.bodyMedium)
                    if (place.note.isNotEmpty()) Text(place.note, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            SectionTitle("좋은 점 · 아쉬운 점")
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                LabeledLine("좋은 점", place.pro, Pro)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                LabeledLine("아쉬운 점", place.con, Con)
            }

            if (near.isNotEmpty()) {
                SectionTitle("근처 장소")
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainer)) {
                    near.forEachIndexed { i, (p, move) ->
                        if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
                        Row(
                            Modifier.fillMaxWidth().clickable { nav.place(city.key, p.id) }.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CodeBadge(p.id, badgeColor(p.cat))
                            Spacer(Modifier.width(12.dp))
                            Text(p.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            Text("걸어서 ${move.walk}분" + (move.meters?.let { " · ${metersText(it)}" } ?: ""), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                Text("실제 보행로 기준이에요 (© OpenStreetMap contributors)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
            }

            SectionTitle("확인")
            Text(
                (data.levels[place.level] ?: "미확인") + if (place.checked.isNotEmpty()) " · ${place.checked.replace("-", ".")}" else "",
                style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
            )
            place.sources.forEach { s ->
                Text(
                    s.label, style = MaterialTheme.typography.bodyMedium, color = accent, textDecoration = TextDecoration.Underline,
                    modifier = Modifier.padding(top = 6.dp).clickable { openUrl(context, s.url) },
                )
            }
            Spacer(Modifier.height(28.dp))
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = { adding = true },
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White),
                modifier = Modifier.weight(1.2f).height(50.dp), shape = RoundedCornerShape(14.dp),
            ) {
                Icon(Icons.Filled.Add, null); Spacer(Modifier.width(2.dp)); Text("일정 추가", maxLines = 1)
            }
            OutlinedButton(
                onClick = { openUrl(context, mapsSearchUrl(place.query)) },
                modifier = Modifier.weight(1f).height(50.dp), shape = RoundedCornerShape(14.dp),
            ) {
                Icon(Icons.Filled.LocationOn, null); Spacer(Modifier.width(2.dp)); Text("지도")
            }
            OutlinedButton(
                onClick = { openUrl(context, directionsUrl(city.base.query, place.query, place.walk)) },
                modifier = Modifier.weight(1f).height(50.dp), shape = RoundedCornerShape(14.dp),
            ) { Text("길찾기") }
        }
    }

    if (adding) {
        AddToPlanSheet(vm, city, title = "${place.name}을(를) 넣을 일정", onDismiss = { adding = false }) { planId, day ->
            vm.addStop(planId, day, PlanStop(newId(), "", city.key, place.id, "", ""))
            vm.toast("${day + 1}일차에 넣었어요")
            adding = false
        }
    }
}

/** 일본 국내 번호(092-…)를 해외에서 걸 수 있는 +81 형식으로 바꿉니다. */
internal fun intlPhone(p: String): String {
    val d = p.filter { it.isDigit() || it == '+' }
    return if (d.startsWith("0")) "+81" + d.drop(1) else d
}
