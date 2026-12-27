/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.core.updater

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.routercontrol.app.BuildConfig
import com.routercontrol.app.domain.model.GitHubReleaseInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit

sealed class UpdateCheckResult {
    data class UpdateAvailable(val release: GitHubReleaseInfo) : UpdateCheckResult()
    data class UpToDate(val currentVersion: String) : UpdateCheckResult()
    data class Error(val message: String) : UpdateCheckResult()
}

/**
 * Live In-Place APK Updater powered by GitHub Releases.
 * Checks https://api.github.com/repos/madalee100/RouterControl/releases/latest,
 * verifies SHA-256 checksum when published, and launches Android PackageInstaller
 * via FileProvider so the user upgrades without uninstalling or losing saved data.
 */
class GitHubReleaseUpdater(
    private val context: Context,
    private val repoSlug: String = BuildConfig.GITHUB_REPO
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun checkForUpdate(
        currentVersionName: String = BuildConfig.VERSION_NAME
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url("https://api.github.com/repos/$repoSlug/releases/latest")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "RouterControl-Android/$currentVersionName")
                .build()

            client.newCall(request).execute().use { response ->
                if (response.code == 404) {
                    return@withContext UpdateCheckResult.UpToDate(currentVersionName)
                }
                if (!response.isSuccessful) {
                    return@withContext UpdateCheckResult.Error("GitHub API HTTP ${response.code}")
                }
                val body = response.body?.string().orEmpty()
                val root = json.parseToJsonElement(body).jsonObject
                val tagName = root["tag_name"]?.jsonPrimitive?.content.orEmpty()
                val releaseNotes = root["body"]?.jsonPrimitive?.content.orEmpty()
                val publishedAt = root["published_at"]?.jsonPrimitive?.content.orEmpty()
                val assets = root["assets"]?.jsonArray.orEmpty()

                val apkAsset = assets.firstOrNull {
                    it.jsonObject["name"]?.jsonPrimitive?.content.orEmpty().endsWith(".apk", ignoreCase = true)
                }?.jsonObject

                val shaAsset = assets.firstOrNull {
                    it.jsonObject["name"]?.jsonPrimitive?.content.orEmpty().endsWith(".sha256", ignoreCase = true)
                }?.jsonObject

                val apkUrl = apkAsset?.get("browser_download_url")?.jsonPrimitive?.content.orEmpty()
                val shaUrl = shaAsset?.get("browser_download_url")?.jsonPrimitive?.content

                if (apkUrl.isBlank()) {
                    return@withContext UpdateCheckResult.UpToDate(currentVersionName)
                }

                if (isNewerVersion(tagName, currentVersionName)) {
                    UpdateCheckResult.UpdateAvailable(
                        GitHubReleaseInfo(
                            tagName = tagName,
                            versionCode = parseVersionCode(tagName),
                            releaseNotes = releaseNotes,
                            apkDownloadUrl = apkUrl,
                            sha256Url = shaUrl,
                            publishedAt = publishedAt
                        )
                    )
                } else {
                    UpdateCheckResult.UpToDate(currentVersionName)
                }
            }
        }.getOrElse { e ->
            UpdateCheckResult.Error(e.message ?: "Update check failed")
        }
    }

    suspend fun downloadAndVerifyApk(
        release: GitHubReleaseInfo,
        onProgress: (Float) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val updateDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val apkFile = File(updateDir, "RouterControl-${release.tagName}.apk")

            val req = Request.Builder().url(release.apkDownloadUrl).build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Download failed: HTTP ${resp.code}")
                val body = resp.body ?: error("Empty APK response")
                val totalBytes = body.contentLength().coerceAtLeast(1L)
                var downloaded = 0L
                body.byteStream().use { input ->
                    apkFile.outputStream().use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            onProgress((downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f))
                        }
                    }
                }
            }

            if (!release.sha256Url.isNullOrBlank()) {
                val expectedSha = fetchText(release.sha256Url).trim().split(Regex("\\s+")).firstOrNull()?.lowercase()
                val actualSha = computeSha256(apkFile).lowercase()
                if (!expectedSha.isNullOrBlank() && expectedSha != actualSha) {
                    apkFile.delete()
                    error("SHA-256 verification failed! Expected $expectedSha, got $actualSha")
                }
            }

            // Pre-flight check: detect signing certificate mismatch before Android fails with "App not installed"
            val sigIssue = checkSigningCompatibility(apkFile)
            if (sigIssue != null) {
                error(sigIssue)
            }
            apkFile
        }
    }

    /**
     * Compares the downloaded APK's signing certificate against the currently installed app.
     * Prevents Android's cryptic "App not installed" failure by explaining the exact cause.
     */
    private fun checkSigningCompatibility(apkFile: File): String? = runCatching {
        val pm = context.packageManager
        val isArabic = Locale.getDefault().language.startsWith("ar")
        val installedSigs = getInstalledSigningDigests(pm, context.packageName)
        val archiveSigs = getArchiveSigningDigests(pm, apkFile.absolutePath)
        if (installedSigs.isNotEmpty() && archiveSigs.isNotEmpty() && installedSigs.intersect(archiveSigs).isEmpty()) {
            if (isArabic) {
                "اختلاف توقيع التطبيق (سبب App not installed): النسخة المثبتة موقّعة بمفتاح مختلف عن التحديث. احذف التطبيق مرة واحدة ثم ثبّت آخر إصدار — وبعد إضافة مفتاح التوقيع الدائم في GitHub ستعمل كل التحديثات مباشرة بدون حذف."
            } else {
                "Signing key mismatch (causes 'App not installed'): this release was signed with a different certificate than the installed app. Uninstall once and install the new APK — configure KEYSTORE_BASE64 in GitHub Secrets for permanent in-place updates."
            }
        } else {
            null
        }
    }.getOrNull()

    @Suppress("DEPRECATION")
    private fun getInstalledSigningDigests(pm: PackageManager, packageName: String): Set<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = pm.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            val signers = info.signingInfo?.apkContentsSigners.orEmpty()
            signers.map { sha256Bytes(it.toByteArray()) }.toSet()
        } else {
            val info = pm.getPackageInfo(packageName, PackageManager.GET_SIGNATURES)
            info.signatures.orEmpty().map { sha256Bytes(it.toByteArray()) }.toSet()
        }
    }

    @Suppress("DEPRECATION")
    private fun getArchiveSigningDigests(pm: PackageManager, apkPath: String): Set<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = pm.getPackageArchiveInfo(apkPath, PackageManager.GET_SIGNING_CERTIFICATES)
            val signers = info?.signingInfo?.apkContentsSigners.orEmpty()
            signers.map { sha256Bytes(it.toByteArray()) }.toSet()
        } else {
            val info = pm.getPackageArchiveInfo(apkPath, PackageManager.GET_SIGNATURES)
            info?.signatures.orEmpty().map { sha256Bytes(it.toByteArray()) }.toSet()
        }
    }

    private fun sha256Bytes(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    fun canRequestPackageInstalls(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun openInstallPermissionSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    fun launchInPlaceInstaller(apkFile: File) {
        val apkUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(intent)
    }

    private fun fetchText(url: String): String {
        val req = Request.Builder().url(url).build()
        return client.newCall(req).execute().use { it.body?.string().orEmpty() }
    }

    companion object {
        fun computeSha256(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buf = ByteArray(16 * 1024)
                while (true) {
                    val r = input.read(buf)
                    if (r == -1) break
                    digest.update(buf, 0, r)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }

        fun isNewerVersion(remoteTag: String, currentVersion: String): Boolean {
            val remote = normalizeSemVer(remoteTag)
            val current = normalizeSemVer(currentVersion)
            for (i in 0 until 3) {
                if (remote[i] != current[i]) return remote[i] > current[i]
            }
            return false
        }

        fun parseVersionCode(tag: String): Int {
            val v = normalizeSemVer(tag)
            return v[0] * 10000 + v[1] * 100 + v[2]
        }

        private fun normalizeSemVer(raw: String): List<Int> {
            val clean = raw.trim().removePrefix("v").removePrefix("V").substringBefore("-")
            val parts = clean.split(".").mapNotNull { it.toIntOrNull() }
            return listOf(
                parts.getOrElse(0) { 0 },
                parts.getOrElse(1) { 0 },
                parts.getOrElse(2) { 0 }
            )
        }
    }
}
