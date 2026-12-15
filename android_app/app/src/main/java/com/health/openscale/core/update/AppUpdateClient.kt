package com.health.openscale.core.update

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.Proxy
import java.net.URL
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONException
import org.json.JSONObject

internal data class AppUpdateManifest(val version: Long, val size: Long, val sha256: String) {
    fun encode(packageName: String): String = JSONObject()
        .put("applicationId", packageName).put("versionCode", version).put("size", size).put("sha256", sha256).toString()

    companion object {
        const val MAX_APK_BYTES = 100L * 1024 * 1024
        private val digestPattern = Regex("[a-f0-9]{64}")

        fun decode(json: String, packageName: String): AppUpdateManifest {
            val metadata = try {
                JSONObject(json)
            } catch (_: JSONException) {
                throw InvalidAppUpdate("Invalid update manifest")
            }
            val version = metadata.optLong("versionCode")
            val size = metadata.optLong("size")
            val hash = metadata.optString("sha256")
            if (metadata.optString("applicationId") != packageName || version !in 1..2_100_000_000L ||
                size !in 1..MAX_APK_BYTES || !digestPattern.matches(hash)
            ) throw InvalidAppUpdate("Invalid package, version, size or checksum in update manifest")
            return AppUpdateManifest(version, size, hash)
        }
    }
}

internal class InvalidAppUpdate(message: String) : IOException(message)

/** The update service has fixed paths on the Tailscale host and serves full, signed APKs. */
internal class AppUpdateClient(private val context: Context) {
    private val directory get() = File(context.cacheDir, "app-updates")
    val cachedApk get() = File(directory, "update.apk")

    fun fetchManifest(): AppUpdateManifest = request("/manifest.json") { connection ->
        val bytes = ByteArray(8193)
        var length = 0
        connection.inputStream.use { stream ->
            while (length < bytes.size) {
                val read = stream.read(bytes, length, bytes.size - length)
                if (read == -1) break
                length += read
            }
        }
        if (length == bytes.size) throw InvalidAppUpdate("Update manifest is too large")
        AppUpdateManifest.decode(String(bytes, 0, length, Charsets.UTF_8), context.packageName)
    }

    suspend fun download(manifest: AppUpdateManifest, onProgress: (Int) -> Unit) {
        if (!directory.isDirectory && !directory.mkdirs()) throw IOException("Cannot create update directory")
        val partial = File(directory, "partial.apk")
        val job = currentCoroutineContext()
        try {
            request("/app.apk") { connection ->
                val declared = connection.contentLengthLong
                if (declared >= 0 && declared != manifest.size) throw InvalidAppUpdate("APK size changed")
                val digest = MessageDigest.getInstance("SHA-256")
                var received = 0L
                connection.inputStream.use { stream ->
                    FileOutputStream(partial).use { output ->
                        val buffer = ByteArray(32 * 1024)
                        while (true) {
                            job.ensureActive()
                            val count = stream.read(buffer)
                            if (count == -1) break
                            received += count
                            if (received > manifest.size) throw InvalidAppUpdate("APK exceeded its advertised size")
                            digest.update(buffer, 0, count)
                            output.write(buffer, 0, count)
                            onProgress((received * 100 / manifest.size).toInt())
                        }
                        output.fd.sync()
                    }
                }
                if (received != manifest.size || digest.digest().toHexString() != manifest.sha256) {
                    throw InvalidAppUpdate("APK checksum or size changed")
                }
                verifyIdentity(partial, manifest.version)
                Files.move(partial.toPath(), cachedApk.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            }
        } finally {
            partial.delete()
        }
    }

    fun verifyCached(manifest: AppUpdateManifest) {
        if (!cachedApk.isFile || cachedApk.length() != manifest.size) throw InvalidAppUpdate("Downloaded APK is unavailable")
        val digest = MessageDigest.getInstance("SHA-256")
        cachedApk.inputStream().use { input ->
            val buffer = ByteArray(32 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count == -1) break
                digest.update(buffer, 0, count)
            }
        }
        if (digest.digest().toHexString() != manifest.sha256) throw InvalidAppUpdate("Downloaded APK checksum changed")
        verifyIdentity(cachedApk, manifest.version)
    }

    @Suppress("DEPRECATION") // The int-flags overload also runs on Android 12.
    private fun verifyIdentity(apk: File, expectedVersion: Long) {
        val manager = context.packageManager
        val flags = PackageManager.GET_SIGNING_CERTIFICATES
        val update = manager.getPackageArchiveInfo(apk.absolutePath, flags)
        val installed = manager.getPackageInfo(context.packageName, flags)
        if (update == null || update.packageName != installed.packageName || update.longVersionCode != expectedVersion ||
            update.longVersionCode <= installed.longVersionCode
        ) throw InvalidAppUpdate("APK has the wrong application ID or version")
        val installedSigners = installed.signers()
        if (installedSigners.isEmpty() || installedSigners != update.signers()) {
            throw InvalidAppUpdate("APK signing certificate does not match the installed app")
        }
    }

    private fun PackageInfo.signers() = signingInfo?.apkContentsSigners.orEmpty().toSet()

    private inline fun <T> request(path: String, read: (HttpURLConnection) -> T): T {
        val connection = URL("http://100.123.0.121:8768$path").openConnection(Proxy.NO_PROXY) as HttpURLConnection
        connection.connectTimeout = 6000
        connection.readTimeout = 15000
        connection.instanceFollowRedirects = false
        connection.useCaches = false
        try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) throw IOException("Update server HTTP ${connection.responseCode}")
            return read(connection)
        } finally {
            connection.disconnect()
        }
    }
}
