package com.kanka.app

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

private const val KANKA_PREFS = "kanka_local_store"
private const val KEY_BLOKLAR = "kanka_aksam_bloklari_v1"
private const val KEY_NOT = "kanka_hizli_not_v1"

private const val ODAK_SANIYE = 25 * 60
private const val KISA_MOLA_SANIYE = 5 * 60
private const val UZUN_MOLA_SANIYE = 15 * 60

private val KANKA_KATEGORILER = listOf(
    "Genel",
    "Matematik",
    "Fizik",
    "Kimya",
    "Türkçe",
    "Tekrar"
)

private val KANKA_FILTRELER = listOf("Tümü") + KANKA_KATEGORILER

data class DersBlok(
    val id: String,
    val konu: String,
    val kategori: String,
    val saat: String,
    val notMetni: String,
    val tamamlandi: Boolean
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            KankaTema {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color(0xFF0F172A)
                ) {
                    KankaEkrani()
                }
            }
        }
    }
}

@Composable
fun KankaTema(content: @Composable () -> Unit) {
    val renkler = darkColorScheme(
        primary = Color(0xFF38BDF8),
        onPrimary = Color(0xFF082F49),
        background = Color(0xFF0F172A),
        surface = Color(0xFF1E293B),
        onSurface = Color(0xFFF8FAFC),
        surfaceVariant = Color(0xFF273549),
        onSurfaceVariant = Color(0xFF94A3B8),
        error = Color(0xFFEF4444)
    )
    MaterialTheme(colorScheme = renkler, content = content)
}

