package com.layarku

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import rikka.shizuku.Shizuku

@Composable
private fun Page(title: String, hint: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding().verticalScroll(rememberScrollState())
        .navigationBarsPadding().padding(start = 12.dp, end = 12.dp, top = 16.dp, bottom = 170.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(Modifier.padding(start = 8.dp)) {
            Text(title, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onBackground)
            Text(hint, fontSize = 13.sp, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f))
        }
        content()
    }
}

@Composable
private fun CardBox(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column {
        Text(title, Modifier.padding(start = 16.dp, bottom = 6.dp), fontSize = 14.sp, color = Blue)
        Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
        }
    }
}

@Composable
private fun Big(label: String, onClick: () -> Unit) {
    Text(label, Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp),
        fontSize = 16.sp, color = Blue)
}

@Composable
fun HomePage() = Page("LayarKu", "Atur layar HP dengan aman dan mudah.") {
    CardBox("Mulai di sini") {
        Text("Nyalakan aplikasi Shizuku, lalu beri izin.")
        Big("Beri izin") {
            Guard.status = try {
                if (Guard.granted()) { Guard.refresh(); "Izin sudah aktif" }
                else { Shizuku.requestPermission(1); "Izinkan di dialog yang muncul" }
            } catch (e: Exception) { "Shizuku belum berjalan" }
        }
    }
    CardBox("Layar sekarang") {
        Text(Guard.info)
        TextButton({ Guard.refresh() }) { Text("Muat ulang") }
    }
    val prefs = LocalContext.current.getSharedPreferences("ui", 0)
    CardBox("Layar terasa aneh?") {
        Big("Kembalikan seperti semula") {
            Guard.resetAll("wm size reset && wm density reset && cmd color_display set-saturation 100") {
                if (it) prefs.edit().putFloat("sat", 1f).apply()
            }
        }
    }
}

@Composable
fun ScreenPage() = Page("Layar", "Kalau tidak disimpan, kembali otomatis dalam 10 detik.") {
    CardBox("Resolusi") {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NumberField(Guard.width, "Lebar", Modifier.weight(1f)) { Guard.width = it }
            NumberField(Guard.height, "Tinggi", Modifier.weight(1f)) { Guard.height = it }
        }
        Big("Coba resolusi") {
            val w = Guard.width.toIntOrNull() ?: 0
            val h = Guard.height.toIntOrNull() ?: 0
            if (w > 0 && h > 0 && Guard.ratio > 0 &&
                kotlin.math.abs(maxOf(w, h).toFloat() / minOf(w, h) / Guard.ratio - 1) > 0.1f)
                Guard.status = "Rasio beda jauh dari layar asli, bisa gepeng"
            else if (w in 320..2160 && h in 640..4800) Guard.risky("size", "${w}x$h")
            else Guard.status = "Lebar 320-2160, tinggi 640-4800"
        }
        TextButton({ Guard.resetAll("wm size reset") }) { Text("Pakai resolusi asli") }
    }
    CardBox("Ukuran tampilan (DPI)") {
        val max = (Guard.shortSide / 2f).coerceAtLeast(201f)
        val dpi = Guard.dpi.coerceIn(200f, max)
        Text("${dpi.toInt()} DPI. Makin besar angkanya, makin besar tulisannya.")
        Slider(dpi, { Guard.dpi = it }, valueRange = 200f..max)
        Big("Coba ukuran ini") { Guard.risky("density", "${dpi.toInt()}") }
    }
}

@Composable
private fun NumberField(value: String, label: String, modifier: Modifier, onChange: (String) -> Unit) {
    OutlinedTextField(value, { onChange(it.filter(Char::isDigit).take(4)) }, modifier, label = { Text(label) },
        singleLine = true, shape = RoundedCornerShape(16.dp),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
}

@Composable
fun ColorPage() = Page("Warna", "Geser ke kiri supaya warna lebih kalem.") {
    val prefs = LocalContext.current.getSharedPreferences("ui", 0)
    var sat by remember { mutableFloatStateOf(prefs.getFloat("sat", 1f)) }
    LaunchedEffect(Guard.status) { sat = prefs.getFloat("sat", 1f) }
    CardBox("Saturasi: ${(sat * 100).toInt()}%") {
        Slider(sat, { sat = it }, onValueChangeFinished = {
            val value = sat
            Guard.run("cmd color_display set-saturation ${(value * 100).toInt()}") {
                if (it) prefs.edit().putFloat("sat", value).apply()
                sat = prefs.getFloat("sat", 1f)
            }
        })
        Text("0% membuat layar hitam putih.", fontSize = 13.sp)
    }
}

@Composable
fun InfoPage() = Page("Info", "Tentang aplikasi dan catatan aktivitas.") {
    val context = LocalContext.current
    val links = LocalUriHandler.current
    CardBox("LayarKu") {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Image(painterResource(R.drawable.icon), "Ikon LayarKu", Modifier.size(64.dp).clip(RoundedCornerShape(18.dp)))
            Text("Developer: kenzx\nTelegram: @RyzenatorX")
        }
        Big("Chat di Telegram") {
            runCatching { links.openUri("https://t.me/RyzenatorX") }.onFailure { Guard.status = "Tidak bisa membuka Telegram" }
        }
    }
    var logs by remember { mutableStateOf<String?>(null) }
    fun read() = runCatching { logFile!!.readText().takeLast(8000) }.getOrDefault("")
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) Guard.status = runCatching {
            context.contentResolver.openOutputStream(uri)!!.use { it.write(logFile!!.readBytes()) }
            "Log tersimpan"
        }.getOrDefault("Gagal menyimpan log")
    }
    CardBox("Catatan (log)") {
        Row {
            TextButton({ logs = if (logs == null) read() else null }) { Text(if (logs == null) "Lihat" else "Tutup") }
            TextButton({ save.launch("layarku-log.txt") }) { Text("Unduh") }
            TextButton({ runCatching { logFile?.writeText("") }; logs = null }) { Text("Hapus") }
        }
        logs?.let { Text(it.ifEmpty { "Belum ada catatan" }, fontSize = 12.sp) }
    }
}