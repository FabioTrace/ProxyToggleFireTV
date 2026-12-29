package com.firetv.proxytoggle

import java.util.Locale

data class ProxyProfile(val name: String, val host: String, val port: Int) {
    val endpoint: String get() = "$host:$port"
}

/** Only host and port are accepted, never embedded credentials. */
object ProxyValidation {
    fun name(value: String): String {
        val clean = value.trim()
        require(clean.isNotEmpty() && clean.length <= 32 && clean.none { Character.isISOControl(it) }) {
            "Use um nome com ate 32 caracteres."
        }
        return clean
    }

    fun host(value: String): String {
        val clean = value.trim().lowercase(Locale.ROOT)
        require(clean.isNotEmpty() && clean.length <= 253) { "Informe um IP ou dominio valido." }
        require(!clean.contains("://") && !clean.contains(':') && !clean.contains('@') &&
            !clean.contains('/') && !clean.contains('\\') && !clean.any { it.isWhitespace() }) {
            "Digite apenas o IP ou dominio, sem protocolo ou porta."
        }
        val labels = clean.split('.')
        require(labels.all { label ->
            label.isNotEmpty() && label.length <= 63 &&
                label.first().isLetterOrDigit() && label.last().isLetterOrDigit() &&
                label.all { it in 'a'..'z' || it in '0'..'9' || it == '-' }
        }) { "IP ou dominio invalido." }
        if (labels.size == 4 && labels.all { it.all(Char::isDigit) }) {
            require(labels.all { (it.toIntOrNull() ?: 256) in 0..255 }) { "IPv4 invalido." }
        }
        return clean
    }

    fun port(value: String): Int {
        val parsed = value.trim().toIntOrNull()
        require(parsed != null && parsed in 1..65535) { "A porta deve estar entre 1 e 65535." }
        return parsed
    }
}
