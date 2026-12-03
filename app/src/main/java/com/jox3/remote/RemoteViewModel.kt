package com.jox3.remote

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Phase { Desconectado, Conectando, Conectado }

class RemoteViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = app.getSharedPreferences("remote", Context.MODE_PRIVATE)
    private val store = Devices(prefs)

    /** TV box guardados (con su nombre). */
    var devices by mutableStateOf(store.all())
        private set

    /** IP del TV box conectado ahora. */
    var currentHost by mutableStateOf("")
        private set

    fun titleFor(host: String): String = devices.firstOrNull { it.host == host }?.title ?: host

    fun rename(host: String, name: String) {
        devices = store.rename(host, name)
        if (host == currentHost) deviceName = titleFor(host)
    }

    fun forget(host: String) {
        devices = store.forget(host)
        if (host == lastHost && phase != Phase.Conectado) prefs.edit().remove("last_host").apply()
    }

    var phase by mutableStateOf(Phase.Desconectado)
        private set
    var status by mutableStateOf("")
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var deviceName by mutableStateOf("")
        private set
    var fastKeys by mutableStateOf(false)
        private set

    var found by mutableStateOf<List<String>>(emptyList())
        private set
    var scanning by mutableStateOf(false)
        private set
    var scanProgress by mutableIntStateOf(0)
        private set

    var apps by mutableStateOf<List<TvApp>>(emptyList())
        private set
    var loadingApps by mutableStateOf(false)
        private set

    private var hidden by mutableStateOf(prefs.getStringSet("hidden", emptySet())!!.toSet())
    private var shown by mutableStateOf(prefs.getStringSet("shown", emptySet())!!.toSet())

    /** Pantallas internas del sistema que no son apps de verdad (p. ej. «SdtRcuUpgradeActivity»). */
    private fun looksLikeJunk(app: TvApp) =
        Regex("^[A-Za-z0-9_]*Activity$").matches(app.label) || app.label == app.pkg

    fun isHidden(app: TvApp): Boolean =
        app.pkg in hidden || (looksLikeJunk(app) && app.pkg !in shown)

    fun setHidden(app: TvApp, hide: Boolean) {
        hidden = if (hide) hidden + app.pkg else hidden - app.pkg
        shown = if (hide) shown - app.pkg else shown + app.pkg
        prefs.edit().putStringSet("hidden", hidden).putStringSet("shown", shown).apply()
    }

    val lastHost: String get() = prefs.getString("last_host", "") ?: ""

    /** Pestaña abierta (Control, Puntero, Apps); se conserva al reconectar. */
    var tab by mutableIntStateOf(0)
    /** Cambia con cada conexión nueva, para que el puntero se vuelva a preparar. */
    var connId by mutableIntStateOf(0)
        private set
    var reconnecting by mutableStateOf(false)
        private set

    private var conn: TvConnection? = null
    private var checkJob: Job? = null
    private var connectJob: Job? = null

    // ---------- Actualizaciones ----------
    var update by mutableStateOf<UpdateInfo?>(null)
        private set
    var updateProgress by mutableStateOf<Int?>(null)
        private set
    var updateNote by mutableStateOf<String?>(null)
        private set
    private var pendingApk: java.io.File? = null


    fun checkUpdate(manual: Boolean) {
        viewModelScope.launch {
            val info = runCatching { Updater.check() }.getOrNull()
            if (info != null) update = info
            else if (manual) updateNote = "Ya tienes la versión más reciente."
        }
    }

    fun startUpdate() {
        val info = update ?: return
        if (updateProgress != null) return
        updateProgress = 0
        viewModelScope.launch {
            runCatching { Updater.download(getApplication(), info) { updateProgress = it } }
                .onSuccess { apk ->
                    pendingApk = apk
                    updateProgress = null
                    install()
                }
                .onFailure {
                    updateProgress = null
                    updateNote = "No se pudo descargar: ${it.message}"
                }
        }
    }

    private fun install() {
        val apk = pendingApk ?: return
        val ctx = getApplication<Application>()
        if (!Updater.canInstall(ctx)) {
            updateNote = "Activa «Permitir de esta fuente» para JOX3 Remote y vuelve a la app: la instalación sigue sola."
            Updater.openInstallPermission(ctx)
            return
        }
        pendingApk = null
        update = null
        Updater.install(ctx, apk)
    }

    /** Al volver de los ajustes del permiso, sigue con la instalación. */
    fun onResume() {
        checkAlive()
        if (pendingApk != null && Updater.canInstall(getApplication())) {
            updateNote = null
            install()
        }
    }

    fun dismissUpdate() { update = null }
    fun clearUpdateNote() { updateNote = null }

    /**
     * Conecta con el TV. Con [quiet] (reconexión al volver a la app) se queda en la
     * pantalla del control y solo muestra «Reconectando…».
     */
    fun connect(host: String, quiet: Boolean = false) {
        val h = host.trim()
        if (h.isEmpty()) return
        connectJob?.cancel()
        conn?.close()
        conn = null
        cursorReady = null
        error = null
        if (quiet) {
            reconnecting = true
        } else {
            phase = Phase.Conectando
        }
        status = "Conectando con $h…\nSi en el TV aparece «¿Permitir depuración?», marca «Permitir siempre» y dale Aceptar."
        connectJob = viewModelScope.launch {
            val c = TvConnection(getApplication(), h)
            try {
                if (!withContext(Dispatchers.IO) { NetworkScanner.isOpen(h, c.port, 2500) }) {
                    throw IllegalStateException(
                        "No responde $h. Revisa que el TV box esté encendido, en la misma red Wi‑Fi " +
                            "y con la «Depuración USB» activada en Opciones para desarrolladores."
                    )
                }
                c.connect()
                c.onLost = { viewModelScope.launch { if (conn === c && !reconnecting) reconnect() } }
                conn = c
                prefs.edit().putString("last_host", h).apply()
                devices = store.remember(h, c.model)
                currentHost = h
                deviceName = titleFor(h)
                runCatching { c.ensureHelper { status = it } }
                    .onFailure { error = it.message }
                status = "Preparando el control…"
                fastKeys = c.startKeyServer()
                phase = Phase.Conectado
                status = ""
                reconnecting = false
                connId++
                if (!quiet || apps.isEmpty()) refreshApps()
            } catch (e: Throwable) {
                c.close()
                if (conn === c) conn = null
                phase = Phase.Desconectado
                status = ""
                reconnecting = false
                if (e !is kotlinx.coroutines.CancellationException) {
                    error = if (quiet) "Se perdió la conexión con el TV y no se pudo recuperar. ${e.message ?: ""}".trim()
                    else e.message ?: e.toString()
                }
            }
        }
    }

    private fun reconnect() {
        if (lastHost.isNotEmpty()) connect(lastHost, quiet = true)
    }

    /** Al volver a la app: si la conexión se cayó mientras estaba en segundo plano, reconecta sola. */
    private fun checkAlive() {
        val c = conn ?: return
        if (phase != Phase.Conectado || reconnecting || checkJob?.isActive == true) return
        checkJob = viewModelScope.launch {
            if (!c.isAlive() && conn === c) reconnect()
        }
    }

    fun cancelConnect() {
        connectJob?.cancel()
        phase = Phase.Desconectado
        status = ""
    }

    fun disconnect(forget: Boolean = false) {
        cursorReady = null
        conn?.close()
        conn = null
        apps = emptyList()
        phase = Phase.Desconectado
        if (forget) prefs.edit().remove("last_host").apply()
    }

    fun scan() {
        if (scanning) return
        scanning = true
        scanProgress = 0
        error = null
        viewModelScope.launch {
            val list = NetworkScanner.scan(getApplication()) { scanProgress = it }
            found = list
            scanning = false
            if (list.isEmpty()) {
                error = "No encontré ningún TV box con la depuración activada en esta red."
            }
        }
    }

    fun key(code: Int) = conn?.key(code)
    fun keyDown(code: Int) = conn?.keyDown(code)
    fun keyRepeat(code: Int) = conn?.keyRepeat(code)
    fun keyUp(code: Int) = conn?.keyUp(code)
    fun sendText(text: String) = conn?.text(text)

    // ---------- Puntero ----------
    var cursorReady by mutableStateOf<Boolean?>(null)   // null = preparando
        private set

    fun startCursor() {
        val c = conn ?: return
        if (cursorReady == true) return
        cursorReady = null
        viewModelScope.launch {
            cursorReady = runCatching { c.startCursor() }.getOrDefault(false)
        }
    }

    fun cursorMove(dx: Float, dy: Float) = conn?.cursorMove(dx, dy)
    fun cursorClick() = conn?.cursorClick()
    fun cursorLongClick() = conn?.cursorLongClick()
    fun cursorScroll(dy: Float) = conn?.cursorScroll(dy)
    fun cursorHide() = conn?.cursorHide()

    fun refreshApps() {
        val c = conn ?: return
        loadingApps = true
        viewModelScope.launch {
            runCatching { c.listApps() }
                .onSuccess { apps = it }
                .onFailure { error = "No pude leer las apps: ${it.message}" }
            loadingApps = false
        }
    }

    fun launch(app: TvApp) {
        val c = conn ?: return
        viewModelScope.launch { runCatching { c.launch(app) }.onFailure { error = it.message } }
    }

    fun uninstall(app: TvApp) {
        val c = conn ?: return
        viewModelScope.launch {
            val out = runCatching { c.uninstall(app) }.getOrElse { it.message ?: "" }
            if (out.contains("Success")) {
                apps = apps.filter { it.pkg != app.pkg }
                notice = "«${app.label}» se desinstaló del TV."
            } else {
                error = "No se pudo desinstalar «${app.label}». ${out.take(200)}"
            }
        }
    }

    var notice by mutableStateOf<String?>(null)
        private set
    fun clearNotice() { notice = null }

    fun forceStop(app: TvApp) {
        val c = conn ?: return
        viewModelScope.launch { runCatching { c.forceStop(app.pkg) } }
    }

    fun openSettings() {
        val c = conn ?: return
        viewModelScope.launch { runCatching { c.openSettings() } }
    }

    fun clearError() { error = null }

    override fun onCleared() {
        conn?.close()
    }

    // Va al final a propósito: en Kotlin los «init» corren en orden, y conectar usa
    // variables declaradas más arriba que ya deben existir.
    init {
        if (lastHost.isNotEmpty()) connect(lastHost)
        checkUpdate(manual = false)
    }
}
