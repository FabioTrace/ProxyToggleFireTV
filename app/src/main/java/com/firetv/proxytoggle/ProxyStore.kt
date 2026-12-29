package com.firetv.proxytoggle

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Device-local profiles only. No passwords or user credentials. */
class ProxyStore(context: Context) {
    private val preferences = context.getSharedPreferences("proxy_profiles", Context.MODE_PRIVATE)
    private val profilesKey = "profiles_v1"
    private val selectedKey = "selected_v1"
    private val lastAppliedKey = "last_applied_v1"
    val maxProfiles = 6

    fun profiles(): MutableList<ProxyProfile> {
        val raw = preferences.getString(profilesKey, null) ?: return mutableListOf()
        return try {
            val source = JSONArray(raw)
            val result = mutableListOf<ProxyProfile>()
            for (i in 0 until minOf(source.length(), maxProfiles)) {
                val entry = source.getJSONObject(i)
                result.add(ProxyProfile(
                    ProxyValidation.name(entry.getString("name")),
                    ProxyValidation.host(entry.getString("host")),
                    ProxyValidation.port(entry.getInt("port").toString())
                ))
            }
            result
        } catch (_: Exception) {
            mutableListOf()
        }
    }

    fun selectedIndex(size: Int): Int =
        if (size == 0) 0 else preferences.getInt(selectedKey, 0).coerceIn(0, size - 1)

    fun save(profiles: List<ProxyProfile>, index: Int) {
        require(profiles.size <= maxProfiles)
        val array = JSONArray()
        profiles.forEach { profile ->
            array.put(JSONObject().apply {
                put("name", profile.name)
                put("host", profile.host)
                put("port", profile.port)
            })
        }
        val safeIndex = if (profiles.isEmpty()) 0 else index.coerceIn(0, profiles.lastIndex)
        preferences.edit().putString(profilesKey, array.toString())
            .putInt(selectedKey, safeIndex).apply()
    }

    fun lastApplied(): String? = preferences.getString(lastAppliedKey, null)
    fun markApplied(value: String?) {
        preferences.edit().apply {
            if (value == null) remove(lastAppliedKey) else putString(lastAppliedKey, value)
        }.apply()
    }
}
