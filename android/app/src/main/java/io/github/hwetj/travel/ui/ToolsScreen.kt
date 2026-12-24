package io.github.hwetj.travel.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import io.github.hwetj.travel.data.TravelData
import java.text.NumberFormat
import java.util.Locale

@Composable
fun ToolsScreen(vm: TravelViewModel, data: TravelData) {
    val country = data.countries.firstOrNull()
    LaunchedEffect(Unit) { if (vm.rate?.fromNetwork != true) vm.loadRate() }
    LazyColumn(
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 32.dp),
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding(),
    ) {
        item {
            Text("여행 도구", style = MaterialTheme.typography.headlineMedium)
            Text("환율 계산, 준비물 체크, 긴급 연락처", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item { Converter(vm) }
        item { GoogleKeySetting(vm) }
        if (country != null && country.checklist.isNotEmpty()) item { Checklist(vm, country.checklist.map { it.group to it.items }) }
        if (country != null && country.emergency.isNotEmpty()) item {
            val context = LocalContext.current
            SectionTitle("긴급 연락처 (${country.name})")
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainer)) {
                country.emergency.forEachIndexed { i, r ->
                    if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + r.value.replace("-", ""))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        }.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(r.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Text(r.value, style = MaterialTheme.typography.titleMedium, color = Brand)
                    }
                }
            }
            Text("누르면 전화 앱이 열려요", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
        }
        if (country != null) item { SectionTitle("${country.name} 여행 기본"); RowsCard(country.info) }
    }
}

@Composable
private fun GoogleKeySetting(vm: TravelViewModel) {
    val context = LocalContext.current
    var text by remember(vm.googleKey) { mutableStateOf(vm.googleKey) }
    val sub = MaterialTheme.colorScheme.onSurfaceVariant
    SectionTitle("구글 지도 별점·사진")
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(16.dp)) {
        Text(
            if (vm.googleKey.isEmpty()) "본인 구글 API 키를 한 번 넣으면 장소마다 구글 지도 별점과 사진이 나와요. 키는 이 휴대폰에만 저장돼요."
            else "켜져 있어요 · 이번 달 별점 조회 ${vm.googleUsed} / ${io.github.hwetj.travel.data.GooglePlaces.MONTHLY_LIMIT}회 (무료 한도 안에서 멈춤)",
            style = MaterialTheme.typography.bodySmall, color = sub,
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(text, { text = it.trim() }, label = { Text("Places API 키") }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
        Row {
            TextButton(onClick = { vm.saveGoogleKey(text); vm.toast(if (text.isEmpty()) "구글 별점을 껐어요" else "저장했어요. 장소를 열어 별점을 확인하세요") }) { Text("저장") }
            TextButton(onClick = { openUrl(context, "https://github.com/hwet-j/my_travel_info/blob/HEAD/android/README.md") }) { Text("키 만드는 법") }
        }
        Text("키를 이 앱에서만 쓰게 제한할 때 넣을 값\n${context.packageName}\nSHA-1 ${vm.appSha1.chunked(2).joinToString(":")}", style = MaterialTheme.typography.bodySmall, color = sub)
    }
}

private val won = NumberFormat.getNumberInstance(Locale.KOREA)

@Composable
private fun Converter(vm: TravelViewModel) {
    val rate = vm.rate
    var yen by rememberSaveable { mutableStateOf("1000") }
    var krw by rememberSaveable { mutableStateOf("") }
    val r = rate?.krwPerJpy
    LaunchedEffect(r) { if (r != null && krw.isEmpty()) krw = ((yen.toDoubleOrNull() ?: 0.0) * r).toLong().toString() }

    SectionTitle("환율 계산기", trailing = {
        IconButton(onClick = { vm.loadRate() }) { Icon(Icons.Filled.Refresh, "환율 새로고침") }
    })
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(16.dp)) {
        Text(
            when {
                r == null && vm.rateLoading -> "환율을 불러오는 중…"
                r == null -> "환율을 불러오지 못했어요. 인터넷 연결 후 새로고침하세요"
                else -> "100엔 = ${won.format((r * 100).toLong())}원 · ${rate.date} 기준 (유럽중앙은행)"
            },
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            yen,
            { v -> yen = v.filter { it.isDigit() }.take(9); if (r != null) krw = ((yen.toDoubleOrNull() ?: 0.0) * r).toLong().toString() },
            label = { Text("엔 (JPY)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            krw,
            { v -> krw = v.filter { it.isDigit() }.take(10); if (r != null && r > 0) yen = ((krw.toDoubleOrNull() ?: 0.0) / r).toLong().toString() },
            label = { Text("원 (KRW)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )
        if (r != null) {
            Spacer(Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf(500, 1000, 3000, 5000, 10000)) { y ->
                    Column(
                        Modifier.clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.background)
                            .clickable { yen = y.toString(); krw = (y * r).toLong().toString() }.padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Text("${won.format(y)}엔", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                        Text("${won.format((y * r).toLong())}원", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun Checklist(vm: TravelViewModel, groups: List<Pair<String, List<String>>>) {
    var adding by remember { mutableStateOf<String?>(null) }
    val all = groups.flatMap { (g, items) -> (items + vm.customItems[g].orEmpty()).map { "$g|$it" } }
    val done = all.count { it in vm.checked }
    SectionTitle("준비물 체크리스트", trailing = {
        TextButton(onClick = { vm.resetChecklist() }) { Text("모두 해제") }
    })
    Text("$done / ${all.size} 준비 완료", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(6.dp))
    LinearProgressIndicator(progress = { if (all.isEmpty()) 0f else done.toFloat() / all.size }, color = Brand, trackColor = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(50)))
    Spacer(Modifier.height(12.dp))
    groups.forEach { (g, items) ->
        val custom = vm.customItems[g].orEmpty()
        Column(Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(vertical = 6.dp)) {
            Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(g, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                TextButton(onClick = { adding = g }) { Text("+ 추가") }
            }
            (items + custom).forEach { item ->
                val k = "$g|$item"
                val on = k in vm.checked
                Row(Modifier.fillMaxWidth().clickable { vm.toggleChecked(k) }.padding(start = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = on, onCheckedChange = { vm.toggleChecked(k) }, colors = CheckboxDefaults.colors(checkedColor = Brand))
                    Text(
                        item, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f),
                        color = if (on) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        textDecoration = if (on) TextDecoration.LineThrough else null,
                    )
                    if (item in custom) IconButton(onClick = { vm.removeCustomItem(g, item) }) { Icon(Icons.Filled.Close, "지우기", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                    else Spacer(Modifier.width(8.dp))
                }
            }
        }
    }
    adding?.let { g ->
        var v by remember(g) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { adding = null },
            title = { Text("$g 항목 추가") },
            text = { OutlinedTextField(v, { v = it }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
            confirmButton = { TextButton(onClick = { vm.addCustomItem(g, v); adding = null }) { Text("추가") } },
            dismissButton = { TextButton(onClick = { adding = null }) { Text("취소") } },
        )
    }
}
