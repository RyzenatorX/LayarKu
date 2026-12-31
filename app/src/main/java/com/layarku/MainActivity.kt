package com.layarku

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.*
import kotlinx.coroutines.*
import rikka.shizuku.Shizuku
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

val Blue = Color(0xFF2AABEE)

var logFile: File? = null

@Synchronized
fun log(msg: String) {
    val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
    runCatching {
        logFile?.let { f ->
            if (f.length() > 100_000) f.writeText(f.readText().takeLast(50_000))
            f.appendText("$time  $msg\n")
        }
    }
}

fun sh(cmd: String): String {
    val result = try {
        val m = Shizuku::class.java.getDeclaredMethod("newProcess",
            Array<String>::class.java, Array<String>::class.java, String::class.java)
        m.isAccessible = true
        val p = m.invoke(null, arrayOf("sh", "-c", "($cmd) 2>&1"), null, null) as Process
        val out = p.inputStream.bufferedReader().readText().trim()
        val code = p.waitFor()
        if (code != 0 || out.startsWith("Error") || "Exception" in out) "GAGAL: $out" else "Berhasil. $out"
    } catch (e: Exception) { "GAGAL: Shizuku belum siap ($e)" }
    log("> $cmd\n$result")
    return result
}

class MainActivity : ComponentActivity() {
    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        logFile = File(filesDir, "log.txt")
        Guard.start(this)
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
    val prefs = LocalContext.current.getSharedPreferences("ui", 0)
    var sat by remember { mutableFloatStateOf(prefs.getFloat("sat", 1f)) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var logs by remember { mutableStateOf("") }
    val context = LocalContext.current
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) scope.launch {
            Guard.status = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)!!.use { it.write(logFile!!.readBytes()) }
                    "Log tersimpan"
                }.getOrElse { log("Simpan log: $it"); "Gagal menyimpan log" }
            }
        }
    }

    fun readLog() {
        scope.launch { logs = withContext(Dispatchers.IO) { runCatching { logFile!!.readText() }.getOrDefault("") } }
    }
    LaunchedEffect(tab) { if (tab == 1) readLog() }

    Box(Modifier.fillMaxSize().background(c.background)) {
        Column(Modifier.fillMaxSize().hazeSource(haze).background(c.background)
            .verticalScroll(rememberScrollState()).statusBarsPadding().navigationBarsPadding()
            .padding(top = 64.dp, bottom = 170.dp, start = 12.dp, end = 12.dp)) {

            if (tab == 1) {
                Section("Log") {
                    Item("Muat ulang") { readLog() }
                    Item("Unduh log") { save.launch("layarku-log.txt") }
                    Item("Hapus log") { runCatching { logFile?.writeText("") }; readLog() }
                    SelectionContainer {
                        Text(logs.takeLast(20000).ifEmpty { "Belum ada log" }, color = c.onSurface, fontSize = 12.sp)
                    }
                }
            } else {
                Section("Layar sekarang") {
                    Text(Guard.info, color = c.onSurface)
                    Item("Muat ulang") { Guard.refresh() }
                }
                Section("Izin") {
                    Item("Beri izin Shizuku") {
                        Guard.status = try {
                            if (Guard.granted()) { Guard.refresh(); "Izin sudah aktif" }
                            else { Shizuku.requestPermission(1); "Izinkan di dialog yang muncul" }
                        } catch (e: Exception) { "Shizuku belum berjalan" }
                    }
                }
                Section("Warna") {
                    Text("Saturasi ${sat.times(100).toInt()}%", color = c.onSurface)
                    Slider(sat, { sat = it }, valueRange = 0f..1f,
                        onValueChangeFinished = {
                            prefs.edit().putFloat("sat", sat).apply()
                            Guard.run("cmd color_display set-saturation ${(sat * 100).toInt()}")
                        })
                }
                Section("Resolusi") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Field(Guard.width, "Lebar", Modifier.weight(1f)) { Guard.width = it }
                        Field(Guard.height, "Tinggi", Modifier.weight(1f)) { Guard.height = it }
                    }
                    Item("Terapkan resolusi") {
                        val w = Guard.width.toIntOrNull() ?: 0
                        val h = Guard.height.toIntOrNull() ?: 0
                        if (w in 320..2160 && h in 640..4800) Guard.risky("size", "${w}x$h")
                        else Guard.status = "Lebar 320-2160, tinggi 640-4800"
                    }
                    Item("Asli") { Guard.resetAll("wm size reset") }
                }
                Section("Kerapatan layar") {
                    // Sisi terpendek minimal 320dp agar UI tetap bisa dipakai
                    val short = minOf(Guard.width.toIntOrNull() ?: 1080, Guard.height.toIntOrNull() ?: 2400)
                    val max = (short / 2f).coerceAtLeast(201f)
                    val dpi = Guard.dpi.coerceIn(200f, max)
                    Text("${dpi.toInt()} DPI", color = c.onSurface)
                    Slider(dpi, { Guard.dpi = it }, valueRange = 200f..max)
                    Item("Terapkan DPI") { Guard.risky("density", "${dpi.toInt()}") }
                }
                Section("Pemulihan") {
                    Item("Kembalikan semua") {
                        sat = 1f
                        prefs.edit().putFloat("sat", 1f).apply()
                        Guard.resetAll("wm size reset && wm density reset && cmd color_display set-saturation 100")
                    }
                }
            }
        }

        Box(Modifier.fillMaxWidth().hazeEffect(haze, glass).statusBarsPadding().height(56.dp).padding(start = 20.dp),
            contentAlignment = Alignment.CenterStart) {
            Text("LayarKu", fontSize = 20.sp, color = c.onSurface)
        }

        Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(12.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).hazeEffect(haze, glass)
                .padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (Guard.left > 0) "Kembali otomatis: ${Guard.left} dtk" else Guard.status,
                    Modifier.weight(1f), color = c.onSurface, fontSize = 13.sp, maxLines = 3)
                if (Guard.left > 0) TextButton({ Guard.keep() }) { Text("Simpan") }
            }
            GlassTabBar(listOf("Layar", "Log"), tab, haze) { tab = it }
        }
    }
}

@Composable
fun Field(value: String, label: String, modifier: Modifier, onChange: (String) -> Unit) {
    OutlinedTextField(value, { onChange(it.filter(Char::isDigit).take(4)) }, modifier, label = { Text(label) },
        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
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