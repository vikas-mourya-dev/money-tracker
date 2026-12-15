package com.vbm.money.tracker.core.network

import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.HttpUrl
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class NetworkTest {
    private val server = MockWebServer()
    private lateinit var base: HttpUrl

    private class FakeTokens(var token: String?, val fresh: String?) : TokenSource {
        val refreshes = AtomicInteger()
        override fun accessToken() = token
        override suspend fun refreshAfter(failed: String): String? {
            refreshes.incrementAndGet()
            token = fresh
            return fresh
        }
    }

    @Before
    fun setUp() {
        server.start()
        base = server.url("/money-tracker/")
    }

    @After
    fun tearDown() = server.close()

    private fun json(body: String, code: Int = 200) =
        MockResponse.Builder().code(code).addHeader("Content-Type", "application/json").body(body).build()

    @Test
    fun normalisesTypedAddresses() {
        assertEquals("http://192.168.1.5:8080/money-tracker/", normalizeServerAddress("192.168.1.5:8080/money-tracker").toString())
        assertEquals("https://money.example.com/", normalizeServerAddress(" https://money.example.com ").toString())
        assertNull(normalizeServerAddress("ftp://x"))
        assertNull(normalizeServerAddress(""))
    }

    @Test
    fun requestsGoUnderTheServerPathWithTheToken() = runTest {
        val tokens = FakeTokens("abc", null)
        val api = NetworkModule.moneyApi(object : ServerAddress { override fun current() = base }, tokens)
        server.enqueue(json("""{"accounts":[],"categories":[],"transactions":[],"deletedCategoryIds":[],"cursor":"1:2","hasMore":false}"""))
        val page = api.pull(null, 500)
        assertEquals("1:2", page.cursor)
        val recorded = server.takeRequest()
        assertEquals("/money-tracker/api/v1/sync/pull?limit=500", recorded.target)
        assertEquals("Bearer abc", recorded.headers["Authorization"])
    }

    @Test
    fun refreshesOnceAfter401() = runTest {
        val tokens = FakeTokens("old", "new")
        val api = NetworkModule.moneyApi(object : ServerAddress { override fun current() = base }, tokens)
        server.enqueue(json("""{"title":"Unauthorized","status":401}""", 401))
        server.enqueue(json("""{"accounts":[],"categories":[],"transactions":[]}"""))
        api.push(SyncBatch())
        assertEquals(1, tokens.refreshes.get())
        server.takeRequest()
        assertEquals("Bearer new", server.takeRequest().headers["Authorization"])
    }

    @Test
    fun serverErrorsCarryTheirMessage() = runTest {
        val api = NetworkModule.authApi(object : ServerAddress { override fun current() = base })
        server.enqueue(json("""{"title":"Unauthorized","status":401,"detail":"Email or password is wrong.","code":"invalid-credentials"}""", 401))
        val error = runCatching { apiCall { api.login(LoginRequest("a@b.co", "x", null)) } }.exceptionOrNull()
        assertTrue(error is ApiError.Server)
        error as ApiError.Server
        assertEquals("invalid-credentials", error.code)
        assertEquals("Email or password is wrong.", error.message)
        assertNull(server.takeRequest().headers["Authorization"])
    }

    @Test
    fun missingAddressIsReported() = runTest {
        val api = NetworkModule.authApi(object : ServerAddress { override fun current(): HttpUrl? = null })
        val error = runCatching { apiCall { api.forgotPassword(EmailRequest("a@b.co")) } }.exceptionOrNull()
        assertTrue(error is ApiError.NoServer)
    }
}
