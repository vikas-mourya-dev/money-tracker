package com.vbm.money.tracker.core.network

import kotlinx.serialization.json.Json
import retrofit2.HttpException
import java.io.IOException

/** What went wrong talking to the server, in a form the screens can show. */
sealed class ApiError(message: String) : Exception(message) {
    /** The server answered with an error. [message] is the server's own explanation. */
    class Server(val status: Int, val code: String?, message: String) : ApiError(message)

    /** No answer: offline, wrong address, or the server is down. */
    class Unreachable(cause: Throwable) : ApiError(cause.message ?: "Can't reach the server") {
        init {
            initCause(cause)
        }
    }

    /** No server address is set in the app yet. */
    class NoServer : ApiError("No server address is set")
}

private val errorJson = Json { ignoreUnknownKeys = true }

/** Runs a call and turns HTTP and network failures into [ApiError]. */
suspend fun <T> apiCall(block: suspend () -> T): T = try {
    block()
} catch (e: HttpException) {
    val body = runCatching { e.response()?.errorBody()?.string() }.getOrNull()
    val problem = body?.let { runCatching { errorJson.decodeFromString(ProblemDto.serializer(), it) }.getOrNull() }
    throw ApiError.Server(e.code(), problem?.code, problem?.detail ?: problem?.title ?: "The server said ${e.code()}")
} catch (e: NoServerAddressException) {
    throw ApiError.NoServer()
} catch (e: IOException) {
    throw ApiError.Unreachable(e)
}
