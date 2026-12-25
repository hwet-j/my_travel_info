package io.github.hwetj.travel.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.TextButton
import io.github.hwetj.travel.data.cover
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import io.github.hwetj.travel.data.PlanStop
import io.github.hwetj.travel.data.Row
import io.github.hwetj.travel.data.TravelData
import io.github.hwetj.travel.data.newId
import io.github.hwetj.travel.data.search

private val TABS = listOf("장소", "지도", "동선", "정보")

@Composable
fun CityScreen(vm: TravelViewModel, data: TravelData, city: City, nav: Nav) {
    val color = cityColor(city.color)
    var tab by rememberSaveable(city.key) { mutableIntStateOf(0) }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Box(Modifier.fillMaxWidth()) {
            PhotoShade(city, color, Modifier.matchParentSize(), top = 0.5f)
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 4.dp, end = 16.dp, top = 6.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = nav.back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "뒤로", tint = Color.White) }
                Column(Modifier.weight(1f)) {
                    Text(city.name, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp)
                    Text("${city.base.label} 기준", color = Color.White.copy(alpha = 0.9f), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                city.cover?.image?.let { Text("사진 ${it.author} · ${it.license}", color = Color.White.copy(alpha = 0.7f), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.align(Alignment.Bottom).widthIn(max = 150.dp)) }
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
            0 -> PlacesTab(vm, data, city, color, nav)
            1 -> CityMap(data, city, nav, Modifier.fillMaxSize().navigationBarsPadding())
            2 -> RoutesTab(vm, city, color, nav)
            else -> InfoTab(vm, data, city, color, nav)
        }
    }
}

