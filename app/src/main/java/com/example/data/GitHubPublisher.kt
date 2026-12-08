package com.example.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.example.model.BrandDatabase
import com.example.model.ReportStatus
import com.example.model.UserReport
import com.example.model.UserReportsWrapper
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okio.ByteString.Companion.decodeBase64
import okio.ByteString.Companion.encodeUtf8
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

sealed class GitHubPublishResult {
    data class Success(
        val newVersionLabel: String,
        val updatedFiles: List<String>,
        val totalBrands: Int
    ) : GitHubPublishResult()

    data class Error(val message: String) : GitHubPublishResult()
}

@JsonClass(generateAdapter = true)
internal data class GitHubContentFileResponse(
    @Json(name = "name") val name: String = "",
    @Json(name = "path") val path: String = "",
    @Json(name = "sha") val sha: String = "",
    @Json(name = "content") val content: String? = null,
    @Json(name = "encoding") val encoding: String? = null
)

@JsonClass(generateAdapter = true)
internal data class GitHubPutContentRequest(
    @Json(name = "message") val message: String,
    @Json(name = "content") val content: String,
    @Json(name = "sha") val sha: String? = null
)

@JsonClass(generateAdapter = true)
internal data class GitHubErrorResponse(
    @Json(name = "message") val message: String? = null
)

object LocalTokenStore {
    private const val PREFS_NAME = "yerlibak_secure_local_prefs"
    private const val KEY_GITHUB_PAT_ENCRYPTED = "github_pat_enc"
    private const val KEY_GITHUB_PAT_FALLBACK = "github_pat_local"
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "yerlibak_github_pat_aes_key"
    private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_LENGTH_BITS = 128

    fun saveToken(context: Context, token: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val trimmed = token.trim()
        if (trimmed.isEmpty()) {
            prefs.edit()
                .remove(KEY_GITHUB_PAT_ENCRYPTED)
                .remove(KEY_GITHUB_PAT_FALLBACK)
                .apply()
            return
        }

        val encrypted = runCatching { encryptWithKeystore(trimmed) }.getOrNull()
        if (encrypted != null) {
            prefs.edit()
                .putString(KEY_GITHUB_PAT_ENCRYPTED, encrypted)
                .remove(KEY_GITHUB_PAT_FALLBACK)
                .apply()
        } else {
            prefs.edit()
                .putString(KEY_GITHUB_PAT_FALLBACK, trimmed.encodeUtf8().base64())
                .remove(KEY_GITHUB_PAT_ENCRYPTED)
                .apply()
        }
    }

