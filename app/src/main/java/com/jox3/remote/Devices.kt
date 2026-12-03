package com.jox3.remote

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/** Un TV box guardado: su IP, el nombre que le puso el usuario y el modelo. */
data class SavedDevice(val host: String, val name: String, val model: String) {
    /** Lo que se muestra: el nombre propio, o el modelo si aún no tiene. */
    val title: String get() = name.ifBlank { model.ifBlank { host } }
}

/** Lista de TV box guardados en el celular. */
class Devices(private val prefs: SharedPreferences) {

    fun all(): List<SavedDevice> = runCatching {
        val arr = JSONArray(prefs.getString(KEY, "[]"))
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            SavedDevice(o.getString("host"), o.optString("name"), o.optString("model"))
        }
    }.getOrDefault(emptyList())

    fun find(host: String): SavedDevice? = all().firstOrNull { it.host == host }

    /** Guarda o actualiza el modelo al conectar (sin borrar el nombre). */
    fun remember(host: String, model: String): List<SavedDevice> {
        val list = all().toMutableList()
        val i = list.indexOfFirst { it.host == host }
        if (i >= 0) list[i] = list[i].copy(model = model) else list.add(SavedDevice(host, "", model))
        return save(list)
    }

    fun rename(host: String, name: String): List<SavedDevice> {
        val list = all().toMutableList()
        val i = list.indexOfFirst { it.host == host }
        if (i >= 0) list[i] = list[i].copy(name = name.trim()) else list.add(SavedDevice(host, name.trim(), ""))
        return save(list)
    }

    fun forget(host: String): List<SavedDevice> = save(all().filter { it.host != host })

    private fun save(list: List<SavedDevice>): List<SavedDevice> {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("host", it.host).put("name", it.name).put("model", it.model)) }
        prefs.edit().putString(KEY, arr.toString()).apply()
        return list
    }

    private companion object {
        const val KEY = "devices"
    }
}
