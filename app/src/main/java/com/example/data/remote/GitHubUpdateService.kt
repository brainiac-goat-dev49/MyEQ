package com.example.data.remote

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.MainActivity
import com.example.R
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Headers
import retrofit2.http.Path

@JsonClass(generateAdapter = true)
data class GitHubAssetDto(
  val name: String,
  val size: Long,
  @Json(name = "browser_download_url") val downloadUrl: String,
  @Json(name = "content_type") val contentType: String? = null,
  @Json(name = "updated_at") val updatedAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class GitHubReleaseDto(
  @Json(name = "tag_name") val tagName: String,
  val name: String? = null,
  val body: String? = null,
  @Json(name = "html_url") val htmlUrl: String,
  val prerelease: Boolean = false,
  @Json(name = "published_at") val publishedAt: String? = null,
  val assets: List<GitHubAssetDto> = emptyList(),
)

interface GitHubApi {
  @Headers("Accept: application/vnd.github+json", "User-Agent: MyEQ-Android-Updater")
  @GET("repos/{owner}/{repo}/releases/latest")
  suspend fun getLatestRelease(
    @Path("owner") owner: String,
    @Path("repo") repo: String,
  ): GitHubReleaseDto

  @Headers("Accept: application/vnd.github+json", "User-Agent: MyEQ-Android-Updater")
  @GET("repos/{owner}/{repo}/releases/tags/{tag}")
  suspend fun getReleaseByTag(
    @Path("owner") owner: String,
    @Path("repo") repo: String,
    @Path("tag") tag: String,
  ): GitHubReleaseDto

  @Headers("Accept: application/vnd.github+json", "User-Agent: MyEQ-Android-Updater")
  @GET("repos/{owner}/{repo}/releases")
  suspend fun getReleases(
    @Path("owner") owner: String,
    @Path("repo") repo: String,
  ): List<GitHubReleaseDto>
}

data class ParsedGitHubTarget(
  val owner: String,
  val repo: String,
  val explicitTag: String?,
)

sealed interface UpdateCheckResult {
  data object Idle : UpdateCheckResult
  data object Checking : UpdateCheckResult
  data class UpToDate(val currentVersion: String, val latestTag: String) : UpdateCheckResult
  data class UpdateAvailable(
    val currentVersion: String,
    val latestTag: String,
    val title: String,
    val releaseNotes: String,
    val releasePageUrl: String,
    val apkAsset: GitHubAssetDto?,
  ) : UpdateCheckResult
  data class Error(val message: String) : UpdateCheckResult
}

sealed interface ApkDownloadState {
  data object Idle : ApkDownloadState
  data class Downloading(val progressPercent: Int) : ApkDownloadState
  data class ReadyToInstall(val apkFile: File) : ApkDownloadState
  data class Error(val message: String) : ApkDownloadState
}

class GitHubUpdateService(private val context: Context) {
  private val okHttpClient: OkHttpClient = OkHttpClient.Builder().build()
  private val moshi: Moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()

  private val api: GitHubApi =
    Retrofit.Builder()
      .baseUrl("https://api.github.com/")
      .client(okHttpClient)
      .addConverterFactory(MoshiConverterFactory.create(moshi))
      .build()
      .create(GitHubApi::class.java)

  suspend fun checkForUpdate(repoInput: String, currentVersion: String): UpdateCheckResult =
    withContext(Dispatchers.IO) {
      val target =
        parseGitHubTarget(repoInput)
          ?: return@withContext UpdateCheckResult.Error(
            "Enter a valid GitHub repo (e.g. brainiac-goat-dev49/MyEQ or full release URL)."
          )

      runCatching {
        val release = fetchTargetRelease(target)
          ?: return@runCatching UpdateCheckResult.Error(
            "No published releases found at github.com/${target.owner}/${target.repo}/releases."
          )

        val apkAsset =
          release.assets.firstOrNull { it.name.equals("MyEQ.apk", ignoreCase = true) }
            ?: release.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }

        val extractedVersion =
          extractMetaVersion(release.body)
            ?: extractSemverFromRelease(release.tagName, release.name, apkAsset?.name)

        val isUpdateAvailable =
          when {
            extractedVersion != null -> isNewerVersion(currentVersion, extractedVersion)
            release.tagName.equals("latest", ignoreCase = true) -> apkAsset != null
            else -> false
          }

        if (isUpdateAvailable) {
          val displayTag =
            if (extractedVersion != null && release.tagName.equals("latest", ignoreCase = true)) {
              "v$extractedVersion (latest)"
            } else {
              release.tagName
            }
          val cleanedNotes =
            cleanReleaseNotes(release.body)
              ?: "Latest build available from ${target.owner}/${target.repo}."
          UpdateCheckResult.UpdateAvailable(
            currentVersion = currentVersion,
            latestTag = displayTag,
            title = release.name?.takeIf { it.isNotBlank() } ?: release.tagName,
            releaseNotes = cleanedNotes,
            releasePageUrl = release.htmlUrl,
            apkAsset = apkAsset,
          )
        } else {
          UpdateCheckResult.UpToDate(
            currentVersion = currentVersion,
            latestTag = extractedVersion?.let { "v$it" } ?: release.tagName,
          )
        }
      }.getOrElse { err ->
        val msg =
          when {
            err is HttpException && err.code() == 404 ->
              "No public release found for ${target.owner}/${target.repo}."
            err is HttpException && err.code() == 403 ->
              "GitHub API rate limit reached. Try again shortly."
            else -> err.message ?: "Unable to reach GitHub Releases."
          }
        UpdateCheckResult.Error(msg)
      }
    }

  private suspend fun fetchTargetRelease(target: ParsedGitHubTarget): GitHubReleaseDto? {
    if (target.explicitTag != null) {
      val byTag = runCatchingIgnore404 {
        api.getReleaseByTag(target.owner, target.repo, target.explicitTag)
      }
      if (byTag != null) return byTag
    }

    val latest = runCatchingIgnore404 { api.getLatestRelease(target.owner, target.repo) }
    if (latest != null) return latest

    val latestTag = runCatchingIgnore404 {
      api.getReleaseByTag(target.owner, target.repo, "latest")
    }
    if (latestTag != null) return latestTag

    val allReleases = runCatchingIgnore404 { api.getReleases(target.owner, target.repo) }
    return allReleases?.firstOrNull()
  }

  private suspend fun <T> runCatchingIgnore404(block: suspend () -> T): T? {
    return try {
      block()
    } catch (e: HttpException) {
      if (e.code() == 404) null else throw e
    }
  }

  fun downloadApk(downloadUrl: String, fileName: String): Flow<ApkDownloadState> =
    flow {
      emit(ApkDownloadState.Downloading(0))
      val request =
        Request.Builder().url(downloadUrl).header("User-Agent", "MyEQ-Android-Updater").build()
      val response = okHttpClient.newCall(request).execute()
      if (!response.isSuccessful) {
        emit(ApkDownloadState.Error("Download failed (HTTP ${response.code})."))
        return@flow
      }

      val body =
        response.body
          ?: run {
            emit(ApkDownloadState.Error("Empty APK download response."))
            return@flow
          }

      val updateDir = File(context.cacheDir, "updates").apply { mkdirs() }
      val targetFile = File(updateDir, fileName.ifBlank { "MyEQ-update.apk" })
      val totalBytes = body.contentLength()
      var downloadedBytes = 0L

      body.byteStream().use { input ->
        targetFile.outputStream().use { output ->
          val buffer = ByteArray(8192)
          var lastReported = -1
          while (true) {
            val read = input.read(buffer)
            if (read == -1) break
            output.write(buffer, 0, read)
            downloadedBytes += read
            if (totalBytes > 0) {
              val pct = ((downloadedBytes * 100) / totalBytes).toInt().coerceIn(0, 100)
              if (pct != lastReported) {
                lastReported = pct
                emit(ApkDownloadState.Downloading(pct))
              }
            }
          }
          output.flush()
        }
      }
      emit(ApkDownloadState.ReadyToInstall(targetFile))
    }.flowOn(Dispatchers.IO)

  fun canRequestPackageInstalls(): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      context.packageManager.canRequestPackageInstalls()
    } else {
      true
    }
  }

  fun launchUnknownSourcesSettings() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val intent =
        Intent(
          Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
          Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      context.startActivity(intent)
    }
  }

  fun installApk(apkFile: File): Result<Unit> = runCatching {
    val contentUri =
      FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
    val installIntent =
      Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(contentUri, "application/vnd.android.package-archive")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    context.startActivity(installIntent)
  }

  fun showUpdateAvailableNotification(update: UpdateCheckResult.UpdateAvailable) {
    if (
      Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
          PackageManager.PERMISSION_GRANTED
    ) {
      return
    }

    val manager = context.getSystemService(NotificationManager::class.java)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val channel =
        NotificationChannel(
          UPDATE_CHANNEL_ID,
          "MyEQ App Updates",
          NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
          description = "Notifies when a new MyEQ release is available on GitHub"
        }
      manager.createNotificationChannel(channel)
    }

    val openIntent =
      PendingIntent.getActivity(
        context,
        2042,
        Intent(context, MainActivity::class.java).apply {
          addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
          putExtra(EXTRA_OPEN_UPDATE_MODAL, true)
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val notification =
      NotificationCompat.Builder(context, UPDATE_CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_eq_notification)
        .setContentTitle("MyEQ ${update.latestTag} Available")
        .setContentText("Installed v${update.currentVersion} · Tap to read release notes & update")
        .setStyle(
          NotificationCompat.BigTextStyle()
            .bigText("v${update.currentVersion} → ${update.latestTag}\n${update.releaseNotes}")
        )
        .setContentIntent(openIntent)
        .setAutoCancel(true)
        .setPriority(NotificationCompat.PRIORITY_DEFAULT)
        .build()

    runCatching { manager.notify(UPDATE_NOTIFICATION_ID, notification) }
  }

  fun cancelUpdateNotification() {
    val manager = context.getSystemService(NotificationManager::class.java)
    runCatching { manager.cancel(UPDATE_NOTIFICATION_ID) }
  }

  companion object {
    const val OFFICIAL_RELEASE_URL =
      "https://github.com/brainiac-goat-dev49/MyEQ/releases/tag/latest"
    const val EXTRA_OPEN_UPDATE_MODAL = "com.myeq.pap.OPEN_UPDATE_MODAL"
    private const val UPDATE_CHANNEL_ID = "myeq_app_updates"
    private const val UPDATE_NOTIFICATION_ID = 2042

    private val SEMVER_REGEX = Regex("""v?(\d+\.\d+(?:\.\d+)?)""", RegexOption.IGNORE_CASE)
    private val META_VERSION_REGEX =
      Regex("""<!--\s*MYEQ_META:[^>]*version=([0-9]+(?:\.[0-9]+)*)[^>]*-->""", RegexOption.IGNORE_CASE)
    private val HTML_COMMENT_REGEX = Regex("""<!--.*?-->""", setOf(RegexOption.DOT_MATCHES_ALL))

    internal fun parseGitHubTarget(rawInput: String): ParsedGitHubTarget? {
      val cleaned =
        rawInput
          .trim()
          .removePrefix("https://")
          .removePrefix("http://")
          .removePrefix("www.")
          .removePrefix("github.com/")
          .trim('/')

      val parts = cleaned.split("/").filter { it.isNotBlank() }
      if (parts.size < 2) return null

      val owner = parts[0]
      val repo = parts[1].removeSuffix(".git")
      val explicitTag =
        if (parts.size >= 5 && parts[2] == "releases" && parts[3] == "tag") {
          parts[4]
        } else if (parts.size >= 4 && parts[2] == "releases" && parts[3] == "latest") {
          "latest"
        } else {
          null
        }

      return ParsedGitHubTarget(owner = owner, repo = repo, explicitTag = explicitTag)
    }

    internal fun extractMetaVersion(body: String?): String? {
      if (body.isNullOrBlank()) return null
      return META_VERSION_REGEX.find(body)?.groupValues?.getOrNull(1)
    }

    internal fun cleanReleaseNotes(body: String?): String? {
      if (body.isNullOrBlank()) return null
      return body.replace(HTML_COMMENT_REGEX, "").trim().takeIf { it.isNotBlank() }
    }

    internal fun extractSemverFromRelease(
      tagName: String,
      releaseTitle: String?,
      assetName: String?,
    ): String? {
      return SEMVER_REGEX.find(tagName)?.groupValues?.getOrNull(1)
        ?: releaseTitle?.let { SEMVER_REGEX.find(it)?.groupValues?.getOrNull(1) }
        ?: assetName?.let { SEMVER_REGEX.find(it)?.groupValues?.getOrNull(1) }
    }

    internal fun isNewerVersion(current: String, latest: String): Boolean {
      val cParts = normalizeSemver(current)
      val lParts = normalizeSemver(latest)
      val maxLen = maxOf(cParts.size, lParts.size)
      for (i in 0 until maxLen) {
        val c = cParts.getOrElse(i) { 0 }
        val l = lParts.getOrElse(i) { 0 }
        if (l > c) return true
        if (l < c) return false
      }
      return false
    }

    private fun normalizeSemver(raw: String): List<Int> {
      return raw
        .trim()
        .removePrefix("v")
        .removePrefix("V")
        .substringBefore("-")
        .split(".")
        .map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
    }
  }
}
