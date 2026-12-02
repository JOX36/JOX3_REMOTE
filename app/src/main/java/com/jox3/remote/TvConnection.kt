package com.jox3.remote

import android.content.Context
import android.util.Base64
import dadb.AdbKeyPair
import dadb.AdbShellPacket
import dadb.AdbShellStream
import dadb.Dadb
import dadb.InstallResult
import dadb.SyncResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okio.source
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File

/** Una app instalada en el TV box. */
data class TvApp(
    val pkg: String,
    val label: String,
    val activity: String?,
    val iconPng: ByteArray?,
    val isTvApp: Boolean,
)

/**
 * Todo lo que habla con el TV box por ADB (Wi‑Fi, puerto 5555).
 * Las llamadas que bloquean se hacen en Dispatchers.IO.
 */
class TvConnection(private val context: Context, val host: String, val port: Int = 5555) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var dadb: Dadb? = null

    // Servidor de teclas (KeyServer) corriendo en el TV.
    @Volatile private var keyStream: AdbShellStream? = null
    private val keyQueue = Channel<String>(Channel.UNLIMITED)

    var model: String = host
        private set

    /** Conecta. Bloquea hasta que en el TV acepten "Permitir depuración" (la primera vez). */
    suspend fun connect() = withContext(Dispatchers.IO) {
        val d = Dadb.create(host, port, keyPair(), connectTimeout = 4000)
        // La primera orden fuerza el saludo y la autorización.
        val ok = shellText(d, "echo ok").trim()
        if (ok != "ok") throw IllegalStateException("El TV respondió algo inesperado: $ok")
        dadb = d
        model = shellText(d, "getprop ro.product.model").trim().ifEmpty { host }
        scope.launch { keyWriterLoop() }
    }

    private fun keyPair(): AdbKeyPair {
        val priv = File(context.filesDir, "adbkey")
        val pub = File(context.filesDir, "adbkey.pub")
        if (!priv.exists() || !pub.exists()) AdbKeyPair.generate(priv, pub)
        return AdbKeyPair.read(priv, pub)
    }

    private fun requireDadb(): Dadb = dadb ?: throw IllegalStateException("No conectado")

    // ---------- Ayudante del TV ----------

    /** Instala o actualiza el ayudante en el TV si hace falta. */
    suspend fun ensureHelper(onStatus: (String) -> Unit) = withContext(Dispatchers.IO) {
        val d = requireDadb()
        val info = shellText(d, "dumpsys package $HELPER_PKG | grep versionCode")
        val installed = Regex("versionCode=(\\d+)").find(info)?.groupValues?.get(1)?.toIntOrNull()
        if (installed == BuildConfig.HELPER_VERSION) return@withContext

        onStatus(if (installed == null) "Instalando el ayudante en el TV…" else "Actualizando el ayudante del TV…")
        val apk = File(context.cacheDir, "tvhelper.apk")
        context.assets.open("tvhelper.apk").use { input -> apk.outputStream().use { input.copyTo(it) } }

        var result = installApk(d, apk)
        if (result is InstallResult.Failure && installed != null) {
            // Firma distinta (compilación de prueba): se quita el viejo y se instala de nuevo.
            shellText(d, "pm uninstall $HELPER_PKG")
            result = installApk(d, apk)
        }
        if (result is InstallResult.Failure) {
            throw IllegalStateException("No se pudo instalar el ayudante: ${result.reason.trim()}")
        }
    }

    private fun installApk(d: Dadb, apk: File): InstallResult {
        if (d.supportsFeature("cmd")) return d.install(apk, "-r")
        // Android viejo: se sube el archivo y se instala con pm.
        val remote = "/data/local/tmp/jox3_tvhelper.apk"
        val push = d.push(apk.source(), remote, 420 /* 0644 */, System.currentTimeMillis())
        if (push is SyncResult.Failure) return InstallResult.Failure(push.reason)
        val out = shellText(d, "pm install -r $remote; rm -f $remote")
        return if (out.contains("Success")) InstallResult.Success else InstallResult.Failure(out)
    }

    // ---------- Teclas ----------

    /** Arranca el servidor de teclas para que cada botón llegue al instante. */
    suspend fun startKeyServer(): Boolean = withContext(Dispatchers.IO) {
        val d = requireDadb()
        keyStream?.let { runCatching { it.close() } }
        keyStream = null
        val cmd = "export CLASSPATH=\$(pm path $HELPER_PKG | head -n 1 | cut -d: -f2); " +
            "exec app_process /system/bin com.jox3.remote.helper.KeyServer"
        val stream = runCatching { d.openShell(cmd) }.getOrNull() ?: return@withContext false
        val ready = CompletableDeferred<Boolean>()
        scope.launch {
            val line = StringBuilder()
            try {
                while (true) {
                    when (val p = stream.read()) {
                        is AdbShellPacket.StdOut -> {
                            for (b in p.payload) {
                                if (b == '\n'.code.toByte()) {
                                    val s = line.toString()
                                    line.clear()
                                    if (s.startsWith("READY")) ready.complete(true)
                                    if (s.startsWith("ERROR") && !ready.isCompleted) ready.complete(false)
                                } else line.append(b.toInt().toChar())
                            }
                        }
                        is AdbShellPacket.StdError -> Unit
                        is AdbShellPacket.Exit -> break
                    }
                }
            } catch (_: Throwable) {
            }
            ready.complete(false)
            if (keyStream === stream) keyStream = null
        }
        val ok = withTimeoutOrNull(10_000) { ready.await() } ?: false
        if (ok) keyStream = stream else runCatching { stream.close() }
        ok
    }

    /** Pulsar y soltar una tecla (KeyEvent.KEYCODE_*). */
    fun key(code: Int) { keyQueue.trySend("k $code") }

    /** Mantener presionada (para pulsación larga). */
    fun keyDown(code: Int) { keyQueue.trySend("d $code") }
    fun keyRepeat(code: Int) { keyQueue.trySend("r $code") }
    fun keyUp(code: Int) { keyQueue.trySend("u $code") }

    fun text(value: String) {
        if (value.isEmpty()) return
        val b64 = Base64.encodeToString(value.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        keyQueue.trySend("t $b64")
    }

    private suspend fun keyWriterLoop() {
        for (msg in keyQueue) {
            val s = keyStream
            val sent = s != null && runCatching { s.write(msg + "\n") }.isSuccess
            if (!sent) {
                keyStream = null
                fallbackKey(msg)
            }
        }
    }

    /** Si el servidor de teclas no está, se usa el comando normal (más lento). */
    private fun fallbackKey(msg: String) {
        val d = dadb ?: return
        val arg = msg.substring(2)
        val cmd = when (msg[0]) {
            'k', 'u' -> "input keyevent $arg"
            't' -> {
                val txt = String(Base64.decode(arg, Base64.DEFAULT), Charsets.UTF_8)
                "input text '" + txt.replace("'", "").replace(" ", "%s") + "'"
            }
            else -> return
        }
        runCatching { shellText(d, cmd) }
    }

    // ---------- Apps ----------

    suspend fun listApps(): List<TvApp> = withContext(Dispatchers.IO) {
        val d = requireDadb()
        val bytes = runCatching {
            shellBytes(d, "content read --uri content://$HELPER_PKG.apps/apps.json")
        }.getOrNull()
        val apps = bytes?.let { parseApps(String(it, Charsets.UTF_8)) }
        if (!apps.isNullOrEmpty()) return@withContext apps.sortedBy { it.label.lowercase() }

        // Sin ayudante: lista simple con el nombre del paquete.
        shellText(d, "pm list packages -3").lines()
            .mapNotNull { it.removePrefix("package:").trim().ifEmpty { null } }
            .map { TvApp(it, it.substringAfterLast('.'), null, null, false) }
            .sortedBy { it.label.lowercase() }
    }

    private fun parseApps(json: String): List<TvApp>? = runCatching {
        val start = json.indexOf('{')
        if (start < 0) return null
        val arr = JSONObject(json.substring(start)).getJSONArray("apps")
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val icon = o.optString("icon", "").takeIf { it.isNotEmpty() }
                ?.let { runCatching { Base64.decode(it, Base64.DEFAULT) }.getOrNull() }
            TvApp(
                pkg = o.getString("pkg"),
                label = o.optString("label", o.getString("pkg")),
                activity = o.optString("activity", "").ifEmpty { null },
                iconPng = icon,
                isTvApp = o.optBoolean("tv", false),
            )
        }
    }.getOrNull()

    suspend fun launch(app: TvApp) = withContext(Dispatchers.IO) {
        val d = requireDadb()
        if (app.activity != null) {
            val out = shellText(d, "am start -n ${app.pkg}/${app.activity}")
            if (!out.contains("Error")) return@withContext
        }
        val out = shellText(d, "monkey -p ${app.pkg} -c android.intent.category.LEANBACK_LAUNCHER 1")
        if (out.contains("No activities found")) {
            shellText(d, "monkey -p ${app.pkg} -c android.intent.category.LAUNCHER 1")
        }
    }

    suspend fun forceStop(pkg: String) = withContext(Dispatchers.IO) {
        shellText(requireDadb(), "am force-stop $pkg")
    }

    suspend fun openSettings() = withContext(Dispatchers.IO) {
        shellText(requireDadb(), "am start -a android.settings.SETTINGS")
    }

    fun close() {
        runCatching { keyStream?.write("q\n") }
        runCatching { keyStream?.close() }
        keyStream = null
        keyQueue.close()
        runCatching { dadb?.close() }
        dadb = null
        scope.cancel()
    }

    // ---------- Shell ----------

    private fun shellText(d: Dadb, cmd: String): String = String(shellBytes(d, cmd), Charsets.UTF_8)

    /** Ejecuta un comando y devuelve la salida como bytes (sin cortar letras con tilde). */
    private fun shellBytes(d: Dadb, cmd: String): ByteArray {
        if (!d.supportsFeature("shell_v2")) {
            d.open("shell:$cmd").use { return it.source.readByteArray() }
        }
        val out = ByteArrayOutputStream()
        d.openShell(cmd).use { s ->
            var done = false
            while (!done) {
                when (val p = s.read()) {
                    is AdbShellPacket.StdOut -> out.write(p.payload)
                    is AdbShellPacket.StdError -> out.write(p.payload)
                    is AdbShellPacket.Exit -> done = true
                }
            }
        }
        return out.toByteArray()
    }

    companion object {
        const val HELPER_PKG = "com.jox3.remote.helper"
    }
}
