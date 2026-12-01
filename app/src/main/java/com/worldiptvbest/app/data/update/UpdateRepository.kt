package com.worldiptvbest.app.data.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.google.gson.annotations.SerializedName
import com.worldiptvbest.app.BuildConfig
import com.worldiptvbest.app.core.net.ApiException
import com.worldiptvbest.app.core.net.ErrorMapper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import java.io.File
import java.security.MessageDigest

data class GhAsset(
    @SerializedName("name") val name: String,
    @SerializedName("size") val size: Long = 0,
    @SerializedName("browser_download_url") val downloadUrl: String,
    @SerializedName("content_type") val contentType: String? = null
)

data class GhRelease(
    @SerializedName("tag_name") val tagName: String,
    @SerializedName("name") val name: String? = null,
    @SerializedName("body") val body: String? = null,
    @SerializedName("html_url") val htmlUrl: String? = null,
    @SerializedName("published_at") val publishedAt: String? = null,
    @SerializedName("prerelease") val prerelease: Boolean = false,
    @SerializedName("draft") val draft: Boolean = false,
    @SerializedName("assets") val assets: List<GhAsset>? = null
) {
    val version: String get() = tagName.trim().removePrefix("v").removePrefix("V")
    val apk: GhAsset? get() = assets?.firstOrNull { it.name.endsWith(".apk", true) && !it.name.contains("debug", true) }
    val checksum: GhAsset?
        get() {
            val apkName = apk?.name ?: return null
            return assets?.firstOrNull { it.name.equals("$apkName.sha256", true) }
                ?: assets?.firstOrNull { it.name.endsWith(".sha256", true) || it.name.equals("checksums.txt", true) }
        }
}

internal interface GitHubApi {
    @GET("repos/{owner}/{repo}/releases")
    suspend fun releases(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Query("per_page") perPage: Int = 30
    ): List<GhRelease>
}

sealed interface UpdateCheck {
    data class Available(val release: GhRelease) : UpdateCheck
    data class UpToDate(val current: String) : UpdateCheck
}

sealed interface DownloadState {
    data class Progress(val fraction: Float) : DownloadState
    data class Verified(val file: File, val checksumVerified: Boolean) : DownloadState
}

/**
 * Actualizaciones desde GitHub Releases del repositorio oficial.
 * Descarga solo cuando el usuario lo pide, verifica SHA-256 (si se publica) y la firma del APK,
 * y lanza el instalador del sistema (el usuario siempre confirma). Nunca instala en silencio.
 */
class UpdateRepository(private val context: Context, private val http: OkHttpClient) {

    private val api: GitHubApi = Retrofit.Builder()
        .baseUrl("https://api.github.com/")
        .client(http.newBuilder().addInterceptor { chain ->
            chain.proceed(chain.request().newBuilder().header("Accept", "application/vnd.github+json").build())
        }.build())
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(GitHubApi::class.java)

    val currentVersion: String = BuildConfig.VERSION_NAME.substringBefore("-")
    val repo: String = BuildConfig.GITHUB_REPO

    suspend fun releases(): Result<List<GhRelease>> = withContext(Dispatchers.IO) {
        try {
            val (owner, name) = repo.split("/").let { it[0] to it[1] }
            Result.success(api.releases(owner, name).filter { !it.draft })
        } catch (e: HttpException) {
            Result.failure(
                ApiException(
                    when (e.code()) {
                        404 -> "No se encontró el repositorio $repo o aún no tiene versiones publicadas."
                        403 -> "GitHub limitó las consultas temporalmente. Inténtalo más tarde."
                        else -> "GitHub: ${ErrorMapper.httpMessage(e.code())}"
                    }, e.code()
                )
            )
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Result.failure(ApiException("GitHub: ${ErrorMapper.message(e)}"))
        }
    }

    suspend fun check(includePrerelease: Boolean = false): Result<UpdateCheck> = releases().map { list ->
        val latest = list.filter { includePrerelease || !it.prerelease }
            .filter { it.apk != null }
            .maxWithOrNull { a, b -> compareVersions(a.version, b.version) }
        if (latest != null && compareVersions(latest.version, currentVersion) > 0) UpdateCheck.Available(latest)
        else UpdateCheck.UpToDate(currentVersion)
    }

