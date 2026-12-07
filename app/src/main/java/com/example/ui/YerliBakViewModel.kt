package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.GitHubPublishResult
import com.example.data.RemoteUpdateResult
import com.example.data.YerliBakRepository
import com.example.model.BarcodeMatcher
import com.example.model.BrandCategories
import com.example.model.BrandDatabase
import com.example.model.BrandItem
import com.example.model.ReportTypes
import com.example.model.StatusFilter
import com.example.model.TurkishSearchNormalizer
import com.example.model.UserReport
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class YerliBakUiState(
    val isDarkTheme: Boolean = false,
    val database: BrandDatabase = BrandDatabase(),
    val isLoading: Boolean = true,
    val searchQuery: String = "",
    val selectedSearchCategory: String = BrandCategories.ALL,
    val manualBarcodeInput: String = "",
    val manualBarcodeError: String? = null,
    val notFoundQuery: String? = null,
    val notFoundIsBarcode: Boolean = false,

    // Categories Tab
    val selectedCategoryTabFilter: String = BrandCategories.ALL,
    val selectedStatusFilter: StatusFilter = StatusFilter.ALL,

    // Detail Modal
    val activeDetailBrand: BrandItem? = null,

    // Report Tab
    val reportType: String = ReportTypes.all.first(),
    val reportBrandName: String = "",
    val reportBarcode: String = "",
    val reportCategory: String = BrandCategories.FOOD,
    val reportNotes: String = "",
    val submittedReports: List<UserReport> = emptyList(),
    val cooldownRemainingSeconds: Long = 0L,
    val lastSubmittedReportForMail: UserReport? = null,
    val isSubmittingReport: Boolean = false,

    // Settings & Update
    val isCheckingUpdate: Boolean = false,
    val updateStatusMessage: String? = null,
    val remoteJsonUrl: String = YerliBakRepository.DEFAULT_REMOTE_JSON_URL,
    val webhookUrl: String = "",
    val githubToken: String = "",
    val pendingPublishCount: Int = 0,
    val isPublishingToGithub: Boolean = false,
    val githubPublishMessage: String? = null,
    val githubPublishSuccess: Boolean? = null,

    // Scanner Modal
    val scannerTarget: ScannerTarget? = null
)

enum class ScannerTarget {
    SEARCH_AND_OPEN_DETAIL,
    FILL_REPORT_BARCODE
}