// ---------------- 장소 ----------------

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlacesTab(vm: TravelViewModel, data: TravelData, city: City, accent: Color, nav: Nav) {
    var query by rememberSaveable(city.key) { mutableStateOf("") }
    var cat by rememberSaveable(city.key) { mutableStateOf("all") }
    var district by rememberSaveable(city.key) { mutableStateOf("") }
    var cost by rememberSaveable(city.key) { mutableStateOf("") }
    var openOnly by rememberSaveable(city.key) { mutableStateOf(false) }
    var sort by rememberSaveable(city.key) { mutableStateOf("") }
    val stars = vm.stars
    val now = LocalNow.current
    val filtered = district.isNotEmpty() || cost.isNotEmpty() || openOnly || sort.isNotEmpty()
    val cats = buildList {
        add("all" to "전체")
        data.categories.forEach { (k, n) -> if (city.places.any { it.cat == k }) add(k to n) }
        if (city.places.any { it.season.isNotEmpty() }) add("season" to "계절 한정")
        add("star" to "★ 저장")
    }
    val reasons = remember(query, data.version) {
        if (query.isBlank()) emptyMap() else search(data, query, city.key).associate { it.place.id to it.reason }
    }
    val list = city.places.filter { p ->
        val okCat = when (cat) {
            "all" -> true
            "star" -> "${city.key}:${p.id}" in stars
            "season" -> p.season.isNotEmpty()
            else -> p.cat == cat
        }
        okCat && (district.isEmpty() || p.district == district) && (query.isBlank() || p.id in reasons)
    }.refine(cost, openOnly, sort, now)
    val grouped = cat == "all" && query.isBlank() && cost.isEmpty() && !openOnly && sort.isEmpty()

    LazyColumn(contentPadding = PaddingValues(bottom = 32.dp), modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
        item {
            SearchBox(query, { query = it }, "가게·메뉴·역·키워드로 찾기", accent, Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp))
        }
        stickyHeader {
            Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(top = 6.dp)) {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(cats, key = { it.first }) { (k, n) ->
                        FilterChip(
                            selected = cat == k, onClick = { cat = k }, label = { Text(n) },
                            leadingIcon = if (k in data.categories) { { Icon(catIcon(k), null, tint = if (cat == k) MaterialTheme.colorScheme.background else catColor(k), modifier = Modifier.size(18.dp)) } } else null,
                            shape = RoundedCornerShape(50),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.onBackground,
                                selectedLabelColor = MaterialTheme.colorScheme.background,
                            ),
                        )
                    }
                }
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    item { ToggleChip("지금 영업", openOnly) { openOnly = !openOnly } }
                    if (city.districts.isNotEmpty()) item { MenuChip("지역", listOf("" to "모든 지역") + city.districts.map { it.id to it.name }, district) { district = it } }
                    item { MenuChip("금액", COSTS, cost) { cost = it } }
                    item { MenuChip("추천순", SORTS, sort) { sort = it } }
                    if (filtered) item { TextButton(onClick = { district = ""; cost = ""; openOnly = false; sort = "" }) { Text("초기화") } }
                }
            }
        }
        city.district(district)?.let { d ->
            item {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(accent.copy(alpha = 0.1f)).padding(14.dp)) {
                    Text(d.name, style = MaterialTheme.typography.titleMedium)
                    Text(d.desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (list.isEmpty()) {
            item { EmptyState(if (cat == "star") "저장한 곳이 없어요" else "찾는 곳이 없어요", if (cat == "star") "장소 오른쪽 별을 눌러 모아 보세요" else "다른 낱말이나 필터로 찾아보세요") }
        }
        if (grouped) {
            data.categories.forEach { (k, n) ->
                val ps = list.filter { it.cat == k }
                if (ps.isNotEmpty()) {
                    item(key = "g-$k") {
                        Row(Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(catIcon(k), null, tint = catColor(k), modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(n, style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.width(6.dp))
                            Text("${ps.size}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    items(ps, key = { it.id }) { p ->
                        PlaceRow(city, p, "${city.key}:${p.id}" in stars, { vm.toggleStar("${city.key}:${p.id}") }, { nav.place(city.key, p.id) }, vm = vm)
                    }
                }
            }
        } else {
            item {
                Text("${list.size}곳" + if (openOnly) " · 영업시간을 확실히 아는 곳만" else "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp))
            }
            items(list, key = { it.id }) { p ->
                PlaceRow(city, p, "${city.key}:${p.id}" in stars, { vm.toggleStar("${city.key}:${p.id}") }, { nav.place(city.key, p.id) }, reason = reasons[p.id].orEmpty(), vm = vm)
            }
        }
    }
}

// ---------------- 동선 ----------------

@Composable
private fun RoutesTab(vm: TravelViewModel, city: City, accent: Color, nav: Nav) {
    val context = LocalContext.current
    var adding by remember { mutableStateOf<List<String>?>(null) }
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize().navigationBarsPadding(),
    ) {
        item {
            Text(
                "이어서 가기 좋은 묶음이에요. 통째로 내 일정에 넣을 수 있어요",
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
                    Row(Modifier.clip(RoundedCornerShape(8.dp)).clickable { nav.place(city.key, p.id) }) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(16.dp)) {
                            Box(Modifier.padding(top = 4.dp).size(12.dp).clip(CircleShape).background(accent))
                            if (i < stops.lastIndex) Box(Modifier.width(3.dp).height(34.dp).background(accent.copy(alpha = 0.35f)))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(p.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text(listOf(p.stay, p.hours).filter { it.isNotEmpty() }.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { openUrl(context, routeUrl(stops.map { it.query })) }, modifier = Modifier.weight(1f)) { Text("구글 지도") }
                    Button(onClick = { adding = stops.map { it.id } }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = accent)) { Text("내 일정에 넣기") }
                }
            }
        }
    }
    adding?.let { ids ->
        AddToPlanSheet(vm, city, title = "동선 ${ids.size}곳을 넣을 일정", onDismiss = { adding = null }) { planId, day ->
            vm.addStops(planId, day, ids.map { PlanStop(newId(), "", city.key, it, "", "") })
            vm.toast("${ids.size}곳을 일정에 넣었어요")
            adding = null
        }
    }
}

// ---------------- 정보 ----------------

@Composable
private fun InfoTab(vm: TravelViewModel, data: TravelData, city: City, accent: Color, nav: Nav) {
    val country = data.countryOf(city)
    val context = LocalContext.current
    LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp), modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
        if (city.itineraries.isNotEmpty()) item {
            SectionTitle("추천 일정")
            city.itineraries.forEach { t ->
                Column(Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(16.dp)).background(accent.copy(alpha = 0.1f)).padding(16.dp)) {
                    Text(t.title, style = MaterialTheme.typography.titleMedium)
                    Text("${t.days.size}일 · ${t.days.sumOf { it.stops.size }}개 일정 · ${t.source}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(4.dp))
                    t.days.forEachIndexed { i, d -> Text("${i + 1}일차 · ${d.title}", style = MaterialTheme.typography.bodySmall) }
                    Spacer(Modifier.height(10.dp))
                    Button(onClick = { val p = vm.createFromTemplate(t, city); nav.plan(p.id) }, colors = ButtonDefaults.buttonColors(containerColor = accent)) {
                        Text("내 일정으로 복사해 편집")
                    }
                }
            }
        }
        if (city.districts.isNotEmpty()) item {
            SectionTitle("지역 안내")
            RowsCard(city.districts.map { Row(it.name + "  ·  ${city.places.count { p -> p.district == it.id }}곳", it.desc) })
        }
        item { SectionTitle("${city.name} 기본 정보"); RowsCard(city.info) }
        city.budget?.let { b -> item { SectionTitle(b.title); RowsCard(b.rows) } }
        city.seasons.forEach { (s, rows) -> item { SectionTitle("${city.name} ${data.seasons[s] ?: s}"); RowsCard(rows) } }
        if (country != null) {
            item { SectionTitle("${country.name} 공통"); RowsCard(country.info) }
            country.seasons.forEach { (s, rows) -> item { SectionTitle("${country.name} ${data.seasons[s] ?: s}"); RowsCard(rows) } }
        }
        item {
            SectionTitle("데이터")
            RowsCard(listOf(
                Row("버전", "${data.version} (${formatDate(data.updatedAt)})"),
                Row("마지막 확인", formatTime(vm.lastChecked)),
                Row("확인 표시", "공식 · 공식 관광 사이트 · 여행·맛집 매체 · 미확인. 영업시간은 바뀔 수 있으니 방문 전 구글 지도에서 다시 확인하세요."),
            ))
            Spacer(Modifier.height(12.dp))
            OutlinedButton(onClick = { openUrl(context, "https://github.com/hwet-j/my_travel_info") }, modifier = Modifier.fillMaxWidth()) {
                Text("GitHub에서 원본 보기")
            }
        }
    }
}
