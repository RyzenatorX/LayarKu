package com.layarku

import android.content.pm.PackageManager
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
    runCatching { logFile?.appendText("$time  $msg\n") }
}

fun sh(cmd: String): String {
    val result = try {
        val m = Shizuku::class.java.getDeclaredMethod("newProcess",
            Array<String>::class.java, Array<String>::class.java, String::class.java)
        m.isAccessible = true
        val p = m.invoke(null, arrayOf("sh", "-c", "($cmd) 2>&1"), null, null) as Process
        val out = p.inputStream.bufferedReader().readText().trim()
        val code = p.waitFor()
        if (code != 0 || "Error" in out || "Exception" in out) "GAGAL: $out" else "Berhasil. $out"
    } catch (e: Exception) { "GAGAL: Shizuku belum siap ($e)" }
    log("> $cmd\n$result")
    return result
}

class MainActivity : ComponentActivity() {
    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        logFile = File(filesDir, "log.txt")
        val old = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e -> log("CRASH: ${e.stackTraceToString()}"); old?.uncaughtException(t, e) }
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
    var width by remember { mutableStateOf("1080") }
    var height by remember { mutableStateOf("2400") }
    var info by remember { mutableStateOf("Ketuk Muat ulang") }
    var tab by remember { mutableIntStateOf(0) }
    var logs by remember { mutableStateOf("") }
    val context = LocalContext.current
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) status = runCatching {
            context.contentResolver.openOutputStream(uri)!!.use { it.write(logs.toByteArray()) }
            "Log tersimpan"
        }.getOrElse { log("Simpan log: $it"); "Gagal menyimpan log" }
    }
    var revert by remember { mutableStateOf<Job?>(null) }
    var left by remember { mutableIntStateOf(0) }

    fun refresh() { scope.launch { info = withContext(Dispatchers.IO) { sh("wm size; wm density") } } }
    fun readLog() { logs = runCatching { logFile!!.readText() }.getOrDefault("") }
    fun run(cmd: String) { scope.launch { status = withContext(Dispatchers.IO) { sh(cmd) }; refresh() } }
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
            .padding(top = 64.dp, bottom = 150.dp, start = 12.dp, end = 12.dp)) {

            if (tab == 1) {
                Section("Log") {
                    Item("Muat ulang") { readLog() }
                    Item("Unduh log") { readLog(); save.launch("layarku-log.txt") }
                    Item("Hapus log") { runCatching { logFile?.writeText("") }; readLog() }
                    SelectionContainer {
                        Text(logs.takeLast(20000).ifEmpty { "Belum ada log" }, color = c.onSurface, fontSize = 12.sp)
                    }
                }
            } else {
                Section("Layar sekarang") {
                    Text(info, color = c.onSurface)
                    Item("Muat ulang") { refresh() }
                }
                Section("Izin") {
                    Item("Beri izin Shizuku") {
                        status = try {
                            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) "Izin sudah aktif"
                            else { Shizuku.requestPermission(1); "Izinkan di dialog yang muncul" }
                        } catch (e: Exception) { "Shizuku belum berjalan" }
                    }
                }
                Section("Warna") {
                    Text("Saturasi ${sat.times(100).toInt()}%", color = c.onSurface)
                    Slider(sat, { sat = it }, valueRange = 0f..1f,
                        onValueChangeFinished = { run("cmd color_display set-saturation ${(sat * 100).toInt()}") })
                }
                Section("Resolusi") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Field(width, "Lebar", Modifier.weight(1f)) { width = it }
                        Field(height, "Tinggi", Modifier.weight(1f)) { height = it }
                    }
                    Item("Terapkan resolusi") {
                        val w = width.toIntOrNull() ?: 0
                        val h = height.toIntOrNull() ?: 0
                        if (w in 320..2160 && h in 640..4800) risky("wm size ${w}x$h", "wm size reset")
                        else status = "Lebar 320-2160, tinggi 640-4800"
                    }
                    Item("Asli") { revert?.cancel(); left = 0; run("wm size reset") }
                }
                Section("Kerapatan layar") {
                    Text("${dpi.toInt()} DPI", color = c.onSurface)
                    Slider(dpi, { dpi = it }, valueRange = 200f..1000f)
                    Item("Terapkan DPI") { risky("wm density ${dpi.toInt()}", "wm density reset") }
                }
                Section("Pemulihan") {
                    Item("Kembalikan semua") {
                        revert?.cancel(); left = 0; sat = 1f
                        run("wm size reset; wm density reset; cmd color_display set-saturation 100")
                    }
                }
            }
        }

        Box(Modifier.fillMaxWidth().hazeEffect(haze, glass).statusBarsPadding().height(56.dp).padding(start = 20.dp),
            contentAlignment = Alignment.CenterStart) {
            Text("LayarKu", fontSize = 20.sp, color = c.onSurface)
        }

        Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(12.dp).fillMaxWidth()
            .clip(RoundedCornerShape(28.dp)).hazeEffect(haze, glass)
            .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(28.dp))
            .padding(horizontal = 16.dp, vertical = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (left > 0) "Kembali otomatis: $left dtk" else status, Modifier.weight(1f),
                    color = c.onSurface, fontSize = 13.sp, maxLines = 3)
                if (left > 0) TextButton({ revert?.cancel(); left = 0 }) { Text("Simpan") }
            }
            Row {
                listOf("Layar", "Log").forEachIndexed { i, name ->
                    TextButton({ tab = i; if (i == 1) readLog() }, Modifier.weight(1f)) {
                        Text(name, color = if (tab == i) Blue else c.onSurface)
                    }
                }
            }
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
}y