class YerliBakViewModel(private val repository: YerliBakRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(
        YerliBakUiState(
            isDarkTheme = repository.isDarkTheme(),
            remoteJsonUrl = repository.getRemoteJsonUrl(),
            webhookUrl = repository.getWebhookUrl(),
            githubToken = repository.getGithubToken(),
            pendingPublishCount = repository.getPendingPublishBrandIds().size
        )
    )
    val uiState: StateFlow<YerliBakUiState> = _uiState.asStateFlow()

    private data class IndexedBrand(
        val brand: BrandItem,
        val normName: String,
        val normCompany: String,
        val normOrigin: String
    )

    private var indexedDatabaseRef: BrandDatabase? = null
    private var indexedBrands: List<IndexedBrand> = emptyList()

    init {
        loadAllInitialData()
        startCooldownTicker()
    }

    private fun getSearchIndex(db: BrandDatabase): List<IndexedBrand> {
        if (indexedDatabaseRef === db) return indexedBrands
        val built = db.markalar.map { brand ->
            IndexedBrand(
                brand = brand,
                normName = TurkishSearchNormalizer.normalize(brand.markaAdi),
                normCompany = TurkishSearchNormalizer.normalize(brand.catiSirket),
                normOrigin = TurkishSearchNormalizer.normalize(brand.mensei)
            )
        }
        indexedDatabaseRef = db
        indexedBrands = built
        return built
    }

    private fun loadAllInitialData() {
        viewModelScope.launch {
            val db = repository.loadInitialDatabase()
            val reports = repository.loadSubmittedReports()
            _uiState.update {
                it.copy(
                    database = db,
                    submittedReports = reports,
                    isLoading = false,
                    cooldownRemainingSeconds = calculateRemainingCooldownSeconds()
                )
            }
            // Arka planda sessiz uzak JSON güncelleme kontrolü
            val (result, updatedDb) = repository.checkRemoteUpdate(db)
            if (result is RemoteUpdateResult.Updated && updatedDb != null) {
                _uiState.update {
                    it.copy(
                        database = updatedDb,
                        updateStatusMessage = "Veritabanı sessizce ${result.versionLabel} sürümüne güncellendi (${result.brandCount} marka)."
                    )
                }
            }
        }
    }

    private fun startCooldownTicker() {
        viewModelScope.launch {
            while (true) {
                val remaining = calculateRemainingCooldownSeconds()
                if (_uiState.value.cooldownRemainingSeconds != remaining) {
                    _uiState.update { it.copy(cooldownRemainingSeconds = remaining) }
                }
                delay(1000L)
            }
        }
    }

    private fun calculateRemainingCooldownSeconds(): Long {
        val lastMs = repository.getLastSubmissionTimestampMs()
        if (lastMs <= 0L) return 0L
        val elapsed = System.currentTimeMillis() - lastMs
        val remainingMs = YerliBakRepository.COOLDOWN_MILLIS - elapsed
        return if (remainingMs > 0L) (remainingMs + 999L) / 1000L else 0L
    }

    fun toggleTheme() {
        val next = !_uiState.value.isDarkTheme
        repository.setDarkTheme(next)
        _uiState.update { it.copy(isDarkTheme = next) }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update {
            it.copy(
                searchQuery = query,
                notFoundQuery = null,
                notFoundIsBarcode = false
            )
        }
    }

    fun selectSearchCategory(category: String) {
        _uiState.update { it.copy(selectedSearchCategory = category) }
    }

    fun updateManualBarcodeInput(value: String) {
        val filtered = value.filter { it.isDigit() }.take(13)
        _uiState.update {
            it.copy(
                manualBarcodeInput = filtered,
                manualBarcodeError = null,
                notFoundQuery = null
            )
        }
    }

    fun lookupBarcode(rawBarcode: String) {
        val clean = rawBarcode.trim()
        if (clean.isBlank()) {
            _uiState.update { it.copy(manualBarcodeError = "Lütfen barkod numarası giriniz.") }
            return
        }
        if (!clean.all { it.isDigit() } || (clean.length != 8 && clean.length != 13)) {
            _uiState.update {
                it.copy(manualBarcodeError = "Geçerli 8 veya 13 haneli sayısal EAN/UPC barkod giriniz.")
            }
            return
        }

        val match = findBrandByBarcode(clean)
        if (match != null) {
            _uiState.update {
                it.copy(
                    activeDetailBrand = match,
                    manualBarcodeError = null,
                    notFoundQuery = null,
                    notFoundIsBarcode = false
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    manualBarcodeError = null,
                    notFoundQuery = clean,
                    notFoundIsBarcode = true
                )
            }
        }
    }

    fun onBarcodeScannedFromCamera(code: String) {
        val target = _uiState.value.scannerTarget
        _uiState.update { it.copy(scannerTarget = null) }
        val digitsOnly = code.trim().filter { it.isDigit() }
        when (target) {
            ScannerTarget.SEARCH_AND_OPEN_DETAIL -> {
                _uiState.update { it.copy(manualBarcodeInput = digitsOnly) }
                if (digitsOnly.isNotEmpty()) {
                    val match = findBrandByBarcode(digitsOnly)
                    if (match != null) {
                        _uiState.update {
                            it.copy(
                                activeDetailBrand = match,
                                notFoundQuery = null,
                                manualBarcodeError = null
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                notFoundQuery = digitsOnly,
                                notFoundIsBarcode = true,
                                manualBarcodeError = null
                            )
                        }
                    }
                }
            }

            ScannerTarget.FILL_REPORT_BARCODE -> {
                _uiState.update { it.copy(reportBarcode = digitsOnly) }
            }

            null -> Unit
        }
    }

    private fun findBrandByBarcode(barcode: String): BrandItem? {
        return BarcodeMatcher.findMatch(barcode, _uiState.value.database.markalar)
    }

    fun filteredSearchBrands(): List<BrandItem> {
        val state = _uiState.value
        val db = state.database
        val selectedCategory = state.selectedSearchCategory
        val rawQuery = state.searchQuery.trim()

        if (rawQuery.isEmpty()) {
            val categoryFiltered = if (selectedCategory == BrandCategories.ALL) {
                db.markalar
            } else {
                db.markalar.filter { it.kategori == selectedCategory }
            }
            return categoryFiltered.filter { it.populer }.ifEmpty { categoryFiltered.take(10) }
        }

        val normalizedQuery = TurkishSearchNormalizer.normalize(rawQuery)
        val index = getSearchIndex(db)
        val results = ArrayList<BrandItem>(minOf(index.size, 100))
        for (entry in index) {
            val brand = entry.brand
            if (selectedCategory != BrandCategories.ALL && brand.kategori != selectedCategory) continue
            if (entry.normName.contains(normalizedQuery) ||
                entry.normCompany.contains(normalizedQuery) ||
                entry.normOrigin.contains(normalizedQuery) ||
                brand.barkodlar.any { it.contains(rawQuery) }
            ) {
                results.add(brand)
            }
        }
        return results
    }

    fun filteredCategoryBrands(): List<BrandItem> {
        val state = _uiState.value
        return state.database.markalar.filter { brand ->
            val categoryMatch = state.selectedCategoryTabFilter == BrandCategories.ALL ||
                brand.kategori == state.selectedCategoryTabFilter
            val statusMatch = when (state.selectedStatusFilter) {
                StatusFilter.ALL -> true
                StatusFilter.BOYCOTT -> brand.isBoycott
                StatusFilter.LOCAL -> brand.isLocal
            }
            categoryMatch && statusMatch
        }
    }

    fun selectCategoryTabFilter(category: String) {
        _uiState.update { it.copy(selectedCategoryTabFilter = category) }
    }

    fun selectStatusFilter(filter: StatusFilter) {
        _uiState.update { it.copy(selectedStatusFilter = filter) }
    }

    fun openBrandDetail(brand: BrandItem) {
        _uiState.update { it.copy(activeDetailBrand = brand) }
    }

    fun closeBrandDetail() {
        _uiState.update { it.copy(activeDetailBrand = null) }
    }

    fun getAlternativesFor(brand: BrandItem): List<BrandItem> {
        val allBrands = _uiState.value.database.markalar
        val explicitAlternatives = brand.alternatifIdler.mapNotNull { altId ->
            allBrands.find { it.id == altId && it.isLocal }
        }
        val result = LinkedHashMap<String, BrandItem>(15)
        for (alt in explicitAlternatives) {
            result[alt.id] = alt
            if (result.size >= 15) return result.values.toList()
        }
        for (candidate in allBrands) {
            if (candidate.isLocal && candidate.kategori == brand.kategori && candidate.id != brand.id) {
                result.putIfAbsent(candidate.id, candidate)
                if (result.size >= 15) break
            }
        }
        return result.values.toList()
    }

    fun openScanner(target: ScannerTarget) {
        _uiState.update { it.copy(scannerTarget = target) }
    }

    fun closeScanner() {
        _uiState.update { it.copy(scannerTarget = null) }
    }

    fun prefillReportFromNotFound(textOrBarcode: String, isBarcode: Boolean) {
        _uiState.update {
            it.copy(
                reportBrandName = if (isBarcode) "" else textOrBarcode,
                reportBarcode = if (isBarcode) textOrBarcode else "",
                lastSubmittedReportForMail = null
            )
        }
    }

    fun updateReportType(type: String) {
        _uiState.update { it.copy(reportType = type) }
    }

    fun updateReportBrandName(name: String) {
        _uiState.update { it.copy(reportBrandName = name) }
    }

    fun updateReportBarcode(barcode: String) {
        val digitsOnly = barcode.filter { it.isDigit() }.take(13)
        _uiState.update { it.copy(reportBarcode = digitsOnly) }
    }

    fun updateReportCategory(category: String) {
        _uiState.update { it.copy(reportCategory = category) }
    }

    fun updateReportNotes(notes: String) {
        _uiState.update { it.copy(reportNotes = notes) }
    }

    fun submitUserReport() {
        val state = _uiState.value
        val trimmedBrand = state.reportBrandName.trim()
        val trimmedNotes = state.reportNotes.trim()
        val trimmedBarcode = state.reportBarcode.trim()

        if (trimmedBrand.isEmpty() || trimmedNotes.length < 20) return
        if (trimmedBarcode.isNotEmpty() && !TurkishSearchNormalizer.isValidBarcode(trimmedBarcode)) return
        if (calculateRemainingCooldownSeconds() > 0L) return

        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingReport = true) }
            val nowMs = System.currentTimeMillis()
            val dateLabel = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale("tr", "TR")).format(Date(nowMs))
            val report = UserReport(
                id = UUID.randomUUID().toString().take(8),
                bildirimTuru = state.reportType,
                markaAdi = trimmedBrand,
                barkod = trimmedBarcode,
                kategori = state.reportCategory,
                gerekce = trimmedNotes,
                tarihEtiketi = dateLabel,
                olusturulmaMs = nowMs,
                durumEtiketi = "İnceleme Bekliyor"
            )
            val updatedList = repository.submitReport(report)
            _uiState.update {
                it.copy(
                    submittedReports = updatedList,
                    reportBrandName = "",
                    reportBarcode = "",
                    reportNotes = "",
                    isSubmittingReport = false,
                    cooldownRemainingSeconds = 180L,
                    lastSubmittedReportForMail = updatedList.firstOrNull()
                )
            }
        }
    }

    fun dismissLastSubmittedMailBanner() {
        _uiState.update { it.copy(lastSubmittedReportForMail = null) }
    }

    fun checkForUpdatesManually() {
        if (_uiState.value.isCheckingUpdate) return
        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingUpdate = true, updateStatusMessage = null) }
            val (result, updatedDb) = repository.checkRemoteUpdate(_uiState.value.database)
            val msg = when (result) {
                is RemoteUpdateResult.Updated ->
                    "Veritabanı ${result.versionLabel} sürümüne güncellendi (${result.brandCount} marka)."
                RemoteUpdateResult.UpToDate ->
                    "Veritabanınız güncel (${_uiState.value.database.surumEtiketi})."
                RemoteUpdateResult.NoUrlConfigured ->
                    "Uzak JSON adresi tanımlı değil; gömülü çevrimdışı veritabanı (${_uiState.value.database.surumEtiketi}) aktif."
                is RemoteUpdateResult.OfflineOrError -> result.message
            }
            _uiState.update {
                it.copy(
                    database = updatedDb ?: it.database,
                    isCheckingUpdate = false,
                    updateStatusMessage = msg
                )
            }
        }
    }

    fun saveDeveloperUrls(remoteJsonUrl: String, webhookUrl: String) {
        repository.setRemoteJsonUrl(remoteJsonUrl)
        repository.setWebhookUrl(webhookUrl)
        _uiState.update {
            it.copy(
                remoteJsonUrl = repository.getRemoteJsonUrl(),
                webhookUrl = repository.getWebhookUrl(),
                updateStatusMessage = "Geliştirici bağlantı ayarları kaydedildi."
            )
        }
    }

    fun toggleBrandStatusForTesting(brandId: String) {
        viewModelScope.launch {
            val updatedDb = repository.toggleBrandStatus(_uiState.value.database, brandId)
            val currentDetail = _uiState.value.activeDetailBrand
            val updatedDetail = if (currentDetail?.id == brandId) {
                updatedDb.markalar.find { it.id == brandId }
            } else {
                currentDetail
            }
            _uiState.update {
                it.copy(
                    database = updatedDb,
                    activeDetailBrand = updatedDetail,
                    pendingPublishCount = repository.getPendingPublishBrandIds().size
                )
            }
        }
    }

    fun resetLocalCache() {
        if (_uiState.value.isCheckingUpdate) return
        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingUpdate = true) }
            val (result, freshDb) = repository.resetLocalCacheAndFetchRemote()
            val message = when (result) {
                is RemoteUpdateResult.Updated ->
                    "Önbellek sıfırlandı ve veriler uzak adresten çekildi (${freshDb.surumEtiketi}, ${freshDb.markalar.size} marka)."
                RemoteUpdateResult.UpToDate ->
                    "Önbellek sıfırlandı ve veriler güncel (${freshDb.surumEtiketi})."
                is RemoteUpdateResult.OfflineOrError ->
                    "Önbellek sıfırlandı; gömülü veritabanı (${freshDb.surumEtiketi}) yüklendi.\n${result.message}"
                RemoteUpdateResult.NoUrlConfigured ->
                    "Önbellek sıfırlandı ve başlangıç veritabanı (${freshDb.surumEtiketi}) geri yüklendi."
            }
            _uiState.update {
                it.copy(
                    database = freshDb,
                    remoteJsonUrl = repository.getRemoteJsonUrl(),
                    activeDetailBrand = null,
                    isCheckingUpdate = false,
                    pendingPublishCount = repository.getPendingPublishBrandIds().size,
                    updateStatusMessage = message
                )
            }
        }
    }

    fun addCustomBrand(
        brandName: String,
        parentCompanyAndOrigin: String,
        category: String,
        isBoycott: Boolean,
        barcode: String,
        description: String
    ) {
        val cleanName = brandName.trim()
        val cleanCategory = category.trim()
        val cleanCompanyOrigin = parentCompanyAndOrigin.trim()
        if (cleanName.isEmpty() || cleanCategory.isEmpty() || cleanCompanyOrigin.isEmpty()) return

        // "Şirket (Menşei)" veya "Şirket - Menşei" veya tek metin olarak ayrıştır
        val parts = cleanCompanyOrigin.split(" - ", " / ", "(", limit = 2)
        val company = parts.firstOrNull()?.trim().orEmpty().ifEmpty { cleanCompanyOrigin }
        val origin = if (parts.size > 1) {
            parts[1].replace(")", "").trim().ifEmpty { if (isBoycott) "Çok Uluslu" else "Türkiye" }
        } else {
            if (isBoycott) "Çok Uluslu" else "Türkiye"
        }

        val slug = TurkishSearchNormalizer.normalize(cleanName)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifEmpty { "marka" }
        val uniqueId = "${slug}_${System.currentTimeMillis().toString().takeLast(4)}"
        val parsedBarcodes = BarcodeMatcher.parseEntries(barcode)
        val cleanDescription = description.trim().ifEmpty {
            "$cleanName, $company ($origin) bünyesinde faaliyet gösteren $cleanCategory markasıdır."
        }

        val newBrand = BrandItem(
            id = uniqueId,
            markaAdi = cleanName,
            kategori = cleanCategory,
            durum = if (isBoycott) BrandItem.STATUS_BOYCOTT else BrandItem.STATUS_LOCAL,
            catiSirket = company,
            mensei = origin,
            barkodlar = parsedBarcodes,
            aciklama = cleanDescription,
            populer = false,
            alternatifIdler = emptyList()
        )

        viewModelScope.launch {
            val updatedDb = repository.addBrand(_uiState.value.database, newBrand)
            _uiState.update {
                it.copy(
                    database = updatedDb,
                    pendingPublishCount = repository.getPendingPublishBrandIds().size,
                    updateStatusMessage = "\"$cleanName\" ($cleanCategory) yerel listeye eklendi."
                )
            }
        }
    }

    fun addBarcodesToBrand(brandId: String, rawEntries: String) {
        val entries = BarcodeMatcher.parseEntries(rawEntries)
        if (entries.isEmpty()) return
        viewModelScope.launch {
            val updatedDb = repository.addBarcodesToBrand(_uiState.value.database, brandId, entries)
            val currentDetail = _uiState.value.activeDetailBrand
            val updatedDetail = if (currentDetail?.id == brandId) {
                updatedDb.markalar.find { it.id == brandId }
            } else {
                currentDetail
            }
            _uiState.update {
                it.copy(
                    database = updatedDb,
                    activeDetailBrand = updatedDetail,
                    pendingPublishCount = repository.getPendingPublishBrandIds().size
                )
            }
        }
    }

    fun saveGithubToken(token: String) {
        repository.saveGithubToken(token)
        val stored = repository.getGithubToken()
        _uiState.update {
            it.copy(
                githubToken = stored,
                githubPublishMessage = if (stored.isNotEmpty()) {
                    "GitHub Token yalnızca bu cihazda yerel olarak kaydedildi."
                } else {
                    "Kayıtlı GitHub Token bu cihazdan silindi."
                },
                githubPublishSuccess = true
            )
        }
    }

    fun publishChangesToGithub(tokenInput: String) {
        if (_uiState.value.isPublishingToGithub) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isPublishingToGithub = true,
                    githubPublishMessage = null,
                    githubPublishSuccess = null
                )
            }
            val (result, updatedDb) = repository.publishChangesToGithub(
                currentDb = _uiState.value.database,
                tokenInput = tokenInput
            )
            when (result) {
                is GitHubPublishResult.Success -> {
                    val filesSummary = result.updatedFiles.joinToString(", ")
                    _uiState.update {
                        it.copy(
                            database = updatedDb ?: it.database,
                            githubToken = repository.getGithubToken(),
                            pendingPublishCount = repository.getPendingPublishBrandIds().size,
                            isPublishingToGithub = false,
                            githubPublishSuccess = true,
                            githubPublishMessage = "GitHub'a yayınlandı (${result.newVersionLabel}) • Güncellenen dosyalar: $filesSummary"
                        )
                    }
                }
                is GitHubPublishResult.Error -> {
                    _uiState.update {
                        it.copy(
                            githubToken = repository.getGithubToken(),
                            pendingPublishCount = repository.getPendingPublishBrandIds().size,
                            isPublishingToGithub = false,
                            githubPublishSuccess = false,
                            githubPublishMessage = result.message
                        )
                    }
                }
            }
        }
    }

    fun exportCurrentDatabaseJson(): String {
        return repository.exportDatabaseJson(_uiState.value.database)
    }

    class Factory(private val repository: YerliBakRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return YerliBakViewModel(repository) as T
        }
    }
}
