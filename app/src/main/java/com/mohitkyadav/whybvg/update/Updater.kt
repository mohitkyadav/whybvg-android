package com.mohitkyadav.whybvg.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.mohitkyadav.whybvg.core.BvgClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext

/** A GitHub release that ships an APK. */
data class Release(
    val tag: String,
    val notes: List<String>,
    val apkUrl: String,
    val apkSize: Long,
    val pageUrl: String,
) {
    /** "v2.1" → "2.1", matching versionName. */
    val version: String get() = tag.removePrefix("v")
}

/**
 * Self-update from GitHub Releases (the app isn't on a store): find a newer
 * release, download its APK, make sure it's this app signed with the same key,
 * and hand it to the system installer, which asks the user to confirm.
 */
object Updater {
    private const val LATEST = "https://api.github.com/repos/mohitkyadav/whybvg-android/releases/latest"
    const val RELEASES_PAGE = "https://github.com/mohitkyadav/whybvg-android/releases/latest"

    // Checked on every app start, but switching back and forth between apps
    // counts as one: GitHub allows 60 unauthenticated requests an hour per IP
    // address, which phones on the same network share.
    private const val CHECK_EVERY_MS = 10 * 60 * 1000L
    // "Later" hides one version for this long, then asks again.
    private const val SNOOZE_MS = 3 * 24 * 60 * 60 * 1000L

    private const val K_CHECKED_AT = "checkedAt"
    private const val K_TAG = "tag"
    private const val K_NOTES = "notes"
    private const val K_APK_URL = "apkUrl"
    private const val K_APK_SIZE = "apkSize"
    private const val K_PAGE_URL = "pageUrl"
    private const val K_SNOOZED_TAG = "snoozedTag"
    private const val K_SNOOZED_AT = "snoozedAt"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("whybvg.update", Context.MODE_PRIVATE)

    fun installedVersion(context: Context): String =
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "0"

    /**
     * The newer release to offer, or null. Asks GitHub at most every
     * [CHECK_EVERY_MS]; in between, and when offline, reuses the last answer.
     */
    suspend fun check(context: Context): Release? = withContext(Dispatchers.IO) {
        val p = prefs(context)
        val now = System.currentTimeMillis()
        val latest = if (isCheckDue(now, p.getLong(K_CHECKED_AT, 0))) {
            runCatching { fetchLatest() }
                .onSuccess { save(context, it, now) }
                .getOrElse { cached(context) }
        } else {
            cached(context)
        }
        val newer = latest?.takeIf { isNewer(it.version, installedVersion(context)) }
        if (newer == null) updatesDir(context).deleteRecursively() // already installed: drop the APK
        newer
    }

    /** Also due when the last check is in the future (the phone's clock was set back). */
    fun isCheckDue(now: Long, checkedAt: Long): Boolean = now - checkedAt !in 0 until CHECK_EVERY_MS

    fun isSnoozed(context: Context, release: Release): Boolean {
        val p = prefs(context)
        return p.getString(K_SNOOZED_TAG, null) == release.tag &&
            System.currentTimeMillis() - p.getLong(K_SNOOZED_AT, 0) < SNOOZE_MS
    }

    fun snooze(context: Context, release: Release) {
        prefs(context).edit()
            .putString(K_SNOOZED_TAG, release.tag)
            .putLong(K_SNOOZED_AT, System.currentTimeMillis())
            .apply()
    }

