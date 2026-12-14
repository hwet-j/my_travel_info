package io.github.hwetj.travel.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.hwetj.travel.data.City
import io.github.hwetj.travel.data.Place
import io.github.hwetj.travel.data.TravelData

private val TABS = listOf("장소", "동선", "정보")

@Composable
fun CityScreen(vm: TravelViewModel, data: TravelData, city: City, onBack: () -> Unit, onPlace: (String) -> Unit) {
    val color = cityColor(city.color)
    var tab by rememberSaveable(city.key) { mutableIntStateOf(0) }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        // 머리말
        Column(Modifier.fillMaxWidth().background(color).statusBarsPadding().padding(bottom = 18.dp)) {
            IconButton(onClick = onBack, modifier = Modifier.padding(start = 4.dp, top = 4.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "뒤로", tint = Color.White)
            }
            Column(Modifier.padding(horizontal = 20.dp)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(city.name, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp)
                    Spacer(Modifier.width(8.dp))
                    Text(city.nameLocal, color = Color.White.copy(alpha = 0.8f), fontSize = 16.sp, modifier = Modifier.padding(bottom = 4.dp))
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "기준점: ${city.base.label}" + if (city.base.note.isNotEmpty()) " · ${city.base.note}" else "",
                    color = Color.White.copy(alpha = 0.88f), style = MaterialTheme.typography.bodySmall,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        TabRow(
            selectedTabIndex = tab,
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground,
            indicator = { pos -> TabRowDefaults.SecondaryIndicator(Modifier.tabIndicatorOffset(pos[tab]), color = color, height = 3.dp) },
            divider = { HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant) },
        ) {
            TABS.forEachIndexed { i, t ->
                Tab(selected = tab == i, onClick = { tab = i }, text = {
                    Text(t, fontWeight = if (tab == i) FontWeight.Bold else FontWeight.Medium)
                }, unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        when (tab) {
            0 -> PlacesTab(vm, data, city, color, onPlace)
            1 -> RoutesTab(city, color)
            else -> InfoTab(vm, data, city)
        }
    }
}

// ---------------- 장소 ----------------

@Composable
private fun PlacesTab(vm: TravelViewModel, data: TravelData, city: City, accent: Color, onPlace: (String) -> Unit) {
    var query by rememberSaveable(city.key) { mutableStateOf("") }
    var cat by rememberSaveable(city.key) { mutableStateOf("all") }
    val stars = vm.stars
    val cats = buildList {
        add("all" to "전체")
        data.categories.forEach { (k, n) -> if (city.places.any { it.cat == k }) add(k to n) }
        if (city.places.any { it.season.isNotEmpty() }) add("season" to "계절 한정")
        add("star" to "★ 저장")
    }
    val list = city.places.filter { p ->
        val okCat = when (cat) {
            "all" -> true
            "star" -> "${city.key}:${p.id}" in stars
            "season" -> p.season.isNotEmpty()
            else -> p.cat == cat
        }
        okCat && p.matches(query)
    }
    val grouped = cat == "all" && query.isBlank()

    LazyColumn(contentPadding = PaddingValues(bottom = 32.dp), modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("이름, 지역, 특징으로 찾기") },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Clear, "지우기") } },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    unfocusedBorderColor = Color.Transparent,
                    focusedBorderColor = accent,
                ),
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp),
            )
        }
        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(cats, key = { it.first }) { (k, n) ->
                    FilterChip(
                        selected = cat == k,
                        onClick = { cat = k },
                        label = { Text(n) },
                        leadingIcon = if (k in data.categories) {
                            { Box(Modifier.size(8.dp).clip(CircleShape).background(catColor(k))) }
                        } else null,
                        shape = RoundedCornerShape(50),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.onBackground,
                            selectedLabelColor = MaterialTheme.colorScheme.background,
                        ),
                    )
                }
            }
        }
        if (list.isEmpty()) {
            item {
                Text(
                    if (cat == "star") "아직 저장한 곳이 없어요. 장소 오른쪽 별을 눌러 모아 보세요." else "찾는 곳이 없어요.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(24.dp),
                )
            }
        }
        if (grouped) {
            data.categories.forEach { (k, n) ->
                val ps = list.filter { it.cat == k }
                if (ps.isNotEmpty()) {
                    item(key = "g-$k") {
                        Row(Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(10.dp).clip(CircleShape).background(catColor(k)))
                            Spacer(Modifier.width(8.dp))
                            Text(n, style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.width(6.dp))
                            Text("${ps.size}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    items(ps, key = { it.id }) { p -> PlaceRow(city, p, "${city.key}:${p.id}" in stars, { vm.toggleStar("${city.key}:${p.id}") }) { onPlace(p.id) } }
                }
            }
        } else {
            item {
                Text("${list.size}곳", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
            }
            items(list, key = { it.id }) { p -> PlaceRow(city, p, "${city.key}:${p.id}" in stars, { vm.toggleStar("${city.key}:${p.id}") }) { onPlace(p.id) } }
        }
    }
}

@Composable
private fun PlaceRow(city: City, p: Place, starred: Boolean, onStar: () -> Unit, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CodeBadge(p.id, badgeColor(p.cat))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(p.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            Text(
                listOf(p.area, p.go, p.stay).filter { it.isNotEmpty() }.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            val extra = when {
                p.season.isNotEmpty() -> "기간 한정 · ${p.period}"
                p.hours.isNotEmpty() -> p.hours
                else -> ""
            }
            if (extra.isNotEmpty()) Text(
                extra, style = MaterialTheme.typography.bodySmall,
                color = if (p.season.isNotEmpty()) cityColor(city.color) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onStar) {
            if (starred) Icon(Icons.Filled.Star, "저장 해제", tint = Color(0xFFF2A900))
            else Icon(Icons.Outlined.StarBorder, "저장", tint = MaterialTheme.colorScheme.outline)
        }
    }
}

// ---------------- 동선 ----------------

@Composable
private fun RoutesTab(city: City, accent: Color) {
    val context = LocalContext.current
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize().navigationBarsPadding(),
    ) {
        item {
            Text(
                "걷거나 전철로 이어 가기 좋은 묶음이에요. 버튼을 누르면 구글 지도에서 순서대로 경로가 열려요.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
        items(city.routes, key = { it.name }) { r ->
            val stops = r.stops.mapNotNull { city.place(it) }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(18.dp)) {
                Text(r.name, style = MaterialTheme.typography.titleMedium)
                Text("약 ${r.time} · ${stops.size}곳", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(14.dp))
                stops.forEachIndexed { i, p ->
                    Row {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(16.dp)) {
                            Box(Modifier.padding(top = 4.dp).size(12.dp).clip(CircleShape).background(accent))
                            if (i < stops.lastIndex) Box(Modifier.width(3.dp).height(34.dp).background(accent.copy(alpha = 0.35f)))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("${p.id}  ${p.name}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text(listOf(p.stay, p.hours).filter { it.isNotEmpty() }.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                OutlinedButton(onClick = { openUrl(context, routeUrl(stops.map { it.query })) }, modifier = Modifier.fillMaxWidth()) {
                    Text("구글 지도로 동선 열기")
                }
            }
        }
    }
}

// ---------------- 정보 ----------------

@Composable
private fun InfoTab(vm: TravelViewModel, data: TravelData, city: City) {
    val country = data.countryOf(city)
    val context = LocalContext.current
    LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp), modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
        item { SectionTitle("${city.name} 기본 정보"); RowsCard(city.info) }
        city.budget?.let { b -> item { SectionTitle(b.title); RowsCard(b.rows) } }
        city.seasons.forEach { (s, rows) -> item { SectionTitle("${city.name} ${data.seasons[s] ?: s}"); RowsCard(rows) } }
        if (country != null) {
            item { SectionTitle("${country.name} 공통"); RowsCard(country.info) }
            country.seasons.forEach { (s, rows) -> item { SectionTitle("${country.name} ${data.seasons[s] ?: s}"); RowsCard(rows) } }
            if (country.booking.isNotEmpty()) item {
                SectionTitle("예약 순서")
                RowsCard(country.booking.mapIndexed { i, b -> io.github.hwetj.travel.data.Row("${i + 1}단계", b) })
            }
        }
        item {
            SectionTitle("데이터")
            RowsCard(listOf(
                io.github.hwetj.travel.data.Row("버전", "${data.version} (${formatDate(data.updatedAt)})"),
                io.github.hwetj.travel.data.Row("마지막 확인", formatTime(vm.lastChecked)),
                io.github.hwetj.travel.data.Row("확인 표시", "공식 · 공식 관광 사이트 · 여행·맛집 매체 · 미확인. 영업시간은 바뀔 수 있으니 방문 전 구글 지도에서 다시 확인하세요."),
            ))
            Spacer(Modifier.height(12.dp))
            OutlinedButton(onClick = { openUrl(context, "https://github.com/hwet-j/my_travel_info") }, modifier = Modifier.fillMaxWidth()) {
                Text("GitHub에서 원본 보기")
            }
        }
    }
}
