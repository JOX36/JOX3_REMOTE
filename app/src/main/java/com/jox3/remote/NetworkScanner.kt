package com.jox3.remote

import android.content.Context
import android.net.ConnectivityManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.Socket

/** Busca en la red Wi‑Fi equipos con ADB abierto (puerto 5555). */
object NetworkScanner {

    /** IP del celular en la red local, p. ej. 192.168.1.23. */
    fun phoneIp(context: Context): String? {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return null
        val lp = cm.getLinkProperties(cm.activeNetwork) ?: return null
        return lp.linkAddresses
            .map { it.address }
            .firstOrNull { it is Inet4Address && !it.isLoopbackAddress }
            ?.hostAddress
    }

    suspend fun scan(context: Context, port: Int = 5555, onProgress: (Int) -> Unit = {}): List<String> =
        withContext(Dispatchers.IO) {
            val ip = phoneIp(context) ?: return@withContext emptyList()
            val base = ip.substringBeforeLast('.')
            val limit = Semaphore(48)
            var done = 0
            coroutineScope {
                (1..254).map { n ->
                    async {
                        val host = "$base.$n"
                        val open = if (host == ip) false else limit.withPermit { isOpen(host, port) }
                        synchronized(this@NetworkScanner) { done++; onProgress(done * 100 / 254) }
                        if (open) host else null
                    }
                }.awaitAll().filterNotNull()
            }
        }

    fun isOpen(host: String, port: Int, timeoutMs: Int = 500): Boolean = try {
        Socket().use { it.connect(InetSocketAddress(host, port), timeoutMs); true }
    } catch (_: Exception) {
        false
    }
}