    /**
     * Downloads the release's APK into the app's cache, reporting progress
     * (0–1, or null while the size is unknown). Reuses a finished download.
     */
    suspend fun download(context: Context, release: Release, onProgress: (Float?) -> Unit): File =
        withContext(Dispatchers.IO) {
            val dir = updatesDir(context).apply { mkdirs() }
            val file = File(dir, "whybvg-${release.version}.apk")
            if (file.exists() && file.length() == release.apkSize) return@withContext file
            dir.listFiles()?.forEach { it.delete() } // older or partial downloads

            val part = File(dir, file.name + ".part")
            val conn = (URL(release.apkUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "whybvg-android")
            }
            try {
                // GitHub redirects to its file CDN; stay on https throughout.
                if (conn.responseCode != 200 || conn.url.protocol != "https") throw IOException("HTTP ${conn.responseCode}")
                val total = conn.contentLengthLong.takeIf { it > 0 } ?: release.apkSize.takeIf { it > 0 }
                var done = 0L
                var lastPercent = -1
                onProgress(if (total == null) null else 0f)
                conn.inputStream.use { input ->
                    part.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            coroutineContext.ensureActive()
                            val n = input.read(buffer)
                            if (n < 0) break
                            output.write(buffer, 0, n)
                            done += n
                            if (total != null) {
                                val percent = (done * 100 / total).toInt()
                                if (percent != lastPercent) {
                                    lastPercent = percent
                                    onProgress(done.toFloat() / total)
                                }
                            }
                        }
                    }
                }
                if (release.apkSize > 0 && done != release.apkSize) throw IOException("Incomplete download")
                if (!part.renameTo(file)) throw IOException("Couldn't save the download")
                file
            } catch (e: Throwable) {
                part.delete()
                throw e
            } finally {
                conn.disconnect()
            }
        }

    /**
     * True only for this app signed with exactly the installed app's
     * certificates. Fails closed: anything unreadable counts as a mismatch.
     */
    fun isSameApp(context: Context, apk: File): Boolean = try {
        val pm = context.packageManager
        val archive = archiveInfo(pm, apk) ?: error("Unreadable APK")
        val installed = pm.getPackageInfo(context.packageName, SIGNATURES)
        archive.packageName == context.packageName &&
            signerHashes(archive).let { it.isNotEmpty() && it == signerHashes(installed) }
    } catch (_: Exception) {
        false
    }

    fun canInstall(context: Context): Boolean = context.packageManager.canRequestPackageInstalls()

    /** The system screen that lets this app install updates ("Install unknown apps"). */
    fun permissionIntent(context: Context): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))

    /** Opens the system installer for [apk]; it asks the user to confirm the update. */
    fun installIntent(context: Context, apk: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", apk)
        return Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    /** Numeric, part by part: "2.10" > "2.9", "2.1" > "2.0.9". */
    fun isNewer(candidate: String, installed: String): Boolean {
        val a = candidate.removePrefix("v").split(".").map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
        val b = installed.removePrefix("v").split(".").map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    // -- GitHub ---------------------------------------------------------------

    private fun fetchLatest(): Release? {
        val conn = (URL(LATEST).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 10_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "whybvg-android")
        }
        try {
            if (conn.responseCode == 404) return null // no releases yet
            if (conn.responseCode != 200) throw IOException("HTTP ${conn.responseCode}")
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            return parse(BvgClient.json.parseToJsonElement(body).jsonObject)
        } finally {
            conn.disconnect()
        }
    }

    private fun parse(o: JsonObject): Release? {
        val tag = o["tag_name"]?.jsonPrimitive?.content ?: return null
        val apk = o["assets"]?.jsonArray
            ?.map { it.jsonObject }
            ?.firstOrNull { it["name"]?.jsonPrimitive?.content?.endsWith(".apk") == true }
            ?: return null
        val url = apk["browser_download_url"]?.jsonPrimitive?.content ?: return null
        if (!isTrusted(url)) return null
        return Release(
            tag = tag,
            notes = bullets(o["body"]?.jsonPrimitive?.content.orEmpty()),
            apkUrl = url,
            apkSize = apk["size"]?.jsonPrimitive?.longOrNull ?: 0,
            pageUrl = o["html_url"]?.jsonPrimitive?.content?.takeIf(::isTrusted) ?: RELEASES_PAGE,
        )
    }

    /** The "- …" lines of the release notes, without markdown. */
    private fun bullets(body: String): List<String> =
        body.lineSequence()
            .map { it.trim() }
            .filter { it.startsWith("- ") || it.startsWith("* ") }
            .map { it.drop(2).replace("`", "").replace("**", "").trim() }
            .filter { it.isNotEmpty() }
            .take(8)
            .toList()

    private fun isTrusted(url: String): Boolean {
        val uri = Uri.parse(url)
        return uri.scheme == "https" && uri.host == "github.com" &&
            uri.path.orEmpty().startsWith("/mohitkyadav/whybvg-android/")
    }

    // -- Storage --------------------------------------------------------------

    private fun updatesDir(context: Context) = File(context.cacheDir, "updates")

    private fun cached(context: Context): Release? {
        val p = prefs(context)
        return Release(
            tag = p.getString(K_TAG, null) ?: return null,
            notes = p.getString(K_NOTES, null)?.split('\n')?.filter { it.isNotEmpty() }.orEmpty(),
            apkUrl = p.getString(K_APK_URL, null) ?: return null,
            apkSize = p.getLong(K_APK_SIZE, 0),
            pageUrl = p.getString(K_PAGE_URL, null) ?: RELEASES_PAGE,
        )
    }

    private fun save(context: Context, release: Release?, now: Long) {
        val e = prefs(context).edit().putLong(K_CHECKED_AT, now)
        if (release == null) {
            e.remove(K_TAG).remove(K_NOTES).remove(K_APK_URL).remove(K_APK_SIZE).remove(K_PAGE_URL)
        } else {
            e.putString(K_TAG, release.tag)
                .putString(K_NOTES, release.notes.joinToString("\n"))
                .putString(K_APK_URL, release.apkUrl)
                .putLong(K_APK_SIZE, release.apkSize)
                .putString(K_PAGE_URL, release.pageUrl)
        }
        e.apply()
    }

    // -- Signatures -----------------------------------------------------------

    @Suppress("DEPRECATION")
    private val SIGNATURES =
        if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES

    private fun archiveInfo(pm: PackageManager, apk: File): PackageInfo? {
        val info = pm.getPackageArchiveInfo(apk.absolutePath, SIGNATURES) ?: return null
        // Some Android 9–11 builds only read an archive's signers when these point at it.
        info.applicationInfo?.apply {
            sourceDir = apk.absolutePath
            publicSourceDir = apk.absolutePath
        }
        return info
    }

    /** SHA-256 of every signer: the full set, since the order isn't guaranteed. */
    @Suppress("DEPRECATION")
    private fun signerHashes(info: PackageInfo): Set<String> {
        val signatures = if (Build.VERSION.SDK_INT >= 28) {
            info.signingInfo?.apkContentsSigners
        } else {
            info.signatures
        }
        return signatures.orEmpty().map { sig ->
            MessageDigest.getInstance("SHA-256").digest(sig.toByteArray()).joinToString("") { "%02x".format(it) }
        }.toSet()
    }
}
