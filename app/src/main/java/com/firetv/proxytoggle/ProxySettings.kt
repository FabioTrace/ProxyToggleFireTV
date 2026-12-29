package com.firetv.proxytoggle

import android.content.Context
import android.net.ConnectivityManager
import android.net.ProxyInfo
import android.os.Build
import android.provider.Settings

/**
 * Snapshot das fontes: configuracoes persistidas e proxy efetivo do
 * ConnectivityManager. Um valor ":0" isolado NAO prova desativacao completa.
 *
 * Puro e testavel: nao depende do Android para interpretar os valores.
 */
data class ProxySnapshot(
    val legacyValue: String,
    val globalHost: String,
    val globalPort: String,
    val globalExclusions: String,
    val globalPacUrl: String,
    val effectiveProxy: String?,
    val connectivityVerified: Boolean
) {
    private fun normalized(value: String): String =
        value.trim().takeUnless { it.equals("null", ignoreCase = true) }.orEmpty()

    private val legacy = normalized(legacyValue)
    private val host = normalized(globalHost)
    private val port = normalized(globalPort)
    private val exclusions = normalized(globalExclusions)
    private val pac = normalized(globalPacUrl)

    val globalConfigured: Boolean
        get() = (legacy.isNotEmpty() && legacy != ":0") ||
            host.isNotEmpty() || pac.isNotEmpty() ||
            (port.isNotEmpty() && port != "0") || exclusions.isNotEmpty()

    val globalAddress: String?
        get() = when {
            pac.isNotEmpty() -> "PAC: $pac"
            legacy.isNotEmpty() && legacy != ":0" -> legacy
            host.isNotEmpty() && port.isNotEmpty() && port != "0" -> "$host:$port"
            globalConfigured -> "Configuracao global residual"
            else -> null
        }

    /** Inclui proxy de rede, mesmo quando as configuracoes globais parecem limpas. */
    val activeEndpoint: String?
        get() = effectiveProxy ?: globalAddress

    val fullyDisabled: Boolean
        get() = connectivityVerified && !globalConfigured && effectiveProxy == null

    val networkOrCachedProxy: Boolean
        get() = !globalConfigured && effectiveProxy != null
}

/**
 * Escreve somente as chaves globais permitidas por WRITE_SECURE_SETTINGS.
 * Nao tenta alterar proxies especificos da rede Wi-Fi (permissao do sistema).
 */

/** Ordem deliberada: acionar a atualizacao em memoria, depois limpar residuos. */
object ProxyGlobalPolicy {
    val clearSequence: List<Pair<String, String>> = listOf(
        "http_proxy" to ":0",
        "global_http_proxy_host" to "",
        "global_http_proxy_port" to "0",
        "global_http_proxy_exclusion_list" to "",
        "global_proxy_pac_url" to ""
    )
}

class ProxySettings(context: Context) {
    private val resolver = context.contentResolver
    private val connectivity =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val hostKey = "global_http_proxy_host"
    private val portKey = "global_http_proxy_port"
    private val exclusionKey = "global_http_proxy_exclusion_list"
    private val pacKey = "global_proxy_pac_url"

    private fun read(key: String): String = Settings.Global.getString(resolver, key).orEmpty()

    private fun describeProxy(proxy: ProxyInfo?): String? {
        if (proxy == null) return null
        val pac = proxy.pacFileUrl?.toString().orEmpty()
        if (pac.isNotBlank() && pac != "null") return "PAC: $pac"
        val host = proxy.host.orEmpty()
        return if (host.isNotBlank() && proxy.port > 0) "$host:" + proxy.port else null
    }

    fun readSnapshot(): ProxySnapshot {
        val canReadConnectivity = Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
            connectivity != null
        val effective = if (canReadConnectivity) {
            // API publica, consulta proxy global ou proxy da rede em uso.
            describeProxy(connectivity!!.defaultProxy)
        } else null

        return ProxySnapshot(
            legacyValue = read(Settings.Global.HTTP_PROXY),
            globalHost = read(hostKey),
            globalPort = read(portKey),
            globalExclusions = read(exclusionKey),
            globalPacUrl = read(pacKey),
            effectiveProxy = effective,
            connectivityVerified = canReadConnectivity
        )
    }

    private fun write(key: String, value: String) {
        check(Settings.Global.putString(resolver, key, value)) {
            "Nao foi possivel gravar a configuracao do sistema: $key"
        }
    }

    fun activate(profile: ProxyProfile) {
        // A gravacao na chave legada sinaliza a mudanca ao servico de rede
        // em Fire OS compativel, mas o estado efetivo sera lido depois.
        write(Settings.Global.HTTP_PROXY, profile.endpoint)
    }

    fun deactivateGlobal() {
        // Primeiro aciona o listener do sistema para remover o proxy em uso.
        // Apenas apagar a chave pode deixar um proxy em memoria ate reiniciar.
        // Sem condicao baseada no endereco do perfil selecionado.
        ProxyGlobalPolicy.clearSequence.forEach { (key, value) -> write(key, value) }
    }
}
