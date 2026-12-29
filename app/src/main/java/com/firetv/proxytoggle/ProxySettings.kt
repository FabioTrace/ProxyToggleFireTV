package com.firetv.proxytoggle

import android.content.ContentResolver
import android.provider.Settings

/** Uses the global HTTP_PROXY key validated by device ADB testing. */
class ProxySettings(private val resolver: ContentResolver) {
    private val hostKey = "global_http_proxy_host"
    private val portKey = "global_http_proxy_port"
    private val exclusionKey = "global_http_proxy_exclusion_list"
    private val pacKey = "global_proxy_pac_url"

    private fun read(key: String): String = Settings.Global.getString(resolver, key).orEmpty()

    private fun validEndpoint(host: String, port: String): String? {
        return try {
            val normalizedHost = ProxyValidation.host(host)
            val normalizedPort = ProxyValidation.port(port)
            "$normalizedHost:$normalizedPort"
        } catch (_: Exception) {
            null
        }
    }

    /** Returns host:port only; usernames and passwords are unsupported. */
    fun currentEndpoint(): String? {
        val legacy = read(Settings.Global.HTTP_PROXY).trim()
        if (legacy.isNotEmpty() && legacy != "null" && legacy != ":0") {
            val separator = legacy.lastIndexOf(':')
            if (separator > 0) {
                val parsed = validEndpoint(legacy.substring(0, separator), legacy.substring(separator + 1))
                if (parsed != null) return parsed
            }
        }
        return validEndpoint(read(hostKey), read(portKey))
    }

    private fun write(key: String, value: String) {
        if (!Settings.Global.putString(resolver, key, value)) {
            throw IllegalStateException("Nao foi possivel gravar a configuracao do sistema.")
        }
    }

    fun activate(profile: ProxyProfile) {
        write(Settings.Global.HTTP_PROXY, profile.endpoint)
        check(currentEndpoint() == profile.endpoint) { "O Fire OS nao confirmou a nova configuracao." }
    }

    fun deactivate(expectedEndpoint: String) {
        check(currentEndpoint() == expectedEndpoint) {
            "O proxy ativo mudou. Nenhuma configuracao foi removida."
        }
        write(Settings.Global.HTTP_PROXY, ":0")
        if (read(hostKey) == expectedEndpoint.substringBeforeLast(':') &&
            read(portKey) == expectedEndpoint.substringAfterLast(':')) {
            write(hostKey, "")
            write(portKey, "0")
            write(exclusionKey, "")
            write(pacKey, "")
        }
        check(currentEndpoint() != expectedEndpoint) { "O Fire OS nao confirmou a desativacao." }
    }
}