    fun loadToken(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val encrypted = prefs.getString(KEY_GITHUB_PAT_ENCRYPTED, null)
        if (!encrypted.isNullOrBlank()) {
            val decrypted = runCatching { decryptWithKeystore(encrypted) }.getOrNull()
            if (!decrypted.isNullOrBlank()) return decrypted
        }
        val fallback = prefs.getString(KEY_GITHUB_PAT_FALLBACK, null)
        if (!fallback.isNullOrBlank()) {
            return fallback.decodeBase64()?.utf8().orEmpty()
        }
        return ""
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private fun encryptWithKeystore(plaintext: String): String {
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val ivBase64 = cipher.iv.let { okio.ByteString.of(*it).base64() }
        val cipherBytes = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val cipherBase64 = okio.ByteString.of(*cipherBytes).base64()
        return "$ivBase64:$cipherBase64"
    }

    private fun decryptWithKeystore(encoded: String): String? {
        val parts = encoded.split(":", limit = 2)
        if (parts.size != 2) return null
        val iv = parts[0].decodeBase64()?.toByteArray() ?: return null
        val cipherBytes = parts[1].decodeBase64()?.toByteArray() ?: return null
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
        return String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
    }
}

class GitHubPublisher(
    private val moshi: Moshi,
    private val httpClient: OkHttpClient
) {
    private val dbAdapter = moshi.adapter(BrandDatabase::class.java)
    private val reportsAdapter = moshi.adapter(UserReportsWrapper::class.java)
    private val fileResponseAdapter = moshi.adapter(GitHubContentFileResponse::class.java)
    private val dirListAdapter = moshi.adapter<List<GitHubContentFileResponse>>(
        Types.newParameterizedType(List::class.java, GitHubContentFileResponse::class.java)
    )
    private val putRequestAdapter = moshi.adapter(GitHubPutContentRequest::class.java)
    private val errorAdapter = moshi.adapter(GitHubErrorResponse::class.java)
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    fun publishChanges(
        token: String,
        currentDb: BrandDatabase,
        pendingBrandIds: Set<String>,
        formattedDate: String,
        apiBaseUrl: String = DEFAULT_GITHUB_CONTENTS_API_URL
    ): Pair<GitHubPublishResult, BrandDatabase?> {
        val cleanToken = token.trim()
        if (cleanToken.isEmpty()) {
            return GitHubPublishResult.Error("Lütfen önce GitHub Token (PAT) giriniz.") to null
        }
        if (currentDb.markalar.isEmpty()) {
            return GitHubPublishResult.Error("Yayınlanacak marka veritabanı boş.") to null
        }
        if (pendingBrandIds.isEmpty()) {
            return GitHubPublishResult.Error(
                "Yayınlanacak yerel değişiklik bulunamadı. Önce marka ekleyin, durum değiştirin veya barkod ekleyin."
            ) to null
        }

        val normalizedBase = apiBaseUrl.trimEnd('/') + "/"
        try {
            // 1. Uzaktaki ana markalar.json indeksini ve SHA değerini oku
            val indexFetch = fetchContentFile(normalizedBase + INDEX_FILENAME, cleanToken)
            if (indexFetch is FetchResult.HttpError) {
                return GitHubPublishResult.Error(indexFetch.userMessage) to null
            }
            val remoteIndexFile = (indexFetch as? FetchResult.Found)?.file
            val indexSha = remoteIndexFile?.sha?.takeIf { it.isNotBlank() }
            val remoteIndexDb = remoteIndexFile?.content
                ?.replace("\n", "")
                ?.replace("\r", "")
                ?.decodeBase64()
                ?.utf8()
                ?.let { rawJson -> runCatching { dbAdapter.fromJson(rawJson) }.getOrNull() }

            // 2. Kök dizindeki tüm dosya SHA'larını tek istekte al (>1 MB parçalar için güvenli)
            val dirShaMap = fetchDirectoryShaMap(normalizedBase, cleanToken)

            // 3. Parça boyutunu ve güncellenecek markalar_X.json parçalarını belirle
            val chunkSize = remoteIndexDb?.parcaBoyutu?.takeIf { it > 0 }
                ?: currentDb.parcaBoyutu.takeIf { it > 0 }
                ?: DEFAULT_CHUNK_SIZE
            val chunks = currentDb.markalar.chunked(chunkSize)

            val idToIndex = HashMap<String, Int>(currentDb.markalar.size)
            currentDb.markalar.forEachIndexed { idx, brand ->
                idToIndex[brand.id] = idx
            }

            val targetShards = LinkedHashSet<Int>()
            for (brandId in pendingBrandIds) {
                val brandIdx = idToIndex[brandId]
                if (brandIdx != null) {
                    targetShards.add((brandIdx / chunkSize) + 1)
                }
            }
            val previousRemoteShardCount = remoteIndexDb?.parcalar?.size ?: 0
            if (chunks.size > previousRemoteShardCount && previousRemoteShardCount > 0) {
                for (newShard in (previousRemoteShardCount + 1)..chunks.size) {
                    targetShards.add(newShard)
                }
            }
            if (targetShards.isEmpty()) {
                return GitHubPublishResult.Error(
                    "Değiştirilen markaların parça konumu belirlenemedi."
                ) to null
            }

            // 4. Sürüm numarasını ve etiketini artır (ör. v10.0 -> v10.1)
            val remoteVer = remoteIndexDb?.veritabaniSurumu ?: 0
            val newVersion = maxOf(currentDb.veritabaniSurumu, remoteVer) + 1
            val baseLabel = if (remoteVer >= currentDb.veritabaniSurumu && !remoteIndexDb?.surumEtiketi.isNullOrBlank()) {
                remoteIndexDb!!.surumEtiketi
            } else {
                currentDb.surumEtiketi
            }
            val newLabel = incrementMinorVersion(baseLabel)

            val uploadedFiles = ArrayList<String>(targetShards.size + 1)

            // 5. İlgili markalar_X.json parçalarını GitHub Contents API ile güncelle
            for (shardNum in targetShards.sorted()) {
                val chunk = chunks[shardNum - 1]
                val shardFileName = "markalar_${shardNum}.json"
                val shardDb = BrandDatabase(
                    veritabaniSurumu = newVersion,
                    surumEtiketi = newLabel,
                    guncellemeTarihi = formattedDate,
                    sonGuncelleme = formattedDate,
                    markalar = chunk,
                    parcaNo = shardNum,
                    toplamParca = chunks.size,
                    markaSayisi = chunk.size
                )
                val shardJson = dbAdapter.toJson(shardDb)
                val shardBase64 = shardJson.encodeUtf8().base64()
                val shardSha = dirShaMap[shardFileName] ?: run {
                    when (val direct = fetchContentFile(normalizedBase + shardFileName, cleanToken)) {
                        is FetchResult.Found -> direct.file.sha.takeIf { it.isNotBlank() }
                        FetchResult.NotFound -> null
                        is FetchResult.HttpError -> {
                            return GitHubPublishResult.Error(direct.userMessage) to null
                        }
                    }
                }

                val putError = putContentFile(
                    url = normalizedBase + shardFileName,
                    token = cleanToken,
                    commitMessage = "Veritabanı parçası güncellendi: $shardFileName ($newLabel)",
                    base64Content = shardBase64,
                    sha = shardSha
                )
                if (putError != null) {
                    return GitHubPublishResult.Error("$shardFileName yüklenemedi: $putError") to null
                }
                uploadedFiles.add(shardFileName)
            }

            // 6. Ana markalar.json indeks dosyasını yeni sürüm ve parça listesiyle güncelle
            val allShardNames = (1..chunks.size).map { "markalar_${it}.json" }
            val updatedIndexDb = BrandDatabase(
                veritabaniSurumu = newVersion,
                surumEtiketi = newLabel,
                guncellemeTarihi = formattedDate,
                sonGuncelleme = formattedDate,
                markalar = emptyList(),
                toplamMarka = currentDb.markalar.size,
                parcaBoyutu = chunkSize,
                parcalar = allShardNames
            )
            val indexJson = dbAdapter.indent("  ").toJson(updatedIndexDb)
            val indexBase64 = indexJson.encodeUtf8().base64()
            val resolvedIndexSha = indexSha ?: dirShaMap[INDEX_FILENAME]

            val indexPutError = putContentFile(
                url = normalizedBase + INDEX_FILENAME,
                token = cleanToken,
                commitMessage = "Veritabanı sürümü güncellendi: $newLabel (${currentDb.markalar.size} marka)",
                base64Content = indexBase64,
                sha = resolvedIndexSha
            )
            if (indexPutError != null) {
                return GitHubPublishResult.Error("$INDEX_FILENAME güncellenemedi: $indexPutError") to null
            }
            uploadedFiles.add(INDEX_FILENAME)

            val updatedLocalDb = currentDb.copy(
                veritabaniSurumu = newVersion,
                surumEtiketi = newLabel,
                guncellemeTarihi = formattedDate,
                sonGuncelleme = formattedDate,
                toplamMarka = currentDb.markalar.size,
                parcaBoyutu = chunkSize,
                parcalar = emptyList()
            )
            return GitHubPublishResult.Success(
                newVersionLabel = newLabel,
                updatedFiles = uploadedFiles,
                totalBrands = currentDb.markalar.size
            ) to updatedLocalDb
        } catch (e: Exception) {
            val detail = e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
            return GitHubPublishResult.Error("GitHub yayını sırasında ağ/işlem hatası: $detail") to null
        }
    }

    fun fetchReportsFromGitHubApi(
        token: String,
        apiBaseUrl: String = DEFAULT_GITHUB_CONTENTS_API_URL
    ): List<UserReport>? {
        val cleanToken = token.trim()
        if (cleanToken.isEmpty()) return null
        val normalizedBase = apiBaseUrl.trimEnd('/') + "/"
        return runCatching {
            when (val res = fetchContentFile(normalizedBase + REPORTS_FILENAME, cleanToken)) {
                is FetchResult.Found -> {
                    val rawJson = res.file.content
                        ?.replace("\n", "")
                        ?.replace("\r", "")
                        ?.decodeBase64()
                        ?.utf8()
                        ?: return@runCatching null
                    reportsAdapter.fromJson(rawJson)?.bildirimler ?: emptyList()
                }
                FetchResult.NotFound -> emptyList()
                is FetchResult.HttpError -> null
            }
        }.getOrNull()
    }

    fun publishReportsToGitHub(
        token: String,
        localReports: List<UserReport>,
        removedReportIds: Set<String> = emptySet(),
        commitMessage: String = "Kullanıcı bildirimleri güncellendi",
        apiBaseUrl: String = DEFAULT_GITHUB_CONTENTS_API_URL
    ): GitHubPublishResult {
        val cleanToken = token.trim()
        if (cleanToken.isEmpty()) {
            return GitHubPublishResult.Error("Lütfen önce GitHub Token (PAT) giriniz.")
        }
        val normalizedBase = apiBaseUrl.trimEnd('/') + "/"
        return try {
            val fetchRes = fetchContentFile(normalizedBase + REPORTS_FILENAME, cleanToken)
            if (fetchRes is FetchResult.HttpError) {
                return GitHubPublishResult.Error(fetchRes.userMessage)
            }
            val remoteFile = (fetchRes as? FetchResult.Found)?.file
            val remoteSha = remoteFile?.sha?.takeIf { it.isNotBlank() }
            val remoteReports = remoteFile?.content
                ?.replace("\n", "")
                ?.replace("\r", "")
                ?.decodeBase64()
                ?.utf8()
                ?.let { rawJson -> runCatching { reportsAdapter.fromJson(rawJson)?.bildirimler }.getOrNull() }
                .orEmpty()

            val merged = mergeReports(remoteReports, localReports)
                .filterNot { it.id in removedReportIds }
            val json = reportsAdapter.indent("  ").toJson(UserReportsWrapper(merged))
            val base64 = json.encodeUtf8().base64()
            val putError = putContentFile(
                url = normalizedBase + REPORTS_FILENAME,
                token = cleanToken,
                commitMessage = commitMessage,
                base64Content = base64,
                sha = remoteSha
            )
            if (putError != null) {
                GitHubPublishResult.Error("$REPORTS_FILENAME güncellenemedi: $putError")
            } else {
                GitHubPublishResult.Success(
                    newVersionLabel = "pending_reports",
                    updatedFiles = listOf(REPORTS_FILENAME),
                    totalBrands = merged.size
                )
            }
        } catch (e: Exception) {
            val detail = e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
            GitHubPublishResult.Error("Bildirim havuzu senkronizasyon hatası: $detail")
        }
    }

    private sealed class FetchResult {
        data class Found(val file: GitHubContentFileResponse) : FetchResult()
        data object NotFound : FetchResult()
        data class HttpError(val userMessage: String) : FetchResult()
    }

    private fun fetchContentFile(url: String, token: String): FetchResult {
        val request = baseRequestBuilder(url, token).get().build()
        httpClient.newCall(request).execute().use { resp ->
            if (resp.code == 404) return FetchResult.NotFound
            val bodyText = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                return FetchResult.HttpError(formatGitHubHttpError(resp.code, bodyText))
            }
            val parsed = runCatching { fileResponseAdapter.fromJson(bodyText) }.getOrNull()
                ?: return FetchResult.HttpError("GitHub yanıtı çözümlenemedi (HTTP ${resp.code}).")
            return FetchResult.Found(parsed)
        }
    }