@Composable
fun KankaEkrani() {
    val context = LocalContext.current
    var bloklar by remember { mutableStateOf(bloklariYukle(context)) }
    var hizliNot by remember { mutableStateOf(notuYukle(context)) }

    var konuGirdisi by remember { mutableStateOf("") }
    var seciliKategori by remember { mutableStateOf("Genel") }
    var aktifFiltre by remember { mutableStateOf("Tümü") }
    var saatGirdisi by remember { mutableStateOf("") }
    var notGirdisi by remember { mutableStateOf("") }
    var seciliSekme by remember { mutableIntStateOf(0) }

    // Pomodoro sayacı (tamamen yerel)
    var toplamSaniye by remember { mutableIntStateOf(ODAK_SANIYE) }
    var kalanSaniye by remember { mutableIntStateOf(ODAK_SANIYE) }
    var calisiyor by remember { mutableStateOf(false) }
    var modAdi by remember { mutableStateOf("Odak (25 dk)") }
    var bitenTur by remember { mutableIntStateOf(0) }

    LaunchedEffect(calisiyor, kalanSaniye) {
        if (calisiyor && kalanSaniye > 0) {
            delay(1000L)
            kalanSaniye -= 1
            if (kalanSaniye == 0) {
                calisiyor = false
                if (modAdi.startsWith("Odak")) {
                    bitenTur += 1
                }
            }
        }
    }

    fun modSec(yeniAd: String, saniye: Int) {
        calisiyor = false
        modAdi = yeniAd
        toplamSaniye = saniye
        kalanSaniye = saniye
    }

    val gorunenBloklar = remember(bloklar, aktifFiltre) {
        if (aktifFiltre == "Tümü") bloklar
        else bloklar.filter { it.kategori == aktifFiltre }
    }

    val bitenSayisi = remember(bloklar) { bloklar.count { it.tamamlandi } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        // Üst Başlık
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Kanka",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFF8FAFC)
                )
                Text(
                    text = "Çevrimdışı • Yerel Kayıt • İzin Yok",
                    fontSize = 12.sp,
                    color = Color(0xFF94A3B8)
                )
            }
            if (seciliSekme == 0 && bitenSayisi > 0) {
                TextButton(
                    onClick = {
                        bloklar = bloklar.filterNot { it.tamamlandi }
                        bloklariKaydet(context, bloklar)
                    }
                ) {
                    Text("Bitenleri Sil", color = Color(0xFFEF4444), fontSize = 12.sp)
                }
            }
        }

        // Sekmeler: Akşam / Hızlı Not / Pomodoro
        ScrollableTabRow(
            selectedTabIndex = seciliSekme,
            edgePadding = 0.dp,
            containerColor = Color(0xFF1E293B),
            contentColor = Color(0xFF38BDF8),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 14.dp)
        ) {
            Tab(
                selected = seciliSekme == 0,
                onClick = { seciliSekme = 0 },
                text = { Text("Akşam ($bitenSayisi/${bloklar.size})") }
            )
            Tab(
                selected = seciliSekme == 1,
                onClick = { seciliSekme = 1 },
                text = { Text("Hızlı Not") }
            )
            Tab(
                selected = seciliSekme == 2,
                onClick = { seciliSekme = 2 },
                text = { Text("Pomodoro") }
            )
        }

        when (seciliSekme) {
            0 -> {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = konuGirdisi,
                                onValueChange = { konuGirdisi = it },
                                label = { Text("Ders / Konu") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = saatGirdisi,
                                onValueChange = { saatGirdisi = it },
                                label = { Text("Saat") },
                                singleLine = true,
                                placeholder = { Text("20:30") },
                                modifier = Modifier.width(104.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                        ) {
                            KANKA_KATEGORILER.forEach { kat ->
                                FilterChip(
                                    selected = seciliKategori == kat,
                                    onClick = { seciliKategori = kat },
                                    label = { Text(kat, fontSize = 12.sp) }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = notGirdisi,
                            onValueChange = { notGirdisi = it },
                            label = { Text("Kısa not veya hedef (isteğe bağlı)") },
                            maxLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = {
                                val konu = konuGirdisi.trim()
                                if (konu.isNotEmpty()) {
                                    val yeniBlok = DersBlok(
                                        id = System.currentTimeMillis().toString(),
                                        konu = konu,
                                        kategori = seciliKategori,
                                        saat = saatGirdisi.trim(),
                                        notMetni = notGirdisi.trim(),
                                        tamamlandi = false
                                    )
                                    bloklar = listOf(yeniBlok) + bloklar
                                    bloklariKaydet(context, bloklar)
                                    konuGirdisi = ""
                                    saatGirdisi = ""
                                    notGirdisi = ""
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Kanka Programına Ekle", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (bloklar.isNotEmpty()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(bottom = 10.dp)
                    ) {
                        KANKA_FILTRELER.forEach { filtre ->
                            FilterChip(
                                selected = aktifFiltre == filtre,
                                onClick = { aktifFiltre = filtre },
                                label = { Text(filtre, fontSize = 12.sp) }
                            )
                        }
                    }
                }

                if (gorunenBloklar.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 36.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (bloklar.isEmpty()) {
                                "Kanka'da henüz akşam ders bloğu yok.\nYukarıdan ilk konunu ekleyebilirsin."
                            } else {
                                "$aktifFiltre kategorisinde blok bulunamadı."
                            },
                            color = Color(0xFF94A3B8),
                            fontSize = 14.sp
                        )
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(gorunenBloklar, key = { it.id }) { blok ->
                            DersBlokKarti(
                                blok = blok,
                                onToggle = {
                                    bloklar = bloklar.map {
                                        if (it.id == blok.id) it.copy(tamamlandi = !it.tamamlandi) else it
                                    }
                                    bloklariKaydet(context, bloklar)
                                },
                                onDelete = {
                                    bloklar = bloklar.filterNot { it.id == blok.id }
                                    bloklariKaydet(context, bloklar)
                                }
                            )
                        }
                    }
                }
            }

            1 -> {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(14.dp)
                    ) {
                        OutlinedTextField(
                            value = hizliNot,
                            onValueChange = {
                                hizliNot = it
                                notuKaydet(context, it)
                            },
                            label = { Text("Akşam not defteri") },
                            placeholder = { Text("Kısa özetler, formüller veya yarınki hedefler...") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Yalnızca bu cihazda saklanır",
                                fontSize = 12.sp,
                                color = Color(0xFF94A3B8)
                            )
                            Text(
                                text = "${hizliNot.length} karakter",
                                fontSize = 12.sp,
                                color = Color(0xFF94A3B8)
                            )
                        }
                    }
                }
            }

            else -> {
                val dk = kalanSaniye / 60
                val sn = kalanSaniye % 60
                val sureYazisi = String.format("%02d:%02d", dk, sn)
                val ilerleme = if (toplamSaniye > 0) {
                    kalanSaniye.toFloat() / toplamSaniye.toFloat()
                } else 0f

                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = modAdi,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF38BDF8)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = sureYazisi,
                            fontSize = 52.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFF8FAFC)
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        LinearProgressIndicator(
                            progress = { ilerleme },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp),
                            color = Color(0xFF38BDF8),
                            trackColor = Color(0xFF273549)
                        )
                        Spacer(modifier = Modifier.height(20.dp))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Button(
                                onClick = {
                                    if (kalanSaniye == 0) kalanSaniye = toplamSaniye
                                    calisiyor = !calisiyor
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(if (calisiyor) "Duraklat" else "Başlat")
                            }
                            OutlinedButton(
                                onClick = {
                                    calisiyor = false
                                    kalanSaniye = toplamSaniye
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Sıfırla")
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            FilterChip(
                                selected = modAdi.startsWith("Odak"),
                                onClick = { modSec("Odak (25 dk)", ODAK_SANIYE) },
                                label = { Text("25 dk") }
                            )
                            FilterChip(
                                selected = modAdi.startsWith("Kısa"),
                                onClick = { modSec("Kısa Mola (5 dk)", KISA_MOLA_SANIYE) },
                                label = { Text("5 dk") }
                            )
                            FilterChip(
                                selected = modAdi.startsWith("Uzun"),
                                onClick = { modSec("Uzun Mola (15 dk)", UZUN_MOLA_SANIYE) },
                                label = { Text("15 dk") }
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "Tamamlanan odak turu: $bitenTur",
                            fontSize = 13.sp,
                            color = Color(0xFF94A3B8)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun DersBlokKarti(
    blok: DersBlok,
    onToggle: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (blok.tamamlandi) Color(0xFF172033) else Color(0xFF273549)
        ),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Checkbox(
                        checked = blok.tamamlandi,
                        onCheckedChange = { onToggle() }
                    )
                    Column {
                        Text(
                            text = blok.konu,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (blok.tamamlandi) Color(0xFF94A3B8) else Color(0xFFF8FAFC),
                            textDecoration = if (blok.tamamlandi) TextDecoration.LineThrough else TextDecoration.None
                        )
                        Text(
                            text = blok.kategori,
                            fontSize = 11.sp,
                            color = Color(0xFF94A3B8)
                        )
                    }
                }
                if (blok.saat.isNotEmpty()) {
                    Surface(
                        color = Color(0x2438BDF8),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = blok.saat,
                            color = Color(0xFF38BDF8),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
            if (blok.notMetni.isNotEmpty()) {
                Text(
                    text = blok.notMetni,
                    fontSize = 13.sp,
                    color = Color(0xFFCBD5E1),
                    modifier = Modifier.padding(start = 12.dp, end = 8.dp, top = 6.dp)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onDelete) {
                    Text("Sil", color = Color(0xFFEF4444), fontSize = 12.sp)
                }
            }
        }
    }
}

private fun bloklariYukle(context: Context): List<DersBlok> {
    val prefs = context.getSharedPreferences(KANKA_PREFS, Context.MODE_PRIVATE)
    val raw = prefs.getString(KEY_BLOKLAR, "[]") ?: "[]"
    val liste = mutableListOf<DersBlok>()
    return try {
        val arr = JSONArray(raw)
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            liste.add(
                DersBlok(
                    id = obj.optString("id"),
                    konu = obj.optString("konu"),
                    kategori = obj.optString("kategori", "Genel"),
                    saat = obj.optString("saat"),
                    notMetni = obj.optString("notMetni"),
                    tamamlandi = obj.optBoolean("tamamlandi", false)
                )
            )
        }
        liste
    } catch (_: Exception) {
        emptyList()
    }
}

private fun bloklariKaydet(context: Context, bloklar: List<DersBlok>) {
    val arr = JSONArray()
    bloklar.forEach { b ->
        val obj = JSONObject()
        obj.put("id", b.id)
        obj.put("konu", b.konu)
        obj.put("kategori", b.kategori)
        obj.put("saat", b.saat)
        obj.put("notMetni", b.notMetni)
        obj.put("tamamlandi", b.tamamlandi)
        arr.put(obj)
    }
    context.getSharedPreferences(KANKA_PREFS, Context.MODE_PRIVATE)
        .edit()
        .putString(KEY_BLOKLAR, arr.toString())
        .apply()
}

private fun notuYukle(context: Context): String {
    return context.getSharedPreferences(KANKA_PREFS, Context.MODE_PRIVATE)
        .getString(KEY_NOT, "") ?: ""
}

private fun notuKaydet(context: Context, metin: String) {
    context.getSharedPreferences(KANKA_PREFS, Context.MODE_PRIVATE)
        .edit()
        .putString(KEY_NOT, metin)
        .apply()
}
