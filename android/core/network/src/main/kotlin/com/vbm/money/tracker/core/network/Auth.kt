package com.vbm.money.tracker.core.network

import kotlinx.coroutines.runBlocking
import okhttp3.Authenticator
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route

/** Where the backend lives, for example http://192.168.1.5:8080/money-tracker/ . */
interface ServerAddress {
    /** The base address with a trailing slash, or null when none is set yet. */
    fun current(): HttpUrl?
}

/** The signed-in person's tokens. Implemented by the session in core:data. */
interface TokenSource {
    /** The current access token, or null for a guest. */
    fun accessToken(): String?

    /**
     * Gets a new access token after the server refused [failed]. Returns null when the session is
     * over (the refresh token was refused), and the caller then shows the sign-in screen.
     */
    suspend fun refreshAfter(failed: String): String?
}

class NoServerAddressException : java.io.IOException("No server address is set")

/** Points every relative request at the configured server, keeping its path prefix. */
internal class ServerAddressInterceptor(private val server: ServerAddress) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val base = server.current() ?: throw NoServerAddressException()
        val request = chain.request()
        val relative = request.url.encodedPath.removePrefix("/") +
            (request.url.encodedQuery?.let { "?$it" } ?: "")
        val url = base.resolve(relative) ?: throw NoServerAddressException()
        return chain.proceed(request.newBuilder().url(url).build())
    }
}

internal class AuthInterceptor(private val tokens: TokenSource) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (request.isAuthCall()) return chain.proceed(request)
        val token = tokens.accessToken() ?: return chain.proceed(request)
        return chain.proceed(request.withBearer(token))
    }
}

/** On a 401, swaps the refresh token once and retries; gives up if that fails too. */
internal class TokenAuthenticator(private val tokens: TokenSource) : Authenticator {
    override fun authenticate(route: Route?, response: Response): Request? {
        val request = response.request
        if (request.isAuthCall() || response.priorResponse != null) return null
        val failed = request.header("Authorization")?.removePrefix("Bearer ") ?: return null
        val fresh = runBlocking { tokens.refreshAfter(failed) } ?: return null
        return request.withBearer(fresh)
    }
}

private fun Request.isAuthCall() = url.encodedPath.contains("/api/v1/auth/")

private fun Request.withBearer(token: String) = newBuilder().header("Authorization", "Bearer $token").build()

/** "192.168.1.5:8080/money-tracker" -> http://192.168.1.5:8080/money-tracker/ ; null if it isn't an address. */
fun normalizeServerAddress(text: String): HttpUrl? {
    val trimmed = text.trim().ifEmpty { return null }
    val withScheme = if ("://" in trimmed) trimmed else "http://$trimmed"
    val url = withScheme.toHttpUrlOrNull() ?: return null
    if (url.scheme != "http" && url.scheme != "https") return null
    val path = url.encodedPath.let { if (it.endsWith("/")) it else "$it/" }
    return url.newBuilder().encodedPath(path).query(null).fragment(null).build()
}
