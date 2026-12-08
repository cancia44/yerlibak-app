package com.example.data

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import com.example.model.ReportStatus
import com.example.model.UserReport
import com.example.model.UserReportsWrapper
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.util.Locale
import java.util.UUID

internal class ReportSyncManager(
    private val context: Context,
    private val prefs: SharedPreferences,
    private val moshi: Moshi,
    private val httpClient: OkHttpClient,
    private val githubPublisher: GitHubPublisher
) {
    private val reportsAdapter = moshi.adapter(UserReportsWrapper::class.java)
    private val reportsListAdapter = moshi.adapter<List<UserReport>>(
        Types.newParameterizedType(List::class.java, UserReport::class.java)
    )
    private val singleReportAdapter = moshi.adapter(UserReport::class.java)

    private val reportsCacheFile: File
        get() = File(context.filesDir, REPORTS_CACHE_FILENAME)

    private val incomingReportsCacheFile: File
        get() = File(context.filesDir, INCOMING_REPORTS_CACHE_FILENAME)

    fun isDeveloperModeUnlocked(): Boolean = prefs.getBoolean(KEY_DEVELOPER_MODE_UNLOCKED, false)

    fun setDeveloperModeUnlocked(unlocked: Boolean) {
        prefs.edit().putBoolean(KEY_DEVELOPER_MODE_UNLOCKED, unlocked).apply()
    }

    fun getAnonymousDeviceId(): String {
        val existing = prefs.getString(KEY_ANON_DEVICE_ID, null)?.trim()
        if (!existing.isNullOrEmpty()) return existing
        val generated = "YB-" + UUID.randomUUID().toString().replace("-", "").take(10).uppercase(Locale.ENGLISH)
        prefs.edit().putString(KEY_ANON_DEVICE_ID, generated).apply()
        return generated
    }

    fun buildSenderDeviceMetadata(): Triple<String, String, String> {
        val manufacturer = Build.MANUFACTURER.orEmpty().trim()
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ENGLISH) else it.toString() }
        val model = Build.MODEL.orEmpty().trim()
        val deviceModel = listOf(manufacturer, model)
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(" ")
            .ifBlank { "Android Cihaz" }
        val release = Build.VERSION.RELEASE.orEmpty().ifBlank { "?" }
        val platform = "Android $release (SDK ${Build.VERSION.SDK_INT})"
        return Triple(deviceModel, platform, getAnonymousDeviceId())
    }

    fun hasPendingReportsSync(): Boolean = prefs.getBoolean(KEY_PENDING_REPORTS_SYNC, false)

    fun setPendingReportsSync(pending: Boolean) {
        prefs.edit().putBoolean(KEY_PENDING_REPORTS_SYNC, pending).apply()
    }

    fun getPendingDeletedReportIds(): Set<String> {
        return prefs.getStringSet(KEY_PENDING_DELETED_REPORT_IDS, emptySet())?.toSet() ?: emptySet()
    }

    fun clearPendingDeletedReportIds() {
        prefs.edit().remove(KEY_PENDING_DELETED_REPORT_IDS).apply()
    }

    private fun recordPendingDeletedReportId(reportId: String) {
        val clean = reportId.trim()
        if (clean.isEmpty()) return
        val updated = HashSet(getPendingDeletedReportIds())
        updated.add(clean)
        prefs.edit().putStringSet(KEY_PENDING_DELETED_REPORT_IDS, updated).apply()
    }

    fun loadSubmittedReports(): List<UserReport> = readReportsFile(reportsCacheFile)

    fun loadIncomingReports(): List<UserReport> {
        val deletedIds = getPendingDeletedReportIds()
        return GitHubPublisher.mergeReports(
            readReportsFile(incomingReportsCacheFile),
            readReportsFile(reportsCacheFile)
        ).filterNot { it.id in deletedIds }
    }

    fun submitReport(
        report: UserReport,
        webhookUrl: String,
        githubToken: String,
        overrideApiBaseUrl: String? = null
    ): List<UserReport> {
        val (defaultModel, defaultPlatform, defaultDeviceId) = buildSenderDeviceMetadata()
        val combinedBarcodes = report.allBarcodes()
        val enrichedReport = report.copy(
            barkod = combinedBarcodes.joinToString(", "),
            barkodlar = combinedBarcodes,
            durumEtiketi = ReportStatus.PENDING,
            cihazModeli = report.cihazModeli.ifBlank { defaultModel },
            platform = report.platform.ifBlank { defaultPlatform },
            cihazKimligi = report.cihazKimligi.ifBlank { defaultDeviceId }
        )

        var deliveredRemotely = false
        if (webhookUrl.isNotBlank() &&
            (webhookUrl.startsWith("https://", ignoreCase = true) || webhookUrl.startsWith("http://", ignoreCase = true))
        ) {
            runCatching {
                val payload = singleReportAdapter.toJson(enrichedReport)
                val body = payload.toRequestBody("application/json; charset=utf-8".toMediaType())
                val request = Request.Builder().url(webhookUrl).post(body).build()
                httpClient.newCall(request).execute().use { resp ->
                    deliveredRemotely = resp.isSuccessful
                }
            }
        }

        if (githubToken.isNotBlank()) {
            val apiBaseUrl = overrideApiBaseUrl?.trim()?.ifEmpty { null }
                ?: GitHubPublisher.DEFAULT_GITHUB_CONTENTS_API_URL
            val existingIncoming = loadIncomingReports()
            val publishRes = githubPublisher.publishReportsToGitHub(
                token = githubToken,
                localReports = GitHubPublisher.mergeReports(listOf(enrichedReport), existingIncoming),
                removedReportIds = getPendingDeletedReportIds(),
                commitMessage = "Yeni kullanıcı bildirimi: ${enrichedReport.markaAdi}",
                apiBaseUrl = apiBaseUrl
            )
            if (publishRes is GitHubPublishResult.Success) {
                deliveredRemotely = true
                clearPendingDeletedReportIds()
            }
        }

        val savedReport = enrichedReport.copy(webhookIletildi = deliveredRemotely)
        val updatedMine = GitHubPublisher.mergeReports(listOf(savedReport), readReportsFile(reportsCacheFile))
        val updatedIncoming = GitHubPublisher.mergeReports(listOf(savedReport), readReportsFile(incomingReportsCacheFile))
        writeReportsFile(reportsCacheFile, updatedMine)
        writeReportsFile(incomingReportsCacheFile, updatedIncoming)
        return updatedMine
    }

    fun syncReportsFromCentralPool(
        remoteJsonUrl: String,
        webhookUrl: String,
        githubToken: String,
        overrideRemoteReportsUrl: String? = null,
        overrideApiBaseUrl: String? = null
    ): Pair<List<UserReport>, List<UserReport>> {
        val localMine = readReportsFile(reportsCacheFile)
        val localIncoming = readReportsFile(incomingReportsCacheFile)

        val rawReportsUrl = overrideRemoteReportsUrl?.trim()?.ifEmpty { null }
            ?: resolveSiblingUrl(remoteJsonUrl, GitHubPublisher.REPORTS_FILENAME)
        val remoteRaw = fetchReportsFromHttpEndpoint(rawReportsUrl)

        val remoteWebhook = if (webhookUrl.isNotBlank() && webhookUrl != rawReportsUrl) {
            fetchReportsFromHttpEndpoint(webhookUrl)
        } else {
            emptyList()
        }

        val apiBaseUrl = overrideApiBaseUrl?.trim()?.ifEmpty { null }
            ?: GitHubPublisher.DEFAULT_GITHUB_CONTENTS_API_URL
        val remoteApi = if (githubToken.isNotBlank()) {
            githubPublisher.fetchReportsFromGitHubApi(githubToken, apiBaseUrl).orEmpty()
        } else {
            emptyList()
        }

        val deletedIds = getPendingDeletedReportIds()
        val mergedIncoming = GitHubPublisher.mergeReports(
            localIncoming,
            localMine,
            remoteRaw,
            remoteWebhook,
            remoteApi
        ).filterNot { it.id in deletedIds }
        writeReportsFile(incomingReportsCacheFile, mergedIncoming)

        val myDeviceId = getAnonymousDeviceId()
        val myIds = localMine.map { it.id }.toSet()
        val updatedMine = mergedIncoming.filter { report ->
            report.id in myIds || (report.cihazKimligi.isNotBlank() && report.cihazKimligi == myDeviceId)
        }
        writeReportsFile(reportsCacheFile, updatedMine)

        return updatedMine to mergedIncoming
    }

    fun updateReportStatus(
        reportId: String,
        newStatus: String,
        githubToken: String,
        overrideApiBaseUrl: String? = null
    ): Triple<List<UserReport>, List<UserReport>, Boolean> {
        val deletedIds = getPendingDeletedReportIds()
        val updatedIncoming = GitHubPublisher.mergeReports(
            readReportsFile(incomingReportsCacheFile),
            readReportsFile(reportsCacheFile)
        ).filterNot { it.id in deletedIds }.map { item ->
            if (item.id == reportId) item.copy(durumEtiketi = newStatus) else item
        }
        val updatedMine = readReportsFile(reportsCacheFile)
            .filterNot { it.id in deletedIds }
            .map { item ->
                if (item.id == reportId) item.copy(durumEtiketi = newStatus) else item
            }
        writeReportsFile(incomingReportsCacheFile, updatedIncoming)
        writeReportsFile(reportsCacheFile, updatedMine)

        var syncedRemotely = false
        if (githubToken.isNotBlank()) {
            val apiBaseUrl = overrideApiBaseUrl?.trim()?.ifEmpty { null }
                ?: GitHubPublisher.DEFAULT_GITHUB_CONTENTS_API_URL
            val res = githubPublisher.publishReportsToGitHub(
                token = githubToken,
                localReports = updatedIncoming,
                removedReportIds = deletedIds,
                commitMessage = "Bildirim durumu güncellendi: $reportId -> $newStatus",
                apiBaseUrl = apiBaseUrl
            )
            syncedRemotely = res is GitHubPublishResult.Success
            if (syncedRemotely) {
                clearPendingDeletedReportIds()
            }
        }
        setPendingReportsSync(!syncedRemotely)
        return Triple(updatedMine, updatedIncoming, syncedRemotely)
    }

    fun rejectOrDeleteReport(
        reportId: String,
        githubToken: String,
        overrideApiBaseUrl: String? = null
    ): Triple<List<UserReport>, List<UserReport>, Boolean> {
        recordPendingDeletedReportId(reportId)
        val deletedIds = getPendingDeletedReportIds()
        val updatedIncoming = GitHubPublisher.mergeReports(
            readReportsFile(incomingReportsCacheFile),
            readReportsFile(reportsCacheFile)
        ).filterNot { it.id in deletedIds }
        val updatedMine = readReportsFile(reportsCacheFile)
            .filterNot { it.id in deletedIds }
        writeReportsFile(incomingReportsCacheFile, updatedIncoming)
        writeReportsFile(reportsCacheFile, updatedMine)

        var syncedRemotely = false
        if (githubToken.isNotBlank()) {
            val apiBaseUrl = overrideApiBaseUrl?.trim()?.ifEmpty { null }
                ?: GitHubPublisher.DEFAULT_GITHUB_CONTENTS_API_URL
            val res = githubPublisher.publishReportsToGitHub(
                token = githubToken,
                localReports = updatedIncoming,
                removedReportIds = deletedIds,
                commitMessage = "Bildirim reddedildi ve silindi: $reportId",
                apiBaseUrl = apiBaseUrl
            )
            syncedRemotely = res is GitHubPublishResult.Success
            if (syncedRemotely) {
                clearPendingDeletedReportIds()
            }
        }
        setPendingReportsSync(!syncedRemotely)
        return Triple(updatedMine, updatedIncoming, syncedRemotely)
    }

    private fun fetchReportsFromHttpEndpoint(url: String): List<UserReport> {
        if (url.isBlank() || (!url.startsWith("https://", ignoreCase = true) && !url.startsWith("http://", ignoreCase = true))) {
            return emptyList()
        }
        return runCatching {
            val request = Request.Builder().url(url).get().build()
            httpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching emptyList()
                val bodyText = resp.body?.string()?.trim().orEmpty()
                if (bodyText.isEmpty()) return@runCatching emptyList()
                if (bodyText.startsWith("[")) {
                    reportsListAdapter.fromJson(bodyText).orEmpty()
                } else {
                    reportsAdapter.fromJson(bodyText)?.bildirimler.orEmpty()
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun resolveSiblingUrl(indexUrl: String, fileName: String): String {
        val resolved = indexUrl.toHttpUrlOrNull()?.resolve(fileName)?.toString()
        if (!resolved.isNullOrBlank()) return resolved
        val base = indexUrl.substringBeforeLast('/')
        return "$base/$fileName"
    }

    private fun readReportsFile(file: File): List<UserReport> {
        if (!file.exists()) return emptyList()
        return runCatching {
            val json = file.readText(Charsets.UTF_8)
            reportsAdapter.fromJson(json)?.bildirimler.orEmpty().map { report ->
                val codes = report.allBarcodes()
                val normalizedStatus = if (report.durumEtiketi.isBlank()) ReportStatus.PENDING else report.durumEtiketi
                report.copy(
                    durumEtiketi = normalizedStatus,
                    barkodlar = codes,
                    barkod = codes.joinToString(", ")
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun writeReportsFile(file: File, reports: List<UserReport>) {
        runCatching {
            file.writeText(
                reportsAdapter.toJson(UserReportsWrapper(reports)),
                Charsets.UTF_8
            )
        }
    }

    companion object {
        private const val REPORTS_CACHE_FILENAME = "reports_cache.json"
        private const val INCOMING_REPORTS_CACHE_FILENAME = "incoming_reports_cache.json"
        private const val KEY_DEVELOPER_MODE_UNLOCKED = "developer_mode_unlocked"
        private const val KEY_ANON_DEVICE_ID = "anonymous_device_id"
        private const val KEY_PENDING_REPORTS_SYNC = "pending_reports_sync"
        private const val KEY_PENDING_DELETED_REPORT_IDS = "pending_deleted_report_ids"
    }
}
