package com.aritraflix.app.di

import android.content.Context
import androidx.room.Room
import com.aritraflix.app.core.Constants
import com.aritraflix.app.data.local.AddonDao
import com.aritraflix.app.data.local.AritraFlixDatabase
import com.aritraflix.app.data.local.WatchProgressDao
import com.aritraflix.app.data.local.WatchedStatusDao
import com.aritraflix.app.data.remote.AddonApi
import com.aritraflix.app.data.remote.SimklApi
import com.aritraflix.app.data.remote.TmdbApi
import com.aritraflix.app.data.remote.TraktApi
import com.aritraflix.app.data.repository.AddonRepositoryImpl
import com.aritraflix.app.data.repository.TrackingRepositoryImpl
import com.aritraflix.app.data.repository.WatchHistoryRepositoryImpl
import com.aritraflix.app.domain.repository.AddonRepository
import com.aritraflix.app.domain.repository.TrackingRepository
import com.aritraflix.app.domain.repository.WatchHistoryRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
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
object AppModule {

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
        // Add-on and stream hosts that the system DNS refuses are looked up over HTTPS.
        .dns(com.aritraflix.app.engine.net.SmartDns.shared)
        .connectionPool(okhttp3.ConnectionPool(16, 5, TimeUnit.MINUTES))
        .dispatcher(
            okhttp3.Dispatcher().apply {
                maxRequests = 48
                maxRequestsPerHost = 12
            }
        )
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .writeTimeout(8, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .retryOnConnectionFailure(true)
        .addInterceptor { chain ->
            val req = chain.request()
            val host = req.url.host.lowercase()
            val isTrackingApi = host.endsWith("trakt.tv") || host.endsWith("simkl.com")
            val updated = if (isTrackingApi) {
                req.newBuilder()
                    .header("User-Agent", "AritraFlix/${com.aritraflix.app.BuildConfig.VERSION_NAME}")
                    .header("Accept", "application/json")
                    .apply {
                        if (req.body != null && req.header("Content-Type") == null) {
                            header("Content-Type", "application/json")
                        }
                    }
                    .build()
            } else {
                req
            }
            chain.proceed(updated)
        }
        .build()

    @Provides
    @Singleton
    fun provideAddonApi(client: OkHttpClient): AddonApi = Retrofit.Builder()
        .baseUrl("https://localhost/")
        .client(client)
        .build()
        .create(AddonApi::class.java)

    @Provides
    @Singleton
    fun provideTmdbApi(client: OkHttpClient, json: Json): TmdbApi = Retrofit.Builder()
        .baseUrl(Constants.TMDB_BASE_URL)
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(TmdbApi::class.java)

    @Provides
    @Singleton
    fun provideTraktApi(client: OkHttpClient, json: Json): TraktApi = Retrofit.Builder()
        .baseUrl(Constants.TRAKT_BASE_URL)
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(TraktApi::class.java)

    @Provides
    @Singleton
    fun provideSimklApi(client: OkHttpClient, json: Json): SimklApi = Retrofit.Builder()
        .baseUrl(Constants.SIMKL_BASE_URL)
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(SimklApi::class.java)

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AritraFlixDatabase =
        Room.databaseBuilder(context, AritraFlixDatabase::class.java, "aritraflix.db")
            .addMigrations(
                AritraFlixDatabase.MIGRATION_1_2,
                AritraFlixDatabase.MIGRATION_2_3,
                AritraFlixDatabase.MIGRATION_3_4
            )
            .fallbackToDestructiveMigration()
            .build()

    @Provides
    fun provideAddonDao(db: AritraFlixDatabase): AddonDao = db.addonDao()

    @Provides
    fun provideWatchProgressDao(db: AritraFlixDatabase): WatchProgressDao = db.watchProgressDao()

    @Provides
    fun provideWatchedStatusDao(db: AritraFlixDatabase): WatchedStatusDao = db.watchedStatusDao()

    @Provides
    fun provideWatchStatsDao(db: AritraFlixDatabase): com.aritraflix.app.data.local.WatchStatsDao = db.watchStatsDao()

    @Provides
    fun providePlaylistDao(db: AritraFlixDatabase): com.aritraflix.app.data.local.PlaylistDao = db.playlistDao()

    @Provides
    fun providePlaybackResumeStateDao(db: AritraFlixDatabase): com.aritraflix.app.data.local.PlaybackResumeStateDao = db.playbackResumeStateDao()

    @Provides
    fun provideCloudstreamDao(db: AritraFlixDatabase): com.aritraflix.app.data.local.CloudstreamDao = db.cloudstreamDao()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryBindModule {
    @Binds
    @Singleton
    abstract fun bindAddonRepository(impl: AddonRepositoryImpl): AddonRepository

    @Binds
    @Singleton
    abstract fun bindWatchHistoryRepository(impl: WatchHistoryRepositoryImpl): WatchHistoryRepository

    @Binds
    @Singleton
    abstract fun bindTrackingRepository(impl: TrackingRepositoryImpl): TrackingRepository

    @Binds
    @Singleton
    abstract fun bindLibraryRepository(
        impl: com.aritraflix.app.data.repository.LibraryRepositoryImpl
    ): com.aritraflix.app.domain.repository.LibraryRepository
}
