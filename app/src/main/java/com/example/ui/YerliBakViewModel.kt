package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.GitHubPublishResult
import com.example.data.RemoteUpdateResult
import com.example.data.YerliBakRepository
import com.example.model.AppFeedbackTypes
import com.example.model.BarcodeConflict
import com.example.model.BarcodeMatcher
import com.example.model.BrandCategories
import com.example.model.BrandDatabase
import com.example.model.BrandItem
import com.example.model.ErrorReportTypes
import com.example.model.ReportStatus
import com.example.model.ReportTabMode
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

data class PendingReportApproval(
    val report: UserReport,
    val isBoycott: Boolean,
    val parentCompanyAndOrigin: String,
    val conflicts: List<BarcodeConflict>
)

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

    // Report Tab Selector & Sub-forms
    val reportTabMode: ReportTabMode = ReportTabMode.NEW_PRODUCT,
    // Mode 1: Ürün Bildir
    val reportType: String = ReportTypes.productProposalTypes.first(),
    val reportBrandName: String = "",
    val reportBarcode: String = "",
    val reportBarcodes: List<String> = emptyList(),
    val reportBarcodeError: String? = null,
    val reportCategory: String = BrandCategories.FOOD,
    val reportNotes: String = "",
    // Mode 2: Hatalı Bildir
    val incorrectSearchQuery: String = "",
    val selectedIncorrectBrand: BrandItem? = null,
    val incorrectBarcode: String = "",
    val incorrectBarcodeError: String? = null,
    val incorrectErrorType: String = ErrorReportTypes.all.first(),
    val incorrectCorrectInfo: String = "",
    val incorrectNotes: String = "",
    // Mode 3: Uygulama İstek / Şikayet
    val feedbackType: String = AppFeedbackTypes.all.first(),
    val feedbackTitle: String = "",
    val feedbackDetails: String = "",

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
    val isDeveloperModeUnlocked: Boolean = false,
    val incomingReports: List<UserReport> = emptyList(),
    val isSyncingIncomingReports: Boolean = false,
    val activeReportForAdminReview: UserReport? = null,
    val pendingApprovalConflictRequest: PendingReportApproval? = null,
    val showPublishShortcutAfterApproval: Boolean = false,

    // Scanner Modal
    val scannerTarget: ScannerTarget? = null
)

enum class ScannerTarget {
    SEARCH_AND_OPEN_DETAIL,
    FILL_REPORT_BARCODE,
    FILL_INCORRECT_BARCODE
}

