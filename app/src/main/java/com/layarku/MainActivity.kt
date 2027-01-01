package com.layarku

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
            val scheme = if (isSystemInDarkTheme())
                darkColorScheme(primary = Blue, background = Color(0xFF111A2B), surface = Color(0xFF1C273A))
            else lightColorScheme(primary = Blue, background = Color(0xFFF0F6FF), surface = Color.White)
            MaterialTheme(scheme) { App() }
        }
    }
}

@Composable
fun App() {
    val c = MaterialTheme.colorScheme
    val pager = rememberPagerState { 4 }
    val behind = rememberGraphicsLayer()
    Box(Modifier.fillMaxSize()) {
        // Isi direkam supaya bisa dibiaskan oleh kaca di atasnya
        Box(Modifier.fillMaxSize().drawWithContent {
            behind.record { this@drawWithContent.drawContent() }
            drawLayer(behind)
        }.background(c.background)) {
            // Gumpalan warna lembut, biar efek kacanya terlihat
            Box(Modifier.align(Alignment.BottomStart).offset((-60).dp, (-40).dp).size(220.dp)
                .background(Color(0x994FC3F7), RoundedCornerShape(110.dp)))
            Box(Modifier.align(Alignment.BottomEnd).offset(50.dp, (-10).dp).size(180.dp)
                .background(Color(0x99FFB74D), RoundedCornerShape(90.dp)))
            HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 1) { page ->
                when (page) {
                    0 -> HomePage()
                    1 -> ScreenPage()
                    2 -> ColorPage()
                    else -> InfoPage()
                }
            }
        }
        Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Surface(shape = RoundedCornerShape(22.dp), color = c.surface, shadowElevation = 4.dp) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(if (Guard.left > 0) "Kembali otomatis dalam ${Guard.left} detik" else Guard.status,
                        Modifier.weight(1f), fontSize = 13.sp, maxLines = 2, color = c.onSurface)
                    if (Guard.left > 0) Button({ Guard.keep() }) { Text("Simpan") }
                }
            }
            GlassTabBar(listOf("🏠" to "Beranda", "📱" to "Layar", "🎨" to "Warna", "ℹ️" to "Info"), pager, behind)
        }
    }
}