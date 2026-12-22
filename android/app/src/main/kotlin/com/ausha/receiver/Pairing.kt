package com.ausha.receiver

import android.content.Context
import android.net.Uri

/**
 * A pairing link, as carried by the QR code the sender prints:
 * `ausha://<host>:<port>?token=<token>&name=<sender>`
 */
data class Pairing(val host: String, val port: Int, val token: String, val name: String?) {

    companion object {
        const val SCHEME = "ausha"

        fun parse(text: String): Pairing? {
            val uri = runCatching { Uri.parse(text.trim()) }.getOrNull() ?: return null
            if (!uri.scheme.equals(SCHEME, ignoreCase = true)) return null
            val host = uri.host ?: return null
            val token = uri.getQueryParameter("token") ?: return null
            if (host.isBlank() || token.isBlank()) return null
            return Pairing(
                host = host,
                port = uri.port.takeIf { it > 0 } ?: DEFAULT_PORT,
                token = token,
                name = uri.getQueryParameter("name"),
            )
        }

        const val DEFAULT_PORT = 6996
    }
}

/** The last sender the listener actually connected to, so a restart can refill the form. */
data class SavedPairing(val host: String, val port: String, val token: String)

object LastPairing {
    private const val PREFS = "ausha.pairing"
    private const val HOST = "host"
    private const val PORT = "port"
    private const val TOKEN = "token"

    fun load(context: Context): SavedPairing {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return SavedPairing(
            host = prefs.getString(HOST, "").orEmpty(),
            port = prefs.getString(PORT, Pairing.DEFAULT_PORT.toString())
                ?: Pairing.DEFAULT_PORT.toString(),
            token = prefs.getString(TOKEN, "").orEmpty(),
        )
    }

    fun save(context: Context, host: String, port: String, token: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(HOST, host)
            .putString(PORT, port)
            .putString(TOKEN, token)
            .apply()
    }
}