    private fun fetchDirectoryShaMap(dirUrl: String, token: String): Map<String, String> {
        return runCatching {
            val request = baseRequestBuilder(dirUrl, token).get().build()
            httpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching emptyMap()
                val bodyText = resp.body?.string().orEmpty()
                val entries = dirListAdapter.fromJson(bodyText).orEmpty()
                entries.associate { it.name to it.sha }
            }
        }.getOrDefault(emptyMap())
    }

    private fun putContentFile(
        url: String,
        token: String,
        commitMessage: String,
        base64Content: String,
        sha: String?
    ): String? {
        val payload = putRequestAdapter.toJson(
            GitHubPutContentRequest(
                message = commitMessage,
                content = base64Content,
                sha = sha
            )
        )
        val request = baseRequestBuilder(url, token)
            .put(payload.toRequestBody(jsonMediaType))
            .build()

        httpClient.newCall(request).execute().use { resp ->
            val bodyText = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                return formatGitHubHttpError(resp.code, bodyText)
            }
        }
        return null
    }

    private fun baseRequestBuilder(url: String, token: String): Request.Builder {
        return Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", "YerliBak-Android")
    }

    private fun formatGitHubHttpError(code: Int, rawBody: String): String {
        val apiMessage = runCatching { errorAdapter.fromJson(rawBody)?.message }.getOrNull()
            ?.takeIf { it.isNotBlank() }
        return when (code) {
            401 -> "Token geçersiz veya süresi dolmuş (HTTP 401)."
            403 -> "Yetki veya hız sınırı hatası (HTTP 403)${apiMessage?.let { ": $it" } ?: "."}"
            404 -> "Hedef depo veya dosya bulunamadı (HTTP 404). Token 'Contents: Read and write' yetkisini kontrol edin."
            409 -> "GitHub dosya çakışması (HTTP 409). Önce veritabanını güncelleyip tekrar deneyin."
            else -> "HTTP $code${apiMessage?.let { ": $it" } ?: ""}"
        }
    }

    companion object {
        const val DEFAULT_GITHUB_CONTENTS_API_URL =
            "https://api.github.com/repos/cancia44/yerlibak-app/contents/"
        private const val INDEX_FILENAME = "markalar.json"
        const val REPORTS_FILENAME = "pending_reports.json"
        private const val DEFAULT_CHUNK_SIZE = 15_000

        fun mergeReports(vararg lists: List<UserReport>): List<UserReport> {
            val byId = LinkedHashMap<String, UserReport>()
            for (list in lists) {
                for (item in list) {
                    val normalizedItem = if (item.barkodlar.isEmpty() && item.barkod.isNotBlank()) {
                        val codes = item.allBarcodes()
                        item.copy(barkodlar = codes, barkod = codes.joinToString(", "))
                    } else if (item.barkodlar.isNotEmpty() && item.barkod.isBlank()) {
                        item.copy(barkod = item.barkodlar.joinToString(", "))
                    } else {
                        item
                    }
                    val existing = byId[normalizedItem.id]
                    if (existing == null) {
                        byId[normalizedItem.id] = normalizedItem
                    } else {
                        val existingRank = ReportStatus.rank(existing.durumEtiketi)
                        val newRank = ReportStatus.rank(normalizedItem.durumEtiketi)
                        val winningStatus = if (newRank >= existingRank) normalizedItem.durumEtiketi else existing.durumEtiketi
                        val combinedBarcodes = (existing.allBarcodes() + normalizedItem.allBarcodes()).distinct()
                        byId[normalizedItem.id] = existing.copy(
                            durumEtiketi = winningStatus,
                            barkodlar = combinedBarcodes,
                            barkod = combinedBarcodes.joinToString(", "),
                            webhookIletildi = existing.webhookIletildi || normalizedItem.webhookIletildi,
                            cihazModeli = existing.cihazModeli.ifBlank { normalizedItem.cihazModeli },
                            platform = existing.platform.ifBlank { normalizedItem.platform },
                            cihazKimligi = existing.cihazKimligi.ifBlank { normalizedItem.cihazKimligi }
                        )
                    }
                }
            }
            return byId.values.sortedByDescending { it.olusturulmaMs }
        }

        fun incrementMinorVersion(label: String): String {
            val trimmed = label.trim()
            val hasPrefixV = trimmed.startsWith("v", ignoreCase = true)
            val numericPart = trimmed.removePrefix("v").removePrefix("V")
            val segments = numericPart.split(".").mapNotNull { it.toIntOrNull() }.toMutableList()
            if (segments.isEmpty()) return "v1.1"
            if (segments.size == 1) {
                segments.add(1)
            } else {
                segments[segments.lastIndex] = segments.last() + 1
            }
            val joined = segments.joinToString(".")
            return if (hasPrefixV || trimmed.isEmpty()) "v$joined" else joined
        }
    }
}
