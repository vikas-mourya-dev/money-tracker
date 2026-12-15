package com.vbm.money.tracker.core.network

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {
    // The real address is filled in per request by ServerAddressInterceptor.
    private const val PLACEHOLDER = "http://server.invalid/"

    val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = true
        encodeDefaults = true
    }

    private fun baseClient(server: ServerAddress) = OkHttpClient.Builder()
        .addInterceptor(ServerAddressInterceptor(server))
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)

    private fun retrofit(client: OkHttpClient) = Retrofit.Builder()
        .baseUrl(PLACEHOLDER)
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()

    fun moneyApi(server: ServerAddress, tokens: TokenSource): MoneyApi = retrofit(
        baseClient(server)
            .addInterceptor(AuthInterceptor(tokens))
            .authenticator(TokenAuthenticator(tokens))
            .build(),
    ).create(MoneyApi::class.java)

    fun authApi(server: ServerAddress): AuthApi = retrofit(baseClient(server).build()).create(AuthApi::class.java)

    @Provides
    @Singleton
    fun provideMoneyApi(server: ServerAddress, tokens: TokenSource): MoneyApi = moneyApi(server, tokens)

    @Provides
    @Singleton
    fun provideAuthApi(server: ServerAddress): AuthApi = authApi(server)
}