    /** Descarga el APK con progreso y lo verifica antes de permitir su instalación. */
    fun download(release: GhRelease): Flow<DownloadState> = flow {
        val asset = release.apk ?: throw ApiException("Esta versión no incluye un APK.")
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val target = File(dir, "WorldIptvBest-${release.version}.apk")

        http.newCall(Request.Builder().url(asset.downloadUrl).build()).execute().use { resp ->
            if (!resp.isSuccessful) throw ApiException("No se pudo descargar el APK: ${ErrorMapper.httpMessage(resp.code)}")
            val body = resp.body ?: throw ApiException("Descarga vacía.")
            val total = body.contentLength().takeIf { it > 0 } ?: asset.size
            var read = 0L
            var lastEmit = 0f
            body.byteStream().use { input ->
                target.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        read += n
                        if (total > 0) {
                            val f = read.toFloat() / total
                            if (f - lastEmit >= 0.02f) {
                                lastEmit = f; emit(DownloadState.Progress(f))
                            }
                        }
                    }
                }
            }
        }

        // 1) Suma SHA-256 publicada junto al APK (si existe)
        var checksumOk = false
        release.checksum?.let { sumAsset ->
            val expected = http.newCall(Request.Builder().url(sumAsset.downloadUrl).build()).execute().use { r ->
                if (!r.isSuccessful) null else r.body?.string()
            }?.let { text ->
                text.lines().map { it.trim() }.firstOrNull { line ->
                    line.isNotEmpty() && (line.contains(asset.name) || !line.contains(' '))
                }?.split(Regex("\\s+"))?.firstOrNull()?.lowercase()
            }
            if (expected != null) {
                val actual = sha256(target)
                if (actual != expected) {
                    target.delete()
                    throw ApiException("La suma SHA-256 del APK no coincide. Descarga descartada por seguridad.")
                }
                checksumOk = true
            }
        }

        // 2) Paquete y firma deben coincidir con la app instalada
        verifySignature(target)
        emit(DownloadState.Verified(target, checksumOk))
    }.flowOn(Dispatchers.IO)

    private fun verifySignature(apk: File) {
        val pm = context.packageManager
        val archive = archiveInfo(pm, apk.absolutePath)
            ?: run { apk.delete(); throw ApiException("El archivo descargado no es un APK válido.") }
        if (archive.packageName != context.packageName) {
            apk.delete()
            throw ApiException("El APK pertenece a otro paquete (${archive.packageName}). Descarga descartada.")
        }
        val installed = installedInfo(pm)
        val a = signerDigests(archive)
        val b = signerDigests(installed)
        if (a.isEmpty() || b.isEmpty() || a != b) {
            apk.delete()
            throw ApiException("La firma del APK no coincide con la de la app instalada. No es una versión oficial.")
        }
    }

    @Suppress("DEPRECATION")
    private fun archiveInfo(pm: PackageManager, path: String): PackageInfo? =
        if (Build.VERSION.SDK_INT >= 33) {
            pm.getPackageArchiveInfo(path, PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong()))
        } else if (Build.VERSION.SDK_INT >= 28) {
            pm.getPackageArchiveInfo(path, PackageManager.GET_SIGNING_CERTIFICATES)
        } else {
            pm.getPackageArchiveInfo(path, PackageManager.GET_SIGNATURES)
        }

    @Suppress("DEPRECATION")
    private fun installedInfo(pm: PackageManager): PackageInfo =
        if (Build.VERSION.SDK_INT >= 33) {
            pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong()))
        } else if (Build.VERSION.SDK_INT >= 28) {
            pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        } else {
            pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
        }

    @Suppress("DEPRECATION")
    private fun signerDigests(info: PackageInfo): Set<String> {
        val sigs = if (Build.VERSION.SDK_INT >= 28) {
            val si = info.signingInfo ?: return emptySet()
            if (si.hasMultipleSigners()) si.apkContentsSigners else si.signingCertificateHistory
        } else info.signatures
        return sigs.orEmpty().map { sig ->
            MessageDigest.getInstance("SHA-256").digest(sig.toByteArray()).joinToString("") { "%02x".format(it) }
        }.toSet()
    }

    private fun sha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf); if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    fun canInstallPackages(): Boolean =
        Build.VERSION.SDK_INT < 26 || context.packageManager.canRequestPackageInstalls()

    fun unknownSourcesSettingsIntent(): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Intent del instalador del sistema: el usuario debe confirmar la instalación. */
    fun installIntent(apk: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
        return Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    companion object {
        /** Compara versiones tipo 1.10.2 > 1.9.9. */
        fun compareVersions(a: String, b: String): Int {
            val pa = a.split('.', '-', '_').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
            val pb = b.split('.', '-', '_').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
            for (i in 0 until maxOf(pa.size, pb.size)) {
                val x = pa.getOrElse(i) { 0 }
                val y = pb.getOrElse(i) { 0 }
                if (x != y) return x.compareTo(y)
            }
            return 0
        }
    }
}
