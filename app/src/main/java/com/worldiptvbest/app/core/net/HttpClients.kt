package com.worldiptvbest.app.core.net

import com.worldiptvbest.app.BuildConfig
import okhttp3.Cache
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import java.io.File
import java.util.concurrent.TimeUnit

object HttpClients {
    val userAgent: String = "WorldIptvBest/${BuildConfig.VERSION_NAME} (Android)"

    fun base(cacheDir: File): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .cache(Cache(File(cacheDir, "http"), 30L * 1024 * 1024))
            .addInterceptor { chain ->
                val req = chain.request()
                if (req.header("User-Agent") == null) {
                    chain.proceed(req.newBuilder().header("User-Agent", userAgent).build())
                } else chain.proceed(req)
            }
        if (BuildConfig.DEBUG) {
            // Nivel BASIC: nunca registra cabeceras (tokens) ni cuerpos.
            builder.addInterceptor(HttpLoggingInterceptor().apply { level = HttpLoggingInterceptor.Level.BASIC })
        }
        return builder.build()
    }
}
