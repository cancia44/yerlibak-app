package com.example.data

import android.content.Context
import com.example.model.BrandDatabase
import com.example.model.BrandItem
import com.example.model.UserReport
import com.squareup.moshi.JsonReader
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okio.buffer
import okio.sink
import okio.source
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

sealed class RemoteUpdateResult {
    data class Updated(val versionLabel: String, val brandCount: Int) : RemoteUpdateResult()
    data object UpToDate : RemoteUpdateResult()
    data object NoUrlConfigured : RemoteUpdateResult()
    data class OfflineOrError(val message: String) : RemoteUpdateResult()
}

class YerliBakRepository(private val context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val moshi: Moshi = Moshi.Builder().build()
    private val dbAdapter = moshi.adapter(BrandDatabase::class.java)

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    private val publishHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    private val githubPublisher by lazy { GitHubPublisher(moshi, publishHttpClient) }
    private val reportSyncManager by lazy {
        ReportSyncManager(context, prefs, moshi, httpClient, githubPublisher)
    }

    private val brandsCacheFile: File
        get() = File(context.filesDir, BRANDS_CACHE_FILENAME)

    fun isDarkTheme(): Boolean = prefs.getBoolean(KEY_DARK_THEME, false)

    fun setDarkTheme(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DARK_THEME, enabled).apply()
    }

    fun getRemoteJsonUrl(): String {
        val saved = prefs.getString(KEY_REMOTE_JSON_URL, DEFAULT_REMOTE_JSON_URL).orEmpty().trim()
        if (saved.isEmpty() || saved.contains("/cancia44/yerlibak-db/", ignoreCase = true)) {
            if (prefs.contains(KEY_REMOTE_JSON_URL)) {
                prefs.edit().remove(KEY_REMOTE_JSON_URL).apply()
            }
            return DEFAULT_REMOTE_JSON_URL
        }
        return saved
    }

    fun setRemoteJsonUrl(url: String) {
        val trimmed = url.trim()
        if (trimmed.isEmpty() || trimmed == DEFAULT_REMOTE_JSON_URL) {
            prefs.edit().remove(KEY_REMOTE_JSON_URL).apply()
        } else {
            prefs.edit().putString(KEY_REMOTE_JSON_URL, trimmed).apply()
        }
    }

    fun getWebhookUrl(): String = prefs.getString(KEY_WEBHOOK_URL, DEFAULT_WEBHOOK_URL) ?: ""

    fun setWebhookUrl(url: String) {
        prefs.edit().putString(KEY_WEBHOOK_URL, url.trim()).apply()
    }

    fun getLastSubmissionTimestampMs(): Long = prefs.getLong(KEY_LAST_SUBMISSION_MS, 0L)

    fun setLastSubmissionTimestampMs(timestampMs: Long) {
        prefs.edit().putLong(KEY_LAST_SUBMISSION_MS, timestampMs).apply()
    }

    fun getLastUpdateDate(): String = prefs.getString(KEY_LAST_UPDATE_DATE, DEFAULT_UPDATE_DATE) ?: DEFAULT_UPDATE_DATE

    fun setLastUpdateDate(date: String) {
        prefs.edit().putString(KEY_LAST_UPDATE_DATE, date.trim()).apply()
    }

    fun getGithubToken(): String = LocalTokenStore.loadToken(context)

    fun saveGithubToken(token: String) {
        LocalTokenStore.saveToken(context, token)
    }

    fun isDeveloperModeUnlocked(): Boolean = reportSyncManager.isDeveloperModeUnlocked()

    fun setDeveloperModeUnlocked(unlocked: Boolean) {
        reportSyncManager.setDeveloperModeUnlocked(unlocked)
    }

    fun buildSenderDeviceMetadata(): Triple<String, String, String> =
        reportSyncManager.buildSenderDeviceMetadata()

    fun getPendingPublishBrandIds(): Set<String> {
        return prefs.getStringSet(KEY_PENDING_PUBLISH_IDS, emptySet())
            ?.toSet()
            ?: emptySet()
    }

    private fun recordPendingPublishBrandId(brandId: String) {
        val cleanId = brandId.trim()
        if (cleanId.isEmpty()) return
        val updated = HashSet(getPendingPublishBrandIds())
        updated.add(cleanId)
        prefs.edit().putStringSet(KEY_PENDING_PUBLISH_IDS, updated).apply()
    }

    private fun clearPendingPublishBrandIds() {
        prefs.edit().remove(KEY_PENDING_PUBLISH_IDS).apply()
    }

    private fun todayFormatted(): String =
        SimpleDateFormat("dd.MM.yyyy", Locale("tr", "TR")).format(Date())

    suspend fun loadInitialDatabase(): BrandDatabase = withContext(Dispatchers.IO) {
        val cacheFile = brandsCacheFile
        if (cacheFile.exists()) {
            val embeddedHeader = readEmbeddedMetadata()
            val rawCached = runCatching {
                cacheFile.source().buffer().use { source ->
                    dbAdapter.fromJson(source)
                }
            }.getOrNull()?.takeIf { it.markalar.isNotEmpty() }

            if (rawCached != null && !isVersionNewer(candidate = embeddedHeader, current = rawCached)) {
                val cached = sanitizeDatabase(rawCached)
                val resolvedDate = cached.sonGuncelleme.ifBlank { cached.guncellemeTarihi }
                    .ifBlank { getLastUpdateDate() }
                val normalizedCached = cached.copy(
                    sonGuncelleme = resolvedDate,
                    guncellemeTarihi = resolvedDate
                )
                if (rawCached.markalar.size != normalizedCached.markalar.size ||
                    rawCached.markalar != normalizedCached.markalar
                ) {
                    saveDatabaseToCache(normalizedCached)
                }
                return@withContext normalizedCached
            }
        }

        val embedded = sanitizeDatabase(readEmbeddedDatabase())
        val initialDate = embedded.gorunenGuncellemeTarihi
        val synced = embedded.copy(
            sonGuncelleme = initialDate,
            guncellemeTarihi = initialDate
        )
        setLastUpdateDate(initialDate)
        saveDatabaseToCache(synced)
        synced
    }

    private fun readEmbeddedMetadata(): BrandDatabase {
        val assetCandidates = listOf(EMBEDDED_INDEX_FILENAME, LEGACY_EMBEDDED_ASSET_FILENAME)
        for (assetName in assetCandidates) {
            val parsed = runCatching {
                context.assets.open(assetName).source().buffer().use { source ->
                    JsonReader.of(source).use { reader ->
                        var version = 1
                        var label = "v1.0"
                        var updateDate = ""
                        var lastUpdate = ""
                        reader.beginObject()
                        while (reader.hasNext()) {
                            when (reader.nextName()) {
                                "veritabani_surumu" -> version = reader.nextInt()
                                "surum_etiketi" -> label = reader.nextString()
                                "guncelleme_tarihi" -> updateDate = reader.nextString()
                                "son_guncelleme" -> lastUpdate = reader.nextString()
                                "markalar" -> {
                                    reader.skipValue()
                                    return@use BrandDatabase(
                                        veritabaniSurumu = version,
                                        surumEtiketi = label,
                                        guncellemeTarihi = updateDate,
                                        sonGuncelleme = lastUpdate
                                    )
                                }
                                else -> reader.skipValue()
                            }
                        }
                        reader.endObject()
                        BrandDatabase(
                            veritabaniSurumu = version,
                            surumEtiketi = label,
                            guncellemeTarihi = updateDate,
                            sonGuncelleme = lastUpdate
                        )
                    }
                }
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return BrandDatabase()
    }

    private fun isVersionNewer(candidate: BrandDatabase, current: BrandDatabase): Boolean {
        if (candidate.veritabaniSurumu != current.veritabaniSurumu) {
            return candidate.veritabaniSurumu > current.veritabaniSurumu
        }
        return compareVersionLabels(candidate.surumEtiketi, current.surumEtiketi) > 0
    }

    private fun compareVersionLabels(v1: String, v2: String): Int {
        val parts1 = v1.trim().removePrefix("v").removePrefix("V").split(".").mapNotNull { it.toIntOrNull() }
        val parts2 = v2.trim().removePrefix("v").removePrefix("V").split(".").mapNotNull { it.toIntOrNull() }
        val maxLen = maxOf(parts1.size, parts2.size)
        for (i in 0 until maxLen) {
            val p1 = parts1.getOrElse(i) { 0 }
            val p2 = parts2.getOrElse(i) { 0 }
            if (p1 != p2) return p1.compareTo(p2)
        }
        return 0
    }

    private fun readEmbeddedDatabase(): BrandDatabase {
        val indexDb = runCatching {
            context.assets.open(EMBEDDED_INDEX_FILENAME).source().buffer().use { source ->
                dbAdapter.fromJson(source)
            }
        }.getOrNull() ?: run {
            return runCatching {
                context.assets.open(LEGACY_EMBEDDED_ASSET_FILENAME).source().buffer().use { source ->
                    dbAdapter.fromJson(source) ?: BrandDatabase()
                }
            }.getOrElse { BrandDatabase() }
        }

        if (indexDb.parcalar.isEmpty()) {
            return indexDb
        }

        val initialCapacity = indexDb.toplamMarka.takeIf { it > 0 } ?: (indexDb.parcalar.size * 15_000)
        val mergedBrands = ArrayList<BrandItem>(initialCapacity)
        if (indexDb.markalar.isNotEmpty()) {
            mergedBrands.addAll(indexDb.markalar)
        }

        for (rawShard in indexDb.parcalar) {
            val shardPath = rawShard.trim().removePrefix("./")
            if (shardPath.isEmpty()) continue
            val shardDb = context.assets.open(shardPath).source().buffer().use { source ->
                dbAdapter.fromJson(source)
            }
            if (shardDb != null && shardDb.markalar.isNotEmpty()) {
                mergedBrands.addAll(shardDb.markalar)
            }
        }

        return indexDb.copy(
            markalar = mergedBrands,
            toplamMarka = mergedBrands.size,
            parcalar = emptyList()
        )
    }

    private fun saveDatabaseToCache(database: BrandDatabase) {
        val cacheReadyDb = database.copy(
            toplamMarka = database.markalar.size,
            parcalar = emptyList()
        )
        runCatching {
            brandsCacheFile.sink().buffer().use { sink ->
                dbAdapter.toJson(sink, cacheReadyDb)
            }
        }
    }

    private fun resolveShardUrl(indexUrl: String, shardRef: String): String {
        val trimmed = shardRef.trim()
        if (trimmed.startsWith("https://", ignoreCase = true) || trimmed.startsWith("http://", ignoreCase = true)) {
            return trimmed
        }
        val cleanRef = trimmed.trimStart('.', '/')
        val resolved = indexUrl.toHttpUrlOrNull()?.resolve(cleanRef)?.toString()
        if (!resolved.isNullOrBlank()) return resolved
        val base = indexUrl.substringBeforeLast('/')
        return "$base/$cleanRef"
    }

    suspend fun checkRemoteUpdate(
        currentDb: BrandDatabase,
        forceUpdate: Boolean = false,
        overrideUrl: String? = null
    ): Pair<RemoteUpdateResult, BrandDatabase?> =
        withContext(Dispatchers.IO) {
            val url = overrideUrl?.trim()?.ifEmpty { null } ?: getRemoteJsonUrl()
            if (url.isBlank()) {
                return@withContext RemoteUpdateResult.NoUrlConfigured to null
            }
            if (!url.startsWith("https://", ignoreCase = true) && !url.startsWith("http://", ignoreCase = true)) {
                return@withContext RemoteUpdateResult.OfflineOrError(
                    "Geçersiz uzak JSON adresi. Çevrimdışı veritabanı kullanılıyor.\nHata: Geçersiz URL ($url)"
                ) to null
            }

            try {
                val request = Request.Builder().url(url).get().build()
                val parsedIndex = httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        val statusText = response.message.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""
                        return@withContext RemoteUpdateResult.OfflineOrError(
                            "Uzak sunucuya erişilemedi. Çevrimdışı mod aktif.\nHata: HTTP ${response.code}$statusText"
                        ) to null
                    }
                    val responseBody = response.body
                    val bodySource = responseBody?.source()
                    if (bodySource == null || bodySource.exhausted()) {
                        return@withContext RemoteUpdateResult.OfflineOrError(
                            "Uzak veri boş döndü. Çevrimdışı veritabanı korundu.\nHata: HTTP ${response.code} (boş yanıt)"
                        ) to null
                    }
                    val parsed = runCatching {
                        dbAdapter.fromJson(bodySource)
                    }.getOrNull()
                    if (parsed == null || (parsed.markalar.isEmpty() && parsed.parcalar.isEmpty())) {
                        return@withContext RemoteUpdateResult.OfflineOrError(
                            "Uzak JSON biçimi okunamadı. Yerel veritabanı korundu.\nHata: Geçersiz veya boş markalar listesi (HTTP ${response.code})"
                        ) to null
                    }
                    parsed
                }

                if (!forceUpdate && !isVersionNewer(candidate = parsedIndex, current = currentDb)) {
                    return@withContext RemoteUpdateResult.UpToDate to null
                }

                val mergedBrands = if (parsedIndex.parcalar.isNotEmpty()) {
                    val capacity = parsedIndex.toplamMarka.takeIf { it > 0 } ?: (parsedIndex.parcalar.size * 15_000)
                    val list = ArrayList<BrandItem>(capacity)
                    if (parsedIndex.markalar.isNotEmpty()) {
                        list.addAll(parsedIndex.markalar)
                    }
                    for (shardRef in parsedIndex.parcalar) {
                        val shardUrl = resolveShardUrl(url, shardRef)
                        val shardRequest = Request.Builder().url(shardUrl).get().build()
                        val shardDb = httpClient.newCall(shardRequest).execute().use { shardResp ->
                            if (!shardResp.isSuccessful) {
                                val statusText = shardResp.message.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""
                                return@withContext RemoteUpdateResult.OfflineOrError(
                                    "Veri parçası indirilemedi ($shardRef). Yerel veritabanı korundu.\nHata: HTTP ${shardResp.code}$statusText"
                                ) to null
                            }
                            val shardSource = shardResp.body?.source()
                            if (shardSource == null || shardSource.exhausted()) {
                                return@withContext RemoteUpdateResult.OfflineOrError(
                                    "Veri parçası boş döndü ($shardRef). Yerel veritabanı korundu.\nHata: HTTP ${shardResp.code} (boş yanıt)"
                                ) to null
                            }
                            runCatching { dbAdapter.fromJson(shardSource) }.getOrNull()
                        }
                        if (shardDb == null || shardDb.markalar.isEmpty()) {
                            return@withContext RemoteUpdateResult.OfflineOrError(
                                "Veri parçası okunamadı ($shardRef). Yerel veritabanı korundu.\nHata: Geçersiz veya boş parça verisi"
                            ) to null
                        }
                        list.addAll(shardDb.markalar)
                    }
                    list
                } else {
                    parsedIndex.markalar
                }

                if (mergedBrands.isEmpty()) {
                    return@withContext RemoteUpdateResult.OfflineOrError(
                        "Uzak JSON biçimi okunamadı. Yerel veritabanı korundu.\nHata: Birleştirilen marka listesi boş"
                    ) to null
                }

                val remoteDb = sanitizeDatabase(
                    parsedIndex.copy(
                        markalar = mergedBrands,
                        toplamMarka = mergedBrands.size,
                        parcalar = emptyList()
                    )
                )
                val remoteDate = remoteDb.sonGuncelleme.trim()
                    .ifEmpty { remoteDb.guncellemeTarihi.trim() }
                    .ifEmpty { todayFormatted() }
                val normalizedRemote = remoteDb.copy(
                    sonGuncelleme = remoteDate,
                    guncellemeTarihi = remoteDate
                )
                setLastUpdateDate(remoteDate)
                saveDatabaseToCache(normalizedRemote)
                return@withContext RemoteUpdateResult.Updated(
                    versionLabel = normalizedRemote.surumEtiketi,
                    brandCount = normalizedRemote.markalar.size
                ) to normalizedRemote
            } catch (e: Exception) {
                val errorType = e.javaClass.simpleName.ifBlank { "Exception" }
                val errorDetail = e.message?.takeIf { it.isNotBlank() } ?: e.toString()
                return@withContext RemoteUpdateResult.OfflineOrError(
                    "İnternet bağlantısı yok veya zaman aşımı. Çevrimdışı veritabanı aktif.\nHata ($errorType): $errorDetail"
                ) to null
            }
        }

    suspend fun toggleBrandStatus(currentDb: BrandDatabase, brandId: String): BrandDatabase =
        withContext(Dispatchers.IO) {
            val todayStr = todayFormatted()
            val updatedList = currentDb.markalar.map { brand ->
                if (brand.id == brandId) {
                    val newStatus = if (brand.isBoycott) BrandItem.STATUS_LOCAL else BrandItem.STATUS_BOYCOTT
                    brand.copy(durum = newStatus)
                } else {
                    brand
                }
            }
            val updatedDb = currentDb.copy(
                sonGuncelleme = todayStr,
                guncellemeTarihi = todayStr,
                markalar = updatedList
            )
            recordPendingPublishBrandId(brandId)
            setLastUpdateDate(todayStr)
            saveDatabaseToCache(updatedDb)
            updatedDb
        }

    suspend fun resetLocalCache(): BrandDatabase = withContext(Dispatchers.IO) {
        if (brandsCacheFile.exists()) {
            brandsCacheFile.delete()
        }
        prefs.edit().remove(KEY_REMOTE_JSON_URL).apply()
        clearPendingPublishBrandIds()
        val embedded = sanitizeDatabase(readEmbeddedDatabase())
        val initialDate = embedded.gorunenGuncellemeTarihi
        val synced = embedded.copy(
            sonGuncelleme = initialDate,
            guncellemeTarihi = initialDate
        )
        setLastUpdateDate(initialDate)
        saveDatabaseToCache(synced)
        synced
    }

    suspend fun resetLocalCacheAndFetchRemote(
        remoteUrl: String = DEFAULT_REMOTE_JSON_URL
    ): Pair<RemoteUpdateResult, BrandDatabase> = withContext(Dispatchers.IO) {
        val baseline = resetLocalCache()
        val (result, remoteDb) = checkRemoteUpdate(
            currentDb = baseline,
            forceUpdate = true,
            overrideUrl = remoteUrl
        )
        if (result is RemoteUpdateResult.Updated && remoteDb != null) {
            result to remoteDb
        } else {
            result to baseline
        }
    }

    suspend fun addBrand(currentDb: BrandDatabase, newBrand: BrandItem): BrandDatabase =
        withContext(Dispatchers.IO) {
            val todayStr = todayFormatted()
            val updatedList = sanitizeBrands(currentDb.markalar + listOf(newBrand))
            val updatedDb = currentDb.copy(
                sonGuncelleme = todayStr,
                guncellemeTarihi = todayStr,
                markalar = updatedList
            )
            val effectiveBrandId = updatedList.firstOrNull {
                it.id == newBrand.id || it.markaAdi.trim().equals(newBrand.markaAdi.trim(), ignoreCase = true)
            }?.id ?: newBrand.id
            recordPendingPublishBrandId(effectiveBrandId)
            setLastUpdateDate(todayStr)
            saveDatabaseToCache(updatedDb)
            updatedDb
        }

    suspend fun addBarcodesToBrand(
        currentDb: BrandDatabase,
        brandId: String,
        newBarcodes: List<String>
    ): BrandDatabase = withContext(Dispatchers.IO) {
        if (newBarcodes.isEmpty()) return@withContext currentDb
        val todayStr = todayFormatted()
        val updatedList = currentDb.markalar.map { brand ->
            if (brand.id == brandId) {
                val merged = (brand.barkodlar + newBarcodes).distinct()
                brand.copy(barkodlar = merged)
            } else {
                brand
            }
        }
        val updatedDb = currentDb.copy(
            sonGuncelleme = todayStr,
            guncellemeTarihi = todayStr,
            markalar = updatedList
        )
        recordPendingPublishBrandId(brandId)
        setLastUpdateDate(todayStr)
        saveDatabaseToCache(updatedDb)
        updatedDb
    }

    suspend fun publishChangesToGithub(
        currentDb: BrandDatabase,
        tokenInput: String,
        overrideApiBaseUrl: String? = null
    ): Pair<GitHubPublishResult, BrandDatabase?> = withContext(Dispatchers.IO) {
        val cleanToken = tokenInput.trim()
        if (cleanToken.isNotEmpty()) {
            saveGithubToken(cleanToken)
        }
        val effectiveToken = cleanToken.ifEmpty { getGithubToken() }
        val apiBaseUrl = overrideApiBaseUrl?.trim()?.ifEmpty { null }
            ?: GitHubPublisher.DEFAULT_GITHUB_CONTENTS_API_URL

        val pendingBrandIds = getPendingPublishBrandIds()
        val pendingDeletedIds = reportSyncManager.getPendingDeletedReportIds()
        if (pendingBrandIds.isEmpty() && reportSyncManager.hasPendingReportsSync()) {
            val reportsSync = githubPublisher.publishReportsToGitHub(
                token = effectiveToken,
                localReports = reportSyncManager.loadIncomingReports(),
                removedReportIds = pendingDeletedIds,
                commitMessage = "Kullanıcı bildirimleri güncellendi",
                apiBaseUrl = apiBaseUrl
            )
            if (reportsSync is GitHubPublishResult.Success) {
                reportSyncManager.setPendingReportsSync(false)
                reportSyncManager.clearPendingDeletedReportIds()
                return@withContext GitHubPublishResult.Success(
                    newVersionLabel = currentDb.surumEtiketi,
                    updatedFiles = listOf(GitHubPublisher.REPORTS_FILENAME),
                    totalBrands = currentDb.markalar.size
                ) to currentDb
            }
            return@withContext reportsSync to null
        }

        val (result, updatedDb) = githubPublisher.publishChanges(
            token = effectiveToken,
            currentDb = currentDb,
            pendingBrandIds = pendingBrandIds,
            formattedDate = todayFormatted(),
            apiBaseUrl = apiBaseUrl
        )
        if (result is GitHubPublishResult.Success && updatedDb != null) {
            clearPendingPublishBrandIds()
            setLastUpdateDate(updatedDb.sonGuncelleme)
            saveDatabaseToCache(updatedDb)

            var finalFiles = result.updatedFiles
            if (reportSyncManager.hasPendingReportsSync() ||
                pendingDeletedIds.isNotEmpty() ||
                reportSyncManager.loadIncomingReports().isNotEmpty()
            ) {
                val reportsSync = githubPublisher.publishReportsToGitHub(
                    token = effectiveToken,
                    localReports = reportSyncManager.loadIncomingReports(),
                    removedReportIds = pendingDeletedIds,
                    commitMessage = "Bildirim durumları güncellendi (${result.newVersionLabel})",
                    apiBaseUrl = apiBaseUrl
                )
                if (reportsSync is GitHubPublishResult.Success) {
                    reportSyncManager.setPendingReportsSync(false)
                    reportSyncManager.clearPendingDeletedReportIds()
                    if (GitHubPublisher.REPORTS_FILENAME !in finalFiles) {
                        finalFiles = finalFiles + GitHubPublisher.REPORTS_FILENAME
                    }
                }
            }
            return@withContext result.copy(updatedFiles = finalFiles) to updatedDb
        }
        result to updatedDb
    }

    fun exportDatabaseJson(database: BrandDatabase): String {
        return dbAdapter.indent("  ").toJson(database)
    }

    suspend fun loadSubmittedReports(): List<UserReport> = withContext(Dispatchers.IO) {
        reportSyncManager.loadSubmittedReports()
    }

    suspend fun loadIncomingReports(): List<UserReport> = withContext(Dispatchers.IO) {
        reportSyncManager.loadIncomingReports()
    }

    suspend fun syncReportsFromCentralPool(
        overrideRemoteReportsUrl: String? = null,
        overrideApiBaseUrl: String? = null
    ): Pair<List<UserReport>, List<UserReport>> = withContext(Dispatchers.IO) {
        reportSyncManager.syncReportsFromCentralPool(
            remoteJsonUrl = getRemoteJsonUrl(),
            webhookUrl = getWebhookUrl(),
            githubToken = getGithubToken(),
            overrideRemoteReportsUrl = overrideRemoteReportsUrl,
            overrideApiBaseUrl = overrideApiBaseUrl
        )
    }

    suspend fun submitReport(
        report: UserReport,
        overrideApiBaseUrl: String? = null
    ): List<UserReport> = withContext(Dispatchers.IO) {
        val updated = reportSyncManager.submitReport(
            report = report,
            webhookUrl = getWebhookUrl(),
            githubToken = getGithubToken(),
            overrideApiBaseUrl = overrideApiBaseUrl
        )
        setLastSubmissionTimestampMs(report.olusturulmaMs)
        updated
    }

    suspend fun updateReportStatus(
        reportId: String,
        newStatus: String,
        overrideApiBaseUrl: String? = null
    ): Triple<List<UserReport>, List<UserReport>, Boolean> = withContext(Dispatchers.IO) {
        reportSyncManager.updateReportStatus(
            reportId = reportId,
            newStatus = newStatus,
            githubToken = getGithubToken(),
            overrideApiBaseUrl = overrideApiBaseUrl
        )
    }

    suspend fun rejectOrDeleteReport(
        reportId: String,
        overrideApiBaseUrl: String? = null
    ): Triple<List<UserReport>, List<UserReport>, Boolean> = withContext(Dispatchers.IO) {
        reportSyncManager.rejectOrDeleteReport(
            reportId = reportId,
            githubToken = getGithubToken(),
            overrideApiBaseUrl = overrideApiBaseUrl
        )
    }

    companion object {
        private const val PREFS_NAME = "yerlibak_prefs"
        private const val BRANDS_CACHE_FILENAME = "brands_cache.json"
        private const val EMBEDDED_INDEX_FILENAME = "markalar.json"
        private const val LEGACY_EMBEDDED_ASSET_FILENAME = "yerlibak_db.json"

        private const val KEY_DARK_THEME = "dark_theme"
        private const val KEY_REMOTE_JSON_URL = "remote_json_url"
        private const val KEY_WEBHOOK_URL = "webhook_url"
        private const val KEY_LAST_SUBMISSION_MS = "last_submission_ms"
        private const val KEY_LAST_UPDATE_DATE = "last_update_date"
        private const val KEY_PENDING_PUBLISH_IDS = "pending_publish_brand_ids"
        private const val DEFAULT_UPDATE_DATE = "25.11.2026"

        // Varsayılan GitHub Raw veritabanı adresi (özel URL girilmediğinde veya ilk açılışta kullanılır)
        const val DEFAULT_REMOTE_JSON_URL =
            "https://raw.githubusercontent.com/cancia44/yerlibak-app/main/markalar.json"
        private const val DEFAULT_WEBHOOK_URL = ""
        const val COOLDOWN_MILLIS = 3 * 60 * 1000L // 3 dakika

        fun sanitizeDatabase(database: BrandDatabase): BrandDatabase {
            return database.copy(markalar = sanitizeBrands(database.markalar))
        }

        fun sanitizeBrands(brands: List<BrandItem>): List<BrandItem> {
            if (brands.isEmpty()) return emptyList()
            val result = ArrayList<BrandItem>(brands.size)
            val idToIndex = HashMap<String, Int>(brands.size)
            val usedIds = HashSet<String>(brands.size)

            for (rawBrand in brands) {
                val baseId = rawBrand.id.trim().ifEmpty { "marka" }
                val existingIdx = idToIndex[baseId]
                if (existingIdx != null) {
                    val existing = result[existingIdx]
                    if (existing.markaAdi.trim().equals(rawBrand.markaAdi.trim(), ignoreCase = true)) {
                        result[existingIdx] = existing.copy(
                            barkodlar = (existing.barkodlar + rawBrand.barkodlar).distinct(),
                            alternatifIdler = (existing.alternatifIdler + rawBrand.alternatifIdler).distinct()
                        )
                        continue
                    }
                }
                var uniqueId = baseId
                var suffix = 2
                while (uniqueId in usedIds) {
                    uniqueId = "${baseId}_$suffix"
                    suffix++
                }
                usedIds.add(uniqueId)
                val normalizedBrand = if (uniqueId == rawBrand.id) rawBrand else rawBrand.copy(id = uniqueId)
                idToIndex.putIfAbsent(baseId, result.size)
                idToIndex[uniqueId] = result.size
                result.add(normalizedBrand)
            }
            return result
        }
    }
}
