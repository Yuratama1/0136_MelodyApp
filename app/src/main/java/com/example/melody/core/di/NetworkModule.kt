package com.example.melody.core.di

import com.example.melody.BuildConfig
import com.example.melody.core.config.SupabaseConfig
import com.example.melody.core.config.KtorConfig
import com.example.melody.data.remote.auth.SupabaseAuthApi
import com.example.melody.data.remote.catalog.SupabaseCatalogApi
import com.example.melody.data.remote.playback.PlaybackApi
import com.example.melody.data.remote.storage.CatalogFileApi
import com.example.melody.data.remote.musicbrainz.MusicBrainzApi
import com.example.melody.data.repository.playback.KtorPlaybackRepository
import com.example.melody.data.repository.playback.PlaybackRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import javax.inject.Singleton
import dagger.Binds
import javax.inject.Named

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {
    @Provides
    @Singleton
    fun provideSupabaseConfig(): SupabaseConfig = SupabaseConfig(
        projectUrl = BuildConfig.SUPABASE_URL,
        publishableKey = BuildConfig.SUPABASE_PUBLISHABLE_KEY,
    )

    @Provides
    @Singleton
    fun provideKtorConfig(): KtorConfig = KtorConfig(BuildConfig.KTOR_URL, BuildConfig.DEBUG)

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
    }

    @Provides
    @Singleton
    fun provideSupabaseApiKeyInterceptor(config: SupabaseConfig): SupabaseApiKeyInterceptor =
        SupabaseApiKeyInterceptor(config)

    @Provides
    @Singleton
    fun provideOkHttpClient(apiKeyInterceptor: SupabaseApiKeyInterceptor): OkHttpClient =
        OkHttpClient.Builder()
            .apply { if (BuildConfig.DEBUG) followSslRedirects(false) }
            .addNetworkInterceptor(apiKeyInterceptor)
            .build()

    @Provides
    @Singleton
    fun provideRetrofit(
        config: SupabaseConfig,
        okHttpClient: OkHttpClient,
        json: Json,
    ): Retrofit = Retrofit.Builder()
        .baseUrl(config.requireBaseUrl())
        .client(okHttpClient)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()

    @Provides
    @Singleton
    fun provideSupabaseAuthApi(retrofit: Retrofit): SupabaseAuthApi =
        retrofit.create(SupabaseAuthApi::class.java)

    @Provides
    @Singleton
    fun provideSupabaseCatalogApi(retrofit: Retrofit): SupabaseCatalogApi =
        retrofit.create(SupabaseCatalogApi::class.java)

    @Provides
    @Singleton
    fun provideMusicBrainzApi(retrofit: Retrofit): MusicBrainzApi =
        retrofit.create(MusicBrainzApi::class.java)

    @Provides
    @Singleton
    @Named("ktorRetrofit")
    fun provideKtorRetrofit(config: KtorConfig, json: Json): Retrofit = Retrofit.Builder()
        .baseUrl(if (config.isConfigured) config.requireBaseUrl() else "https://ktor.invalid/")
        .client(OkHttpClient.Builder().apply {
            // Catalog creation can include a large Storage upload followed by a database insert.
            callTimeout(java.time.Duration.ofSeconds(120))
            connectTimeout(java.time.Duration.ofSeconds(15))
            readTimeout(java.time.Duration.ofSeconds(120))
            writeTimeout(java.time.Duration.ofSeconds(120))
            if (BuildConfig.DEBUG) {
                followSslRedirects(false)
                if (config.baseUrl.startsWith("http://")) followRedirects(false)
            }
        }.build())
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()

    @Provides
    @Singleton
    fun providePlaybackApi(@Named("ktorRetrofit") retrofit: Retrofit): PlaybackApi =
        retrofit.create(PlaybackApi::class.java)

    @Provides
    @Singleton
    fun provideCatalogFileApi(@Named("ktorRetrofit") retrofit: Retrofit): CatalogFileApi =
        retrofit.create(CatalogFileApi::class.java)
}
@Module
@InstallIn(SingletonComponent::class)
abstract class PlaybackRepositoryModule {
    @Binds
    @Singleton
    abstract fun bindPlaybackRepository(repository: KtorPlaybackRepository): PlaybackRepository
}