class YerliBakViewModel(private val repository: YerliBakRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(
        YerliBakUiState(
            isDarkTheme = repository.isDarkTheme(),
            remoteJsonUrl = repository.getRemoteJsonUrl(),
            webhookUrl = repository.getWebhookUrl(),
            githubToken = repository.getGithubToken(),
            pendingPublishCount = repository.getPendingPublishBrandIds().size,
            isDeveloperModeUnlocked = repository.isDeveloperModeUnlocked()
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
            val incoming = if (_uiState.value.isDeveloperModeUnlocked) {
                repository.loadIncomingReports()
            } else {
                emptyList()
            }
            _uiState.update {
                it.copy(
                    database = db,
                    submittedReports = reports,
                    incomingReports = incoming,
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
            // Arka planda merkezi bildirim havuzu senkronizasyonu
            val (syncedMine, syncedIncoming) = repository.syncReportsFromCentralPool()
            _uiState.update { state ->
                state.copy(
                    submittedReports = syncedMine,
                    incomingReports = if (state.isDeveloperModeUnlocked) syncedIncoming else emptyList()
                )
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
                if (digitsOnly.isNotEmpty()) {
                    if (!TurkishSearchNormalizer.isValidBarcode(digitsOnly)) {
                        _uiState.update {
                            it.copy(reportBarcodeError = "Okunan barkod ($digitsOnly) 8 veya 13 haneli olmalıdır.")
                        }
                    } else if (digitsOnly in _uiState.value.reportBarcodes) {
                        _uiState.update {
                            it.copy(reportBarcodeError = "$digitsOnly barkodu zaten eklendi.")
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                reportBarcodes = it.reportBarcodes + digitsOnly,
                                reportBarcode = "",
                                reportBarcodeError = null
                            )
                        }
                    }
                }
            }

            ScannerTarget.FILL_INCORRECT_BARCODE -> {
                if (digitsOnly.isNotEmpty()) {
                    val matchedBrand = findBrandByBarcode(digitsOnly)
                    _uiState.update { state ->
                        state.copy(
                            incorrectBarcode = digitsOnly,
                            incorrectBarcodeError = if (!TurkishSearchNormalizer.isValidBarcode(digitsOnly)) {
                                "Okunan barkod ($digitsOnly) 8 veya 13 haneli olmalıdır."
                            } else {
                                null
                            },
                            selectedIncorrectBrand = matchedBrand ?: state.selectedIncorrectBrand,
                            incorrectSearchQuery = matchedBrand?.markaAdi ?: state.incorrectSearchQuery
                        )
                    }
                }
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
        val clean = textOrBarcode.trim()
        _uiState.update {
            if (isBarcode && TurkishSearchNormalizer.isValidBarcode(clean)) {
                it.copy(
                    reportTabMode = ReportTabMode.NEW_PRODUCT,
                    reportBrandName = "",
                    reportBarcode = "",
                    reportBarcodes = listOf(clean),
                    reportBarcodeError = null,
                    lastSubmittedReportForMail = null
                )
            } else {
                it.copy(
                    reportTabMode = ReportTabMode.NEW_PRODUCT,
                    reportBrandName = if (isBarcode) "" else textOrBarcode,
                    reportBarcode = if (isBarcode) textOrBarcode else "",
                    reportBarcodes = emptyList(),
                    reportBarcodeError = null,
                    lastSubmittedReportForMail = null
                )
            }
        }
    }

    fun selectReportTabMode(mode: ReportTabMode) {
        _uiState.update { it.copy(reportTabMode = mode) }
    }

    fun updateReportType(type: String) {
        _uiState.update { it.copy(reportType = type) }
    }

    fun updateReportBrandName(name: String) {
        _uiState.update { it.copy(reportBrandName = name) }
    }

    fun updateReportBarcode(barcode: String) {
        _uiState.update {
            it.copy(
                reportBarcode = barcode,
                reportBarcodeError = null
            )
        }
    }

    fun addReportBarcodesFromInput() {
        val state = _uiState.value
        val tokens = BarcodeMatcher.parseStrictTokens(state.reportBarcode)
        if (tokens.isEmpty()) {
            _uiState.update {
                it.copy(reportBarcodeError = "Eklemek için 8 veya 13 haneli barkod giriniz.")
            }
            return
        }
        val invalidToken = tokens.firstOrNull { !TurkishSearchNormalizer.isValidBarcode(it) }
        if (invalidToken != null) {
            _uiState.update {
                it.copy(reportBarcodeError = "Geçersiz barkod formatı: \"$invalidToken\". Yalnızca 8 veya 13 haneli rakam giriniz.")
            }
            return
        }

        val currentSet = state.reportBarcodes.toMutableSet()
        val added = ArrayList<String>()
        val duplicates = ArrayList<String>()
        for (token in tokens) {
            if (currentSet.add(token)) {
                added.add(token)
            } else {
                duplicates.add(token)
            }
        }

        if (added.isEmpty()) {
            _uiState.update {
                it.copy(
                    reportBarcodeError = "${duplicates.first()} barkodu zaten listeye eklendi."
                )
            }
            return
        }

        _uiState.update {
            it.copy(
                reportBarcodes = it.reportBarcodes + added,
                reportBarcode = "",
                reportBarcodeError = if (duplicates.isNotEmpty()) {
                    "Yinelenen barkod (${duplicates.first()}) tekrar eklenmedi."
                } else {
                    null
                }
            )
        }
    }

    fun removeReportBarcode(barcode: String) {
        _uiState.update {
            it.copy(
                reportBarcodes = it.reportBarcodes.filterNot { code -> code == barcode },
                reportBarcodeError = null
            )
        }
    }

    fun updateReportCategory(category: String) {
        _uiState.update { it.copy(reportCategory = category) }
    }

    fun updateReportNotes(notes: String) {
        _uiState.update { it.copy(reportNotes = notes) }
    }

    // Mode 2: Hatalı Bildir actions
    fun updateIncorrectSearchQuery(query: String) {
        _uiState.update { state ->
            val keepSelection = state.selectedIncorrectBrand?.markaAdi?.equals(query.trim(), ignoreCase = true) == true
            state.copy(
                incorrectSearchQuery = query,
                selectedIncorrectBrand = if (keepSelection) state.selectedIncorrectBrand else null
            )
        }
    }

    fun selectIncorrectBrand(brand: BrandItem) {
        _uiState.update {
            it.copy(
                selectedIncorrectBrand = brand,
                incorrectSearchQuery = brand.markaAdi
            )
        }
    }

    fun clearSelectedIncorrectBrand() {
        _uiState.update {
            it.copy(
                selectedIncorrectBrand = null,
                incorrectSearchQuery = ""
            )
        }
    }

    fun updateIncorrectBarcode(barcode: String) {
        _uiState.update {
            it.copy(
                incorrectBarcode = barcode,
                incorrectBarcodeError = null
            )
        }
    }

    fun updateIncorrectErrorType(errorType: String) {
        _uiState.update { it.copy(incorrectErrorType = errorType) }
    }

    fun updateIncorrectCorrectInfo(info: String) {
        _uiState.update { it.copy(incorrectCorrectInfo = info) }
    }

    fun updateIncorrectNotes(notes: String) {
        _uiState.update { it.copy(incorrectNotes = notes) }
    }

    fun filteredIncorrectBrandSuggestions(): List<BrandItem> {
        val state = _uiState.value
        val db = state.database
        val query = state.incorrectSearchQuery.trim()
        val barcodeQuery = state.incorrectBarcode.trim()

        if (query.isEmpty() && barcodeQuery.isEmpty()) return emptyList()
        if (state.selectedIncorrectBrand?.markaAdi?.equals(query, ignoreCase = true) == true) {
            return emptyList()
        }

        val results = LinkedHashMap<String, BrandItem>(6)
        if (barcodeQuery.isNotEmpty()) {
            BarcodeMatcher.parseStrictTokens(barcodeQuery).forEach { token ->
                val digits = token.filter { it.isDigit() }
                if (digits.length >= 6) {
                    BarcodeMatcher.findMatch(digits, db.markalar)?.let { results[it.id] = it }
                }
            }
        }
        if (query.isNotEmpty()) {
            val normQuery = TurkishSearchNormalizer.normalize(query)
            val index = getSearchIndex(db)
            for (entry in index) {
                val brand = entry.brand
                if (entry.normName.contains(normQuery) ||
                    entry.normCompany.contains(normQuery) ||
                    brand.barkodlar.any { it.contains(query) }
                ) {
                    results.putIfAbsent(brand.id, brand)
                    if (results.size >= 6) break
                }
            }
        }
        return results.values.take(6).toList()
    }

    // Mode 3: Uygulama İstek / Şikayet actions
    fun updateFeedbackType(type: String) {
        _uiState.update { it.copy(feedbackType = type) }
    }

    fun updateFeedbackTitle(title: String) {
        _uiState.update { it.copy(feedbackTitle = title) }
    }

    fun updateFeedbackDetails(details: String) {
        _uiState.update { it.copy(feedbackDetails = details) }
    }

    fun submitUserReport() {
        val state = _uiState.value
        if (calculateRemainingCooldownSeconds() > 0L) return

        val nowMs = System.currentTimeMillis()
        val dateLabel = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale("tr", "TR")).format(Date(nowMs))
        val (deviceModel, platform, deviceId) = repository.buildSenderDeviceMetadata()

        val reportToSubmit: UserReport = when (state.reportTabMode) {
            ReportTabMode.NEW_PRODUCT -> {
                val trimmedBrand = state.reportBrandName.trim()
                val trimmedNotes = state.reportNotes.trim()
                val inlineTokens = BarcodeMatcher.parseStrictTokens(state.reportBarcode)
                val invalidToken = inlineTokens.firstOrNull { !TurkishSearchNormalizer.isValidBarcode(it) }
                if (invalidToken != null) {
                    _uiState.update {
                        it.copy(reportBarcodeError = "Geçersiz barkod formatı: \"$invalidToken\". Yalnızca 8 veya 13 haneli rakam giriniz.")
                    }
                    return
                }
                val combinedBarcodes = (state.reportBarcodes + inlineTokens).distinct()
                if (trimmedBrand.isEmpty() || trimmedNotes.length < 20) return

                UserReport(
                    id = UUID.randomUUID().toString().take(8),
                    bildirimTuru = state.reportType,
                    sekmeTuru = ReportTabMode.NEW_PRODUCT.label,
                    markaAdi = trimmedBrand,
                    barkod = combinedBarcodes.joinToString(", "),
                    barkodlar = combinedBarcodes,
                    kategori = state.reportCategory,
                    gerekce = trimmedNotes,
                    tarihEtiketi = dateLabel,
                    olusturulmaMs = nowMs,
                    durumEtiketi = ReportStatus.PENDING,
                    cihazModeli = deviceModel,
                    platform = platform,
                    cihazKimligi = deviceId
                )
            }

            ReportTabMode.INCORRECT_INFO -> {
                val selectedBrand = state.selectedIncorrectBrand
                val typedQuery = state.incorrectSearchQuery.trim()
                val inlineTokens = BarcodeMatcher.parseStrictTokens(state.incorrectBarcode)
                val invalidToken = inlineTokens.firstOrNull { !TurkishSearchNormalizer.isValidBarcode(it) }
                if (invalidToken != null) {
                    _uiState.update {
                        it.copy(incorrectBarcodeError = "Geçersiz barkod formatı: \"$invalidToken\". Yalnızca 8 veya 13 haneli rakam giriniz.")
                    }
                    return
                }
                val barcodes = inlineTokens.distinct()
                val hasTarget = selectedBrand != null || typedQuery.isNotEmpty() || barcodes.isNotEmpty()
                val cleanCorrectInfo = state.incorrectCorrectInfo.trim()
                val cleanNotes = state.incorrectNotes.trim()
                if (!hasTarget || cleanCorrectInfo.isEmpty() || cleanNotes.length < 20) return

                val targetBrandName = selectedBrand?.markaAdi
                    ?: typedQuery.ifEmpty { "Barkod: ${barcodes.joinToString(", ")}" }
                val effectiveBarcodes = barcodes.ifEmpty { selectedBrand?.barkodlar?.take(1).orEmpty() }

                UserReport(
                    id = UUID.randomUUID().toString().take(8),
                    bildirimTuru = "Hatalı Bildir: ${state.incorrectErrorType}",
                    sekmeTuru = ReportTabMode.INCORRECT_INFO.label,
                    markaAdi = targetBrandName,
                    barkod = effectiveBarcodes.joinToString(", "),
                    barkodlar = effectiveBarcodes,
                    kategori = selectedBrand?.kategori ?: BrandCategories.OTHER,
                    gerekce = "Doğru Bilgi: $cleanCorrectInfo\nGerekçe: $cleanNotes",
                    hataTuru = state.incorrectErrorType,
                    dogruBilgi = cleanCorrectInfo,
                    hedefMarkaId = selectedBrand?.id.orEmpty(),
                    tarihEtiketi = dateLabel,
                    olusturulmaMs = nowMs,
                    durumEtiketi = ReportStatus.PENDING,
                    cihazModeli = deviceModel,
                    platform = platform,
                    cihazKimligi = deviceId
                )
            }

            ReportTabMode.APP_FEEDBACK -> {
                val cleanTitle = state.feedbackTitle.trim()
                val cleanDetails = state.feedbackDetails.trim()
                if (cleanTitle.isEmpty() || cleanDetails.length < 20) return

                UserReport(
                    id = UUID.randomUUID().toString().take(8),
                    bildirimTuru = state.feedbackType,
                    sekmeTuru = ReportTabMode.APP_FEEDBACK.label,
                    markaAdi = cleanTitle,
                    barkod = "",
                    barkodlar = emptyList(),
                    kategori = "Uygulama Geri Bildirimi",
                    gerekce = cleanDetails,
                    istekBasligi = cleanTitle,
                    tarihEtiketi = dateLabel,
                    olusturulmaMs = nowMs,
                    durumEtiketi = ReportStatus.PENDING,
                    cihazModeli = deviceModel,
                    platform = platform,
                    cihazKimligi = deviceId
                )
            }
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingReport = true) }
            val updatedList = repository.submitReport(reportToSubmit)
            val updatedIncoming = if (_uiState.value.isDeveloperModeUnlocked) {
                repository.loadIncomingReports()
            } else {
                emptyList()
            }
            _uiState.update { current ->
                when (current.reportTabMode) {
                    ReportTabMode.NEW_PRODUCT -> current.copy(
                        submittedReports = updatedList,
                        incomingReports = updatedIncoming,
                        reportBrandName = "",
                        reportBarcode = "",
                        reportBarcodes = emptyList(),
                        reportBarcodeError = null,
                        reportNotes = "",
                        isSubmittingReport = false,
                        cooldownRemainingSeconds = 180L,
                        lastSubmittedReportForMail = updatedList.firstOrNull()
                    )
                    ReportTabMode.INCORRECT_INFO -> current.copy(
                        submittedReports = updatedList,
                        incomingReports = updatedIncoming,
                        incorrectSearchQuery = "",
                        selectedIncorrectBrand = null,
                        incorrectBarcode = "",
                        incorrectBarcodeError = null,
                        incorrectCorrectInfo = "",
                        incorrectNotes = "",
                        isSubmittingReport = false,
                        cooldownRemainingSeconds = 180L,
                        lastSubmittedReportForMail = updatedList.firstOrNull()
                    )
                    ReportTabMode.APP_FEEDBACK -> current.copy(
                        submittedReports = updatedList,
                        incomingReports = updatedIncoming,
                        feedbackTitle = "",
                        feedbackDetails = "",
                        isSubmittingReport = false,
                        cooldownRemainingSeconds = 180L,
                        lastSubmittedReportForMail = updatedList.firstOrNull()
                    )
                }
            }
        }
    }

    fun dismissLastSubmittedMailBanner() {
        _uiState.update { it.copy(lastSubmittedReportForMail = null) }
    }

    fun unlockDeveloperMode() {
        repository.setDeveloperModeUnlocked(true)
        _uiState.update { it.copy(isDeveloperModeUnlocked = true) }
        refreshIncomingReports()
    }

    fun lockDeveloperMode() {
        repository.setDeveloperModeUnlocked(false)
        _uiState.update {
            it.copy(
                isDeveloperModeUnlocked = false,
                incomingReports = emptyList(),
                activeReportForAdminReview = null
            )
        }
    }

    fun refreshIncomingReports() {
        if (_uiState.value.isSyncingIncomingReports) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncingIncomingReports = true) }
            val (mine, incoming) = repository.syncReportsFromCentralPool()
            _uiState.update { state ->
                val activeId = state.activeReportForAdminReview?.id
                val refreshedActive = if (activeId != null && state.isDeveloperModeUnlocked) {
                    incoming.find { it.id == activeId } ?: state.activeReportForAdminReview
                } else {
                    null
                }
                state.copy(
                    submittedReports = mine,
                    incomingReports = if (state.isDeveloperModeUnlocked) incoming else emptyList(),
                    isSyncingIncomingReports = false,
                    activeReportForAdminReview = refreshedActive
                )
            }
        }
    }

    fun openAdminReportReview(report: UserReport) {
        if (!_uiState.value.isDeveloperModeUnlocked) return
        _uiState.update {
            it.copy(
                activeReportForAdminReview = report,
                pendingApprovalConflictRequest = null
            )
        }
    }

    fun closeAdminReportReview() {
        _uiState.update {
            it.copy(
                activeReportForAdminReview = null,
                pendingApprovalConflictRequest = null
            )
        }
    }

    fun markReportInReview(reportId: String) {
        if (!_uiState.value.isDeveloperModeUnlocked) return
        viewModelScope.launch {
            val (mine, incoming, synced) = repository.updateReportStatus(reportId, ReportStatus.IN_REVIEW)
            _uiState.update { state ->
                state.copy(
                    submittedReports = mine,
                    incomingReports = incoming,
                    activeReportForAdminReview = incoming.find { it.id == reportId },
                    githubPublishSuccess = true,
                    githubPublishMessage = if (synced) {
                        "Bildirim durumu \"İnceleniyor\" olarak işaretlendi ve pending_reports.json güncellendi."
                    } else {
                        "Bildirim durumu \"İnceleniyor\" olarak işaretlendi (GitHub yayını için Token ile yayınlayın)."
                    }
                )
            }
        }
    }

    fun rejectOrDeleteReport(reportId: String) {
        if (!_uiState.value.isDeveloperModeUnlocked) return
        viewModelScope.launch {
            val (mine, incoming, synced) = repository.rejectOrDeleteReport(reportId)
            _uiState.update { state ->
                state.copy(
                    submittedReports = mine,
                    incomingReports = incoming,
                    activeReportForAdminReview = null,
                    pendingApprovalConflictRequest = null,
                    githubPublishSuccess = true,
                    githubPublishMessage = if (synced) {
                        "Bildirim reddedildi ve ortak listeden (pending_reports.json) silindi."
                    } else {
                        "Bildirim reddedildi ve yerel listeden kaldırıldı (Ortak listeden silmek için GitHub'a Yayınla'yı kullanın)."
                    }
                )
            }
        }
    }

    fun markFeedbackApproved(reportId: String) {
        if (!_uiState.value.isDeveloperModeUnlocked) return
        viewModelScope.launch {
            val (mine, incoming, synced) = repository.updateReportStatus(reportId, ReportStatus.APPROVED)
            _uiState.update { state ->
                state.copy(
                    submittedReports = mine,
                    incomingReports = incoming,
                    activeReportForAdminReview = incoming.find { it.id == reportId },
                    pendingApprovalConflictRequest = null,
                    githubPublishSuccess = true,
                    githubPublishMessage = if (synced) {
                        "Geri bildirim \"Onaylandı\" olarak işaretlendi ve pending_reports.json güncellendi."
                    } else {
                        "Geri bildirim \"Onaylandı\" olarak işaretlendi (Ortak havuzu güncellemek için GitHub'a Yayınla'yı kullanın)."
                    }
                )
            }
        }
    }

    fun requestApproveReportAndAddBrand(
        report: UserReport,
        isBoycott: Boolean,
        parentCompanyAndOrigin: String
    ) {
        if (!_uiState.value.isDeveloperModeUnlocked) return
        if (report.isAppFeedback) {
            markFeedbackApproved(report.id)
            return
        }
        val conflicts = BarcodeMatcher.findBarcodeConflicts(
            barcodes = report.allBarcodes(),
            brands = _uiState.value.database.markalar
        )
        if (conflicts.isNotEmpty()) {
            _uiState.update {
                it.copy(
                    pendingApprovalConflictRequest = PendingReportApproval(
                        report = report,
                        isBoycott = isBoycott,
                        parentCompanyAndOrigin = parentCompanyAndOrigin,
                        conflicts = conflicts
                    )
                )
            }
        } else {
            approveReportAndAddBrand(report, isBoycott, parentCompanyAndOrigin)
        }
    }

    fun confirmPendingApprovalDespiteConflict() {
        val pending = _uiState.value.pendingApprovalConflictRequest ?: return
        _uiState.update { it.copy(pendingApprovalConflictRequest = null) }
        approveReportAndAddBrand(
            report = pending.report,
            isBoycott = pending.isBoycott,
            parentCompanyAndOrigin = pending.parentCompanyAndOrigin
        )
    }

    fun dismissPendingApprovalConflict() {
        _uiState.update { it.copy(pendingApprovalConflictRequest = null) }
    }

    fun approveReportAndAddBrand(
        report: UserReport,
        isBoycott: Boolean,
        parentCompanyAndOrigin: String
    ) {
        if (!_uiState.value.isDeveloperModeUnlocked) return
        if (report.isAppFeedback) {
            markFeedbackApproved(report.id)
            return
        }
        val cleanName = report.markaAdi.trim()
        if (cleanName.isEmpty()) return

        val parts = parentCompanyAndOrigin.trim().split(" - ", " / ", "(", limit = 2)
        val company = parts.firstOrNull()?.trim().orEmpty()
            .ifEmpty { if (isBoycott) "Çok Uluslu Şirket" else "Bağımsız Üretici" }
        val origin = if (parts.size > 1) {
            parts[1].replace(")", "").trim().ifEmpty { if (isBoycott) "Çok Uluslu" else "Türkiye" }
        } else {
            if (isBoycott) "Çok Uluslu" else "Türkiye"
        }

        val slug = TurkishSearchNormalizer.normalize(cleanName)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifEmpty { "marka" }
        val uniqueId = "yerlibak_${slug}_${report.id.lowercase(Locale.ENGLISH).replace(Regex("[^a-z0-9]"), "")}"
        val barcodes = report.allBarcodes()
        val cleanCategory = report.kategori.trim().ifEmpty { BrandCategories.OTHER }
        val cleanDescription = report.gerekce.trim().ifEmpty {
            "$cleanName, $company ($origin) bünyesinde faaliyet gösteren $cleanCategory markasıdır."
        }

        val newBrand = BrandItem(
            id = uniqueId,
            markaAdi = cleanName,
            kategori = cleanCategory,
            durum = if (isBoycott) BrandItem.STATUS_BOYCOTT else BrandItem.STATUS_LOCAL,
            catiSirket = company,
            mensei = origin,
            barkodlar = barcodes,
            aciklama = cleanDescription,
            populer = false,
            alternatifIdler = emptyList()
        )

        viewModelScope.launch {
            val updatedDb = repository.addBrand(_uiState.value.database, newBrand)
            val (mine, incoming, synced) = repository.updateReportStatus(report.id, ReportStatus.APPROVED)
            _uiState.update { state ->
                state.copy(
                    database = updatedDb,
                    submittedReports = mine,
                    incomingReports = incoming,
                    activeReportForAdminReview = incoming.find { it.id == report.id },
                    pendingApprovalConflictRequest = null,
                    showPublishShortcutAfterApproval = true,
                    pendingPublishCount = repository.getPendingPublishBrandIds().size,
                    githubPublishSuccess = true,
                    githubPublishMessage = if (synced) {
                        "\"$cleanName\" onaylandı, listeye eklendi ve bildirim \"Onaylandı\" olarak kaydedildi. Değişikliği tüm kullanıcılara göndermek için \"Şimdi GitHub'a Yayınla\" butonuna basın."
                    } else {
                        "\"$cleanName\" onaylandı ve yerel listeye eklendi. Tüm kullanıcılara göndermek için \"Şimdi GitHub'a Yayınla\" butonuna basın."
                    }
                )
            }
        }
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
                            showPublishShortcutAfterApproval = false,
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
