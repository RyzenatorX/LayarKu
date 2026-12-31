package com.layarku

import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import androidx.compose.runtime.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import rikka.shizuku.Shizuku

private const val TOKEN = "/data/local/tmp/layarku_token"
private const val SECONDS = 10

/** Hidup selama proses, jadi timer tidak ikut mati saat Activity dibuat ulang. */
object Guard {
    var status by mutableStateOf("Aktifkan Shizuku, lalu ketuk Beri izin")
    var info by mutableStateOf("Belum dimuat")
    var left by mutableIntStateOf(0)
    var width by mutableStateOf("")
    var height by mutableStateOf("")
    var dpi by mutableFloatStateOf(440f)

    private val scope = MainScope()
    private val mutex = Mutex()
    private var timer: Job? = null
    private var prefs: SharedPreferences? = null

    fun start(context: Context) {
        if (prefs != null) return
        prefs = context.applicationContext.getSharedPreferences("guard", Context.MODE_PRIVATE)
        val old = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            log("CRASH: ${e.stackTraceToString()}"); old?.uncaughtException(t, e)
        }
        Shizuku.addRequestPermissionResultListener { _, result ->
            if (result == PackageManager.PERMISSION_GRANTED) { status = "Izin aktif"; connect() }
            else status = "Izin ditolak"
        }
        Shizuku.addBinderReceivedListenerSticky { connect() }
    }

    fun granted() = runCatching {
        Shizuku.pingBinder() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    private fun connect() {
        if (!granted()) return
        scope.launch {
            // Ada perubahan yang belum dikonfirmasi dari sesi sebelumnya
            mutex.withLock { if (left == 0) restore() }
            refresh()
        }
    }

    private suspend fun exec(cmd: String) = withContext(Dispatchers.IO) { sh(cmd) }
    private fun ok(result: String) = result.startsWith("Berhasil")
    private fun pending() = listOfNotNull(
        prefs?.getString("size", null), prefs?.getString("density", null)
    ).joinToString(" && ")

    fun refresh() {
        scope.launch {
            val out = exec("wm size; wm density")
            info = out.removePrefix("Berhasil. ")
            if (!ok(out)) return@launch
            // Baris Override muncul setelah Physical, jadi ambil yang terakhir
            Regex("size: (\\d+)x(\\d+)").findAll(out).lastOrNull()?.let {
                width = it.groupValues[1]; height = it.groupValues[2]
            }
            Regex("density: (\\d+)").findAll(out).lastOrNull()?.let { dpi = it.groupValues[1].toFloat() }
        }
    }

    fun run(cmd: String) {
        scope.launch { status = mutex.withLock { exec(cmd) } }
    }

    /** kind: "size" atau "density" */
    fun risky(kind: String, value: String) {
        scope.launch {
            mutex.withLock {
                val now = exec("wm $kind")
                if (!ok(now)) { status = now; return@withLock }
                timer?.cancel()
                // Simpan nilai asal hanya sekali, supaya perubahan beruntun tetap bisa dipulihkan
                if (prefs?.contains(kind) != true) {
                    val before = Regex("Override \\w+: ([0-9x]+)").find(now)?.groupValues?.get(1) ?: "reset"
                    prefs?.edit()?.putString(kind, "wm $kind $before")?.commit()
                }
                // Cadangan di sisi shell, jalan walau app mati
                val token = System.currentTimeMillis().toString()
                val armed = exec("echo $token > $TOKEN && { setsid sh -c 'sleep ${SECONDS + 5}; " +
                    "[ \"\$(cat $TOKEN)\" = $token ] && { ${pending()}; }' >/dev/null 2>&1 </dev/null & }")
                if (!ok(armed)) { status = armed; restore(); return@withLock }
                val result = exec("wm $kind $value")
                status = result
                if (!ok(result)) { restore(); return@withLock }
                left = SECONDS
                timer = scope.launch {
                    while (left > 0) { delay(1000); left-- }
                    // Job terpisah, supaya tidak terpotong oleh timer?.cancel()
                    scope.launch { mutex.withLock { restore() }; refresh() }
                }
            }
            refresh()
        }
    }

    private suspend fun disarm() = exec("echo x > $TOKEN")

    private suspend fun restore() {
        val undo = pending()
        if (undo.isEmpty()) return
        val result = exec(undo)
        if (ok(result)) { prefs?.edit()?.clear()?.commit(); disarm(); status = "Dikembalikan" }
        else status = result
        left = 0
    }

    fun keep() {
        scope.launch {
            mutex.withLock {
                if (left == 0) return@withLock
                if (ok(disarm())) {
                    timer?.cancel(); left = 0; prefs?.edit()?.clear()?.commit(); status = "Disimpan"
                }
            }
        }
    }

    fun resetAll(cmd: String) {
        scope.launch {
            mutex.withLock {
                timer?.cancel()
                left = 0
                // Batalkan dulu yang belum dikonfirmasi
                restore()
                // Kalau restore gagal, cadangan shell tetap aktif
                if (pending().isEmpty()) status = exec(cmd)
            }
            refresh()
        }
    }
}