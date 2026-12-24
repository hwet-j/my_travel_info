package io.github.hwetj.travel.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.hwetj.travel.data.TravelData

@Composable
fun SavedScreen(vm: TravelViewModel, data: TravelData, nav: Nav) {
    val groups = data.cities.map { c -> c to c.places.filter { "${c.key}:${it.id}" in vm.stars } }.filter { it.second.isNotEmpty() }
    LazyColumn(
        contentPadding = PaddingValues(bottom = 24.dp),
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding(),
    ) {
        item {
            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp)) {
                Text("저장한 곳", style = MaterialTheme.typography.headlineMedium)
                Text("장소의 별(★)을 누르면 여기에 모여요. 휴대폰에만 저장돼요", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (groups.isEmpty()) item { EmptyState("아직 저장한 곳이 없어요", "가고 싶은 곳의 별을 눌러 보세요. 일정 짤 때 편해요") }
        groups.forEach { (c, ps) ->
            item(key = "h-${c.key}") { SectionTitle("${c.name} ${ps.size}곳", Modifier.padding(horizontal = 20.dp)) }
            items(ps, key = { "${c.key}:${it.id}" }) { p ->
                PlaceRow(c, p, true, { vm.toggleStar("${c.key}:${p.id}") }, { nav.place(c.key, p.id) }, vm = vm)
            }
        }
    }
}
