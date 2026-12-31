package com.layarku

import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.*
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.*
import kotlinx.coroutines.*
import rikka.shizuku.Shizuku

val Blue = Color(0xFF2AABEE)

fun sh(cmd: String): String = try {
    val m = Shizuku::class.java.getDeclaredMethod("newProcess",
        Array<String>::class.java, Array<String>::class.java, String::class.java)
    m.isAccessible = true
    val p = m.invoke(null, arrayOf("sh", "-c", "$cmd 2>&1"), null, null) as Process
    val out = p.inputStream.bufferedReader().readText()
    val code = p.waitFor()
    if (code == 0) "Perintah terkirim. $out" else "Gagal: $out"
} catch (e: Exception) { "Shizuku belum siap atau belum diizinkan" }

class MainActivity : ComponentActivity() {
    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        enableEdgeToEdge()
        setContent {
            val dark = isSystemInDarkTheme()
            val scheme = if (dark) darkColorScheme(primary = Blue, background = Color(0xFF0E1621), surface = Color(0xFF17212B))
                else lightColorScheme(primary = Blue, background = Color(0xFFEFF3F8), surface = Color.White)
            MaterialTheme(scheme) { Screen() }
        }
    }
}

@Composable
fun Screen() {
    val c = MaterialTheme.colorScheme
    val haze = remember { HazeState() }
    val glass = HazeStyle(backgroundColor = c.background, tint = HazeTint(c.surface.copy(alpha = 0.6f)), blurRadius = 24.dp)
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("Aktifkan Shizuku, lalu ketuk Beri izin") }
    var sat by remember { mutableFloatStateOf(1f) }
    var dpi by remember { mutableFloatStateOf(440f) }
    var revert by remember { mutableStateOf<Job?>(null) }
    var left by remember { mutableIntStateOf(0) }

    fun run(cmd: String) { scope.launch { status = withContext(Dispatchers.IO) { sh(cmd) } } }
    fun risky(apply: String, undo: String) {
        revert?.cancel()
        run(apply)
        revert = scope.launch {
            for (i in 10 downTo 1) { left = i; delay(1000) }
            left = 0; run(undo)
        }
    }

    Box(Modifier.fillMaxSize().background(c.background)) {
        Column(Modifier.fillMaxSize().hazeSource(haze).background(c.background)
            .verticalScroll(rememberScrollState()).statusBarsPadding().navigationBarsPadding()
            .padding(top = 64.dp, bottom = 100.dp, start = 12.dp, end = 12.dp)) {

            Section("Izin") {
                Item("Beri izin Shizuku") {
                    status = try {
                        if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) "Izin sudah aktif"
                        else { Shizuku.requestPermission(1); "Izinkan di dialog yang muncul" }
                    } catch (e: Exception) { "Shizuku belum berjalan" }
                }
            }
            Section("Warna") {
                Text("Saturasi ${"%.1f".format(java.util.Locale.US, sat)}", color = c.onSurface)
                Slider(sat, { sat = it }, valueRange = 0f..2f,
                    onValueChangeFinished = { run("service call SurfaceFlinger 1022 f ${"%.2f".format(java.util.Locale.US, sat)}") })
            }
            Section("Resolusi") {
                Item("720 × 1600") { risky("wm size 720x1600", "wm size reset") }
                Item("900 × 2000") { risky("wm size 900x2000", "wm size reset") }
                Item("Asli") { revert?.cancel(); left = 0; run("wm size reset") }
            }
            Section("Kerapatan layar") {
                Text("${dpi.toInt()} DPI", color = c.onSurface)
                Slider(dpi, { dpi = it }, valueRange = 320f..520f)
                Item("Terapkan DPI") { risky("wm density ${dpi.toInt()}", "wm density reset") }
            }
            Section("Pemulihan") {
                Item("Kembalikan semua") {
                    revert?.cancel(); left = 0; sat = 1f
                    run("wm size reset; wm density reset; service call SurfaceFlinger 1022 f 1.0")
                }
            }
        }

        Box(Modifier.fillMaxWidth().hazeEffect(haze, glass).statusBarsPadding().height(56.dp).padding(start = 20.dp),
            contentAlignment = Alignment.CenterStart) {
            Text("LayarKu", fontSize = 20.sp, color = c.onSurface)
        }

        Row(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp).fillMaxWidth()
            .clip(RoundedCornerShape(28.dp)).hazeEffect(haze, glass)
            .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(28.dp))
            .padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (left > 0) "Kembali otomatis: $left dtk" else status, Modifier.weight(1f),
                color = c.onSurface, fontSize = 13.sp, maxLines = 3)
            if (left > 0) TextButton({ revert?.cancel(); left = 0 }) { Text("Simpan") }
        }
    }
}

@Composable
fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Text(title, Modifier.padding(start = 16.dp, top = 16.dp, bottom = 6.dp), color = Blue, fontSize = 14.sp)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
        .background(MaterialTheme.colorScheme.surface).padding(horizontal = 16.dp, vertical = 6.dp), content = content)
}

@Composable
fun Item(label: String, onClick: () -> Unit) {
    Text(label, Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 14.dp),
        color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp)
}
