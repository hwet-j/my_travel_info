package io.github.hwetj.travel.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.hwetj.travel.data.GooglePhoto
import io.github.hwetj.travel.data.GoogleResult
import io.github.hwetj.travel.data.Images
import io.github.hwetj.travel.data.Place
import java.text.NumberFormat

val StarGold = Color(0xFFF2A900)

@Composable
private fun placeBitmap(p: Place, thumb: Boolean): Bitmap? {
    val file = p.image?.file ?: return null
    val context = LocalContext.current
    val bmp by produceState(Images.cached(file, thumb), file) { if (value == null) value = Images.load(context, file, thumb) }
    return bmp
}

/** 목록용 작은 사진. 왼쪽 위에 장소 코드를 얹는다 */
@Composable
fun PlaceThumb(p: Place, modifier: Modifier = Modifier) {
    val bmp = placeBitmap(p, thumb = true)
    Box(modifier.size(68.dp).clip(RoundedCornerShape(14.dp)).background(catColor(p.cat).copy(alpha = 0.14f))) {
        if (bmp != null) Image(bmp.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        CodeBadge(p.id, badgeColor(p.cat), if (bmp == null) Modifier.align(Alignment.Center) else Modifier.align(Alignment.TopStart).padding(4.dp))
    }
}

/** 상세 화면 맨 위 큰 사진과 출처 */
@Composable
fun PlaceHero(p: Place) {
    val img = p.image ?: return
    val bmp = placeBitmap(p, thumb = false)
    val context = LocalContext.current
    Box(Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surfaceContainer)) {
        if (bmp != null) Image(bmp.asImageBitmap(), "${p.name} 사진", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        if (img.reference) Text(
            "참고 사진", style = SmallLabel, color = Color.White,
            modifier = Modifier.align(Alignment.TopEnd).padding(10.dp).clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
    Text(
        (if (img.reference) "${img.caption.ifEmpty { "비슷한 음식" }} 사진이에요. 이 가게 사진은 아니에요\n" else "") + "사진: ${img.author} · ${img.license} (위키미디어)",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 6.dp, bottom = 14.dp).clickable { openUrl(context, img.url) },
    )
}

private val num = NumberFormat.getIntegerInstance()

/** 목록 한 줄에 붙는 구글 별점 (키가 있을 때만) */
@Composable
fun RowRating(info: GoogleResult?) {
    val ok = (info as? GoogleResult.Ok)?.info ?: return
    val r = ok.rating ?: return
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("★ %.1f".format(r), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        Text(" (${num.format(ok.count)}) · Google Maps", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** 상세 화면의 구글 지도 별점·사진 */
@Composable
fun GoogleSection(vm: TravelViewModel, cityKey: String, p: Place, onSetup: () -> Unit) {
    val context = LocalContext.current
    val key = "$cityKey:${p.id}"
    LaunchedEffect(key, vm.googleKey) { vm.loadGoogle(key, p) }
    val res = vm.google[key]
    SectionTitle("구글 지도 별점")
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable {
                if (vm.googleKey.isEmpty()) onSetup()
                else openUrl(context, (res as? GoogleResult.Ok)?.info?.url?.ifEmpty { null } ?: mapsSearchUrl(p.query))
            }.padding(16.dp),
    ) {
        val sub = MaterialTheme.colorScheme.onSurfaceVariant
        when {
            vm.googleKey.isEmpty() -> {
                Text("별점을 보려면 구글 API 키가 필요해요", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Text("눌러서 도구 탭에서 한 번만 등록하세요. 등록 전에는 아래 '지도' 버튼으로 구글 지도에서 볼 수 있어요", style = MaterialTheme.typography.bodySmall, color = sub)
            }
            res == null -> Text("별점을 불러오는 중…", style = MaterialTheme.typography.bodyMedium, color = sub)
            res is GoogleResult.Error -> Text(res.message, style = MaterialTheme.typography.bodyMedium, color = sub)
            res is GoogleResult.NotFound -> Text("구글 지도에서 찾지 못했어요", style = MaterialTheme.typography.bodyMedium, color = sub)
            res is GoogleResult.Ok -> {
                val r = res.info.rating
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("★", style = MaterialTheme.typography.headlineSmall, color = StarGold)
                    Spacer(Modifier.width(6.dp))
                    Text(if (r == null) "별점 없음" else "%.1f".format(r), style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.width(8.dp))
                    Text("리뷰 ${num.format(res.info.count)}개", style = MaterialTheme.typography.bodyMedium, color = sub)
                }
                Text("Google Maps · ${res.info.name}", style = MaterialTheme.typography.bodySmall, color = sub)
            }
        }
    }
    val photos = (res as? GoogleResult.Ok)?.info?.photos.orEmpty()
    if (photos.isNotEmpty()) Row(Modifier.padding(top = 10.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        photos.forEach { GooglePhotoCard(vm, it) }
    }
}

@Composable
private fun GooglePhotoCard(vm: TravelViewModel, photo: GooglePhoto) {
    val context = LocalContext.current
    var bmp by remember(photo.name) { mutableStateOf(vm.googlePhotos[photo.name]) }
    LaunchedEffect(photo.name) { if (bmp == null) bmp = vm.loadGooglePhoto(photo) }
    Column(Modifier.width(200.dp).clickable(enabled = photo.authorUrl.isNotEmpty()) { openUrl(context, photo.authorUrl) }) {
        Box(Modifier.fillMaxWidth().height(140.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainer)) {
            bmp?.let { Image(it.asImageBitmap(), "구글 지도 사진", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
        }
        Text("사진: ${photo.author} · Google Maps", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
    }
}
