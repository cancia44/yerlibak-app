package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.Balance
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeveloperMode
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ReportProblem
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.JsonExportHelper
import com.example.data.JsonExportResult
import com.example.data.YerliBakRepository
import com.example.model.BarcodeMatcher
import com.example.model.BrandCategories
import com.example.model.BrandItem
import com.example.model.TurkishSearchNormalizer
import com.example.model.UserReport
import com.example.ui.YerliBakUiState
import com.example.ui.components.ReportStatusBadge
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalYerliBakColors

@Composable
fun SettingsScreen(
    uiState: YerliBakUiState,
    onToggleTheme: () -> Unit,
    onCheckUpdates: () -> Unit,
    onSaveDeveloperUrls: (String, String) -> Unit,
    onSaveGithubToken: (String) -> Unit,
    onPublishToGithub: (String) -> Unit,
    onDeveloperUnlocked: () -> Unit,
    onLockDeveloperMode: () -> Unit,
    onRefreshIncomingReports: () -> Unit,
    onOpenAdminReportReview: (UserReport) -> Unit,
    onToggleBrandStatusForTesting: (String) -> Unit,
    onResetLocalCache: () -> Unit,
    onAddCustomBrand: (String, String, String, Boolean, String, String) -> Unit,
    onAddBarcodesToBrand: (String, String) -> Unit,
    onExportJson: () -> String,
    modifier: Modifier = Modifier
) {
    val extraColors = LocalYerliBakColors.current
    val allBrands = uiState.database.markalar
    val boycottCount = remember(allBrands) { allBrands.count { it.isBoycott } }
    val localCount = remember(allBrands) { allBrands.count { it.isLocal } }

    var versionTapCount by remember { mutableIntStateOf(0) }
    var lastTapMs by remember { mutableStateOf(0L) }
    var showPinDialog by remember { mutableStateOf(false) }
    var showDevConsoleDialog by remember { mutableStateOf(false) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Column {
                    Text(
                        text = "Ayarlar & Bilgi",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Görünüm tercihleri, çevrimdışı veritabanı durumu ve yasal bilgiler",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Theme Toggle Card
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, extraColors.cardBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onToggleTheme)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (uiState.isDarkTheme) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Koyu / Açık Tema",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (uiState.isDarkTheme) "Koyu tema aktif" else "Açık tema aktif",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Switch(
                            checked = uiState.isDarkTheme,
                            onCheckedChange = { onToggleTheme() },
                            modifier = Modifier.testTag("settings_theme_switch")
                        )
                    }
                }
            }

            // Database Status Card
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, extraColors.cardBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Storage,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Veritabanı Durumu",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            DatabaseStatChip(
                                label = "Mevcut Sürüm",
                                value = uiState.database.surumEtiketi,
                                modifier = Modifier.weight(1f)
                            )
                            DatabaseStatChip(
                                label = "Son Güncelleme",
                                value = uiState.database.gorunenGuncellemeTarihi,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.background,
                            border = BorderStroke(1.dp, extraColors.cardBorder)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "Toplam Marka Sayısı",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "${allBrands.size} Marka",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Rounded.ReportProblem,
                                            contentDescription = null,
                                            tint = extraColors.boycottAccent,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "$boycottCount Boykot",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = extraColors.boycottAccent
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            tint = extraColors.localAccent,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "$localCount Yerli",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = extraColors.localAccent
                                        )
                                    }
                                }
                            }
                        }

                        Button(
                            onClick = onCheckUpdates,
                            enabled = !uiState.isCheckingUpdate,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("check_updates_button"),
                            shape = MaterialTheme.shapes.medium
                        ) {
                            if (uiState.isCheckingUpdate) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Kontrol Ediliyor...")
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.CloudSync,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Güncellemeleri Kontrol Et")
                            }
                        }

                        AnimatedVisibility(visible = uiState.updateStatusMessage != null) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = extraColors.subtleSurface
                            ) {
                                Text(
                                    text = uiState.updateStatusMessage.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Legal Disclaimer Card
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, extraColors.cardBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Balance,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Yasal Sorumluluk Reddi",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = "YerliBak, kamuya açık şirket ortaklık verileri doğrultusunda tüketiciyi bilgilendirme amacıyla hazırlanmıştır.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // 7-Tap Secret Developer Trigger
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Aksiyom Studio • YerliBak v${uiState.database.gorunenSurumNumarasi}",
                        fontFamily = JetBrainsMonoFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                val now = System.currentTimeMillis()
                                val nextCount = if (now - lastTapMs > 2500L) 1 else versionTapCount + 1
                                lastTapMs = now
                                if (nextCount >= 7) {
                                    versionTapCount = 0
                                    showPinDialog = true
                                } else {
                                    versionTapCount = nextCount
                                }
                            }
                            .testTag("app_version_secret_trigger")
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                }
            }
        }
    }

    if (showPinDialog) {
        DeveloperPinDialog(
            onDismiss = { showPinDialog = false },
            onPinVerified = {
                showPinDialog = false
                onDeveloperUnlocked()
                showDevConsoleDialog = true
            }
        )
    }

    if (showDevConsoleDialog) {
        DeveloperConsoleDialog(
            uiState = uiState,
            onDismiss = { showDevConsoleDialog = false },
            onLockDeveloperMode = {
                onLockDeveloperMode()
                showDevConsoleDialog = false
            },
            onRefreshIncomingReports = onRefreshIncomingReports,
            onOpenAdminReportReview = onOpenAdminReportReview,
            onSaveUrls = onSaveDeveloperUrls,
            onSaveGithubToken = onSaveGithubToken,
            onPublishToGithub = onPublishToGithub,
            onToggleBrandStatus = onToggleBrandStatusForTesting,
            onResetCache = onResetLocalCache,
            onAddCustomBrand = onAddCustomBrand,
            onAddBarcodesToBrand = onAddBarcodesToBrand,
            onExportJson = onExportJson
        )
    }
}

@Composable
private fun DatabaseStatChip(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val extraColors = LocalYerliBakColors.current
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(1.dp, extraColors.cardBorder)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                fontFamily = JetBrainsMonoFamily,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun DeveloperPinDialog(
    onDismiss: () -> Unit,
    onPinVerified: () -> Unit
) {
    val extraColors = LocalYerliBakColors.current
    var pinInput by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text("Geliştirici Doğrulaması") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Geliştirici Paneli'ne erişmek için şifreyi giriniz.",
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = {
                        pinInput = it.filter { ch -> ch.isDigit() }.take(8)
                        pinError = null
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dev_pin_input"),
                    label = { Text("Şifre") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    isError = pinError != null,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = extraColors.inputBorder
                    )
                )
                if (pinError != null) {
                    Text(
                        text = pinError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (pinInput == "1453") {
                        onPinVerified()
                    } else {
                        pinError = "Hatalı şifre."
                    }
                },
                modifier = Modifier.testTag("dev_pin_confirm_button")
            ) {
                Text("Giriş")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("İptal")
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DeveloperConsoleDialog(
    uiState: YerliBakUiState,
    onDismiss: () -> Unit,
    onLockDeveloperMode: () -> Unit,
    onRefreshIncomingReports: () -> Unit,
    onOpenAdminReportReview: (UserReport) -> Unit,
    onSaveUrls: (String, String) -> Unit,
    onSaveGithubToken: (String) -> Unit,
    onPublishToGithub: (String) -> Unit,
    onToggleBrandStatus: (String) -> Unit,
    onResetCache: () -> Unit,
    onAddCustomBrand: (String, String, String, Boolean, String, String) -> Unit,
    onAddBarcodesToBrand: (String, String) -> Unit,
    onExportJson: () -> String
) {
    val extraColors = LocalYerliBakColors.current
    val clipboardManager = LocalClipboardManager.current
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        onRefreshIncomingReports()
    }

    var remoteUrlInput by remember(uiState.remoteJsonUrl) {
        mutableStateOf(uiState.remoteJsonUrl.ifBlank { YerliBakRepository.DEFAULT_REMOTE_JSON_URL })
    }
    var webhookUrlInput by remember(uiState.webhookUrl) { mutableStateOf(uiState.webhookUrl) }
    var githubTokenInput by remember(uiState.githubToken) { mutableStateOf(uiState.githubToken) }
    var showGithubToken by remember { mutableStateOf(false) }
    var filterText by remember { mutableStateOf("") }
    var brandIdForBarcodeAdd by remember { mutableStateOf<String?>(null) }

    // Quick Add Brand / Category state
    val availableCategories = remember(uiState.database.markalar) {
        BrandCategories.allFormCategories(uiState.database.markalar)
    }
    var newBrandName by remember { mutableStateOf("") }
    var newCompanyOrigin by remember { mutableStateOf("") }
    var selectedCategoryOption by remember { mutableStateOf(BrandCategories.FOOD) }
    var isCustomCategorySelected by remember { mutableStateOf(false) }
    var customCategoryName by remember { mutableStateOf("") }
    var newBrandIsBoycott by remember { mutableStateOf(false) }
    var newBarcode by remember { mutableStateOf("") }
    var newDescription by remember { mutableStateOf("") }
    var exportedJsonPreview by remember { mutableStateOf<String?>(null) }
    var devFeedbackMessage by remember { mutableStateOf<String?>(null) }
    var awaitingCacheResetResult by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.isCheckingUpdate, uiState.updateStatusMessage) {
        if (awaitingCacheResetResult && !uiState.isCheckingUpdate) {
            devFeedbackMessage = uiState.updateStatusMessage
                ?: "Önbellek sıfırlandı ve varsayılan uzak adresten güncellendi."
            awaitingCacheResetResult = false
        }
    }

    val saveDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            val jsonToSave = onExportJson()
            val saved = JsonExportHelper.writeToUri(context, uri, jsonToSave)
            devFeedbackMessage = if (saved) {
                "markalar.json seçilen konuma kaydedildi!"
            } else {
                "Dosya seçilen konuma yazılamadı."
            }
        }
    }

    val effectiveCategory = if (isCustomCategorySelected) customCategoryName.trim() else selectedCategoryOption
    val isBarcodeValid = BarcodeMatcher.areValidDeveloperEntries(newBarcode)
    val canAddBrand = newBrandName.trim().isNotEmpty() &&
        newCompanyOrigin.trim().isNotEmpty() &&
        effectiveCategory.isNotEmpty() &&
        isBarcodeValid

    val filteredBrands = remember(uiState.database.markalar, filterText) {
        if (filterText.isBlank()) {
            uiState.database.markalar
        } else {
            val q = TurkishSearchNormalizer.normalize(filterText)
            uiState.database.markalar.filter {
                TurkishSearchNormalizer.normalize(it.markaAdi).contains(q)
            }
        }
    }
    val displayedBrands = remember(filteredBrands) {
        filteredBrands.take(40)
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = MaterialTheme.colorScheme.surface,
        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
        focusedBorderColor = MaterialTheme.colorScheme.primary,
        unfocusedBorderColor = extraColors.inputBorder
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, extraColors.cardBorder)
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .heightIn(max = 680.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.DeveloperMode,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Geliştirici Paneli",
                            style = MaterialTheme.typography.titleLarge
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(
                            onClick = onLockDeveloperMode,
                            modifier = Modifier.testTag("dev_lock_mode_button")
                        ) {
                            Text("Kilitle", color = extraColors.boycottAccent)
                        }
                        TextButton(onClick = onDismiss) {
                            Text("Kapat")
                        }
                    }
                }

                AnimatedVisibility(visible = devFeedbackMessage != null) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        shape = MaterialTheme.shapes.small,
                        color = extraColors.localContainer,
                        border = BorderStroke(1.dp, extraColors.localAccent.copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = devFeedbackMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = extraColors.onLocalContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 1. Quick Add Brand & Category Section
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.background,
                        border = BorderStroke(1.dp, extraColors.cardBorder)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.AddCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Hızlı Yeni Marka / Kategori Ekle",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            OutlinedTextField(
                                value = newBrandName,
                                onValueChange = { newBrandName = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("dev_new_brand_name_input"),
                                label = { Text("Marka Adı *") },
                                placeholder = { Text("Örn: TazeKahve") },
                                singleLine = true,
                                colors = fieldColors
                            )

                            OutlinedTextField(
                                value = newCompanyOrigin,
                                onValueChange = { newCompanyOrigin = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("dev_new_company_origin_input"),
                                label = { Text("Çatı Şirket & Menşei *") },
                                placeholder = { Text("Örn: Anadolu Gıda A.Ş. - Türkiye (İzmir)") },
                                singleLine = true,
                                colors = fieldColors
                            )

                            Column {
                                Text(
                                    text = "Kategori",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    availableCategories.forEach { cat ->
                                        val selected = !isCustomCategorySelected && selectedCategoryOption == cat
                                        FilterChip(
                                            selected = selected,
                                            onClick = {
                                                isCustomCategorySelected = false
                                                selectedCategoryOption = cat
                                            },
                                            modifier = Modifier.testTag("dev_cat_chip_$cat"),
                                            label = { Text(cat, style = MaterialTheme.typography.labelMedium) },
                                            border = FilterChipDefaults.filterChipBorder(
                                                enabled = true,
                                                selected = selected,
                                                borderColor = extraColors.inputBorder,
                                                borderWidth = 1.dp
                                            ),
                                            colors = FilterChipDefaults.filterChipColors(
                                                containerColor = MaterialTheme.colorScheme.surface,
                                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                            )
                                        )
                                    }

                                    FilterChip(
                                        selected = isCustomCategorySelected,
                                        onClick = { isCustomCategorySelected = true },
                                        modifier = Modifier.testTag("dev_cat_chip_custom"),
                                        label = {
                                            Text(
                                                text = "Yeni Kategori Yaz...",
                                                style = MaterialTheme.typography.labelMedium
                                            )
                                        },
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = isCustomCategorySelected,
                                            borderColor = extraColors.inputBorder,
                                            borderWidth = 1.dp
                                        ),
                                        colors = FilterChipDefaults.filterChipColors(
                                            containerColor = MaterialTheme.colorScheme.surface,
                                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                        )
                                    )
                                }
                            }

                            AnimatedVisibility(visible = isCustomCategorySelected) {
                                OutlinedTextField(
                                    value = customCategoryName,
                                    onValueChange = { customCategoryName = it },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("dev_custom_category_input"),
                                    label = { Text("Yeni Kategori Adı *") },
                                    placeholder = { Text("Örn: Teknoloji, Atıştırmalık...") },
                                    singleLine = true,
                                    colors = fieldColors
                                )
                            }

                            Column {
                                Text(
                                    text = "Durum",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(
                                        selected = !newBrandIsBoycott,
                                        onClick = { newBrandIsBoycott = false },
                                        modifier = Modifier.testTag("dev_status_local_chip"),
                                        label = { Text("Yerli & Bağımsız") },
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = !newBrandIsBoycott,
                                            borderColor = extraColors.inputBorder,
                                            borderWidth = 1.dp
                                        ),
                                        colors = FilterChipDefaults.filterChipColors(
                                            containerColor = MaterialTheme.colorScheme.surface,
                                            selectedContainerColor = extraColors.localAccent,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                        )
                                    )
                                    FilterChip(
                                        selected = newBrandIsBoycott,
                                        onClick = { newBrandIsBoycott = true },
                                        modifier = Modifier.testTag("dev_status_boycott_chip"),
                                        label = { Text("Boykot Listesinde") },
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = newBrandIsBoycott,
                                            borderColor = extraColors.inputBorder,
                                            borderWidth = 1.dp
                                        ),
                                        colors = FilterChipDefaults.filterChipColors(
                                            containerColor = MaterialTheme.colorScheme.surface,
                                            selectedContainerColor = extraColors.boycottAccent,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                        )
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = newBarcode,
                                onValueChange = {
                                    newBarcode = it.filter { ch -> ch.isDigit() || ch == ',' || ch == ' ' }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("dev_new_barcode_input"),
                                label = { Text("Barkod / Şirket Ön Eki (İsteğe Bağlı)") },
                                placeholder = { Text("Örn: 8690624, 8690624000015") },
                                supportingText = {
                                    Text("Virgülle ayırarak birden fazla barkod veya 6-9 haneli şirket ön eki girebilirsiniz.")
                                },
                                singleLine = true,
                                isError = !isBarcodeValid,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                                colors = fieldColors
                            )
                            if (!isBarcodeValid) {
                                Text(
                                    text = "Her barkod/ön ek 6-9 veya 12-13 haneli sayısal değer olmalıdır.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }

                            OutlinedTextField(
                                value = newDescription,
                                onValueChange = { newDescription = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("dev_new_description_input"),
                                label = { Text("Kısa Açıklama") },
                                placeholder = { Text("Ortaklık ve menşei açıklaması...") },
                                minLines = 2,
                                maxLines = 3,
                                colors = fieldColors
                            )

                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        onAddCustomBrand(
                                            newBrandName,
                                            newCompanyOrigin,
                                            effectiveCategory,
                                            newBrandIsBoycott,
                                            newBarcode,
                                            newDescription
                                        )
                                        devFeedbackMessage = "\"${newBrandName.trim()}\" ($effectiveCategory) listeye eklendi."
                                        newBrandName = ""
                                        newCompanyOrigin = ""
                                        newBarcode = ""
                                        newDescription = ""
                                        if (isCustomCategorySelected) {
                                            selectedCategoryOption = effectiveCategory
                                            isCustomCategorySelected = false
                                            customCategoryName = ""
                                        }
                                    },
                                    enabled = canAddBrand,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("dev_add_brand_button")
                                ) {
                                    Text("Listeye Ekle", maxLines = 1)
                                }

                                OutlinedButton(
                                    onClick = {
                                        val json = onExportJson()
                                        exportedJsonPreview = if (json.length > 6_000) {
                                            json.take(6_000) + "\n... (Önizleme kısaltıldı; tam dosya ~${json.length / 1024} KB)"
                                        } else {
                                            json
                                        }
                                        val copiedFullToClipboard = json.length <= 150_000
                                        if (copiedFullToClipboard) {
                                            clipboardManager.setText(AnnotatedString(json))
                                        }
                                        when (val result = JsonExportHelper.saveToDownloads(context, json)) {
                                            is JsonExportResult.SavedToDownloads -> {
                                                devFeedbackMessage = if (copiedFullToClipboard) {
                                                    "Güncel JSON (${uiState.database.markalar.size} marka) panoya kopyalandı ve ${result.displayPath} olarak indirildi!"
                                                } else {
                                                    "Güncel JSON (${uiState.database.markalar.size} marka) ${result.displayPath} olarak indirildi! (Büyük boyut nedeniyle yalnızca dosya kaydedildi)"
                                                }
                                            }
                                            JsonExportResult.RequiresDocumentPicker -> {
                                                devFeedbackMessage = if (copiedFullToClipboard) {
                                                    "Güncel JSON (${uiState.database.markalar.size} marka) panoya kopyalandı; kaydetmek için konum seçin."
                                                } else {
                                                    "Veritabanı boyutu pano sınırını aştığı için kaydetme konumu seçin."
                                                }
                                                saveDocumentLauncher.launch(JsonExportHelper.EXPORT_FILE_NAME)
                                            }
                                            is JsonExportResult.Error -> {
                                                devFeedbackMessage = if (copiedFullToClipboard) {
                                                    "JSON panoya kopyalandı (${result.message})."
                                                } else {
                                                    "Kaydedilemedi (${result.message}). 'Farklı Kaydet' ile kaydedebilirsiniz."
                                                }
                                            }
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("dev_copy_json_button"),
                                    border = BorderStroke(1.dp, extraColors.inputBorder)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Download,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                     )
                                     Spacer(modifier = Modifier.width(6.dp))
                                     Text(
                                         text = "Güncel JSON'u Kopyala ve İndir",
                                         maxLines = 2
                                     )
                                }
                            }

                            AnimatedVisibility(visible = exportedJsonPreview != null) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 4.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "Seçilebilir JSON Çıktısı (markalar.json)",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            TextButton(
                                                onClick = {
                                                    val fullJson = onExportJson()
                                                    if (fullJson.length <= 150_000) {
                                                        clipboardManager.setText(AnnotatedString(fullJson))
                                                        devFeedbackMessage = "JSON metni tekrar panoya kopyalandı."
                                                    } else {
                                                        val preview = exportedJsonPreview.orEmpty()
                                                        clipboardManager.setText(AnnotatedString(preview))
                                                        devFeedbackMessage = "Önizleme panoya kopyalandı; tam veri (~${fullJson.length / 1024} KB) için 'Farklı Kaydet'i kullanın."
                                                    }
                                                },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                                modifier = Modifier.testTag("dev_re_copy_json_button")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.ContentCopy,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Kopyala", style = MaterialTheme.typography.labelSmall)
                                            }
                                            TextButton(
                                                onClick = {
                                                    saveDocumentLauncher.launch(JsonExportHelper.EXPORT_FILE_NAME)
                                                },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                                modifier = Modifier.testTag("dev_save_as_json_button")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.SaveAlt,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Farklı Kaydet", style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                    }

                                    OutlinedTextField(
                                        value = exportedJsonPreview.orEmpty(),
                                        onValueChange = {},
                                        readOnly = true,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("dev_exported_json_box"),
                                        textStyle = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = JetBrainsMonoFamily
                                        ),
                                        minLines = 5,
                                        maxLines = 10,
                                        colors = fieldColors
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = extraColors.cardBorder)

                    // 2. Remote JSON & Webhook Config
                    OutlinedTextField(
                        value = remoteUrlInput,
                        onValueChange = { remoteUrlInput = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dev_remote_url_input"),
                        label = { Text("Uzak JSON Veritabanı URL") },
                        placeholder = { Text(YerliBakRepository.DEFAULT_REMOTE_JSON_URL) },
                        supportingText = { Text("Boş bırakılırsa varsayılan GitHub Raw adresi kullanılır.") },
                        singleLine = true,
                        colors = fieldColors
                    )

                    OutlinedTextField(
                        value = webhookUrlInput,
                        onValueChange = { webhookUrlInput = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dev_webhook_url_input"),
                        label = { Text("Bildirim Webhook / Google Form POST URL") },
                        placeholder = { Text("https://...") },
                        singleLine = true,
                        colors = fieldColors
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                val resolvedUrl = remoteUrlInput.trim()
                                    .ifEmpty { YerliBakRepository.DEFAULT_REMOTE_JSON_URL }
                                remoteUrlInput = resolvedUrl
                                onSaveUrls(resolvedUrl, webhookUrlInput)
                                devFeedbackMessage = "Bağlantı adresleri kaydedildi."
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dev_save_urls_button")
                        ) {
                            Text("URL Kaydet")
                        }

                        OutlinedButton(
                            onClick = {
                                remoteUrlInput = YerliBakRepository.DEFAULT_REMOTE_JSON_URL
                                awaitingCacheResetResult = true
                                devFeedbackMessage = "Önbellek sıfırlanıyor, veriler varsayılan adresten çekiliyor..."
                                onResetCache()
                            },
                            enabled = !uiState.isCheckingUpdate,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dev_reset_cache_button"),
                            border = BorderStroke(1.dp, extraColors.boycottAccent.copy(alpha = 0.5f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = extraColors.boycottAccent
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Önbelleği Sıfırla")
                        }
                    }

                    HorizontalDivider(color = extraColors.cardBorder)

                    // 2B. Direct GitHub Publish (PAT stored locally on device only)
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.background,
                        border = BorderStroke(1.dp, extraColors.cardBorder)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.CloudUpload,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "GitHub'a Doğrudan Yayınla",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Text(
                                    text = if (uiState.pendingPublishCount > 0) {
                                        "${uiState.pendingPublishCount} değişiklik"
                                    } else {
                                        "Güncel"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (uiState.pendingPublishCount > 0) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }

                            OutlinedTextField(
                                value = githubTokenInput,
                                onValueChange = { githubTokenInput = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("dev_github_token_input"),
                                label = { Text("GitHub Token (PAT)") },
                                placeholder = { Text("github_pat_...") },
                                supportingText = {
                                    Text("Token yalnızca bu cihazda şifreli olarak saklanır; koda veya depoya yazılmaz.")
                                },
                                singleLine = true,
                                visualTransformation = if (showGithubToken) {
                                    VisualTransformation.None
                                } else {
                                    PasswordVisualTransformation()
                                },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                trailingIcon = {
                                    IconButton(
                                        onClick = { showGithubToken = !showGithubToken },
                                        modifier = Modifier.testTag("dev_toggle_token_visibility")
                                    ) {
                                        Icon(
                                            imageVector = if (showGithubToken) {
                                                Icons.Rounded.VisibilityOff
                                            } else {
                                                Icons.Rounded.Visibility
                                            },
                                            contentDescription = if (showGithubToken) {
                                                "Tokeni gizle"
                                            } else {
                                                "Tokeni göster"
                                            }
                                        )
                                    }
                                },
                                colors = fieldColors
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { onSaveGithubToken(githubTokenInput) },
                                    enabled = !uiState.isPublishingToGithub,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("dev_save_github_token_button"),
                                    border = BorderStroke(1.dp, extraColors.inputBorder)
                                ) {
                                    Text("Token Kaydet", maxLines = 1)
                                }

                                Button(
                                    onClick = { onPublishToGithub(githubTokenInput) },
                                    enabled = !uiState.isPublishingToGithub,
                                    modifier = Modifier
                                        .weight(1.2f)
                                        .testTag("dev_publish_github_button")
                                ) {
                                    if (uiState.isPublishingToGithub) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Yayınlanıyor...", maxLines = 1)
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.CloudUpload,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("GitHub'a Yayınla", maxLines = 1)
                                    }
                                }
                            }

                            AnimatedVisibility(visible = uiState.githubPublishMessage != null) {
                                val isSuccess = uiState.githubPublishSuccess == true
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("dev_github_publish_status"),
                                    shape = MaterialTheme.shapes.small,
                                    color = if (isSuccess) extraColors.localContainer else extraColors.boycottContainer,
                                    border = BorderStroke(
                                        1.dp,
                                        if (isSuccess) {
                                            extraColors.localAccent.copy(alpha = 0.4f)
                                        } else {
                                            extraColors.boycottAccent.copy(alpha = 0.4f)
                                        }
                                    )
                                ) {
                                    Text(
                                        text = uiState.githubPublishMessage.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isSuccess) extraColors.onLocalContainer else extraColors.onBoycottContainer,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = extraColors.cardBorder)

                    // 2C. Incoming User Reports Pool (Admin Review)
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.background,
                        border = BorderStroke(1.dp, extraColors.cardBorder)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Gelen Kullanıcı Bildirimleri (${uiState.incomingReports.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                if (uiState.isSyncingIncomingReports) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    IconButton(
                                        onClick = onRefreshIncomingReports,
                                        modifier = Modifier.testTag("dev_refresh_incoming_reports_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Refresh,
                                            contentDescription = "Gelen bildirimleri yenile",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }

                            AnimatedVisibility(visible = uiState.showPublishShortcutAfterApproval && uiState.pendingPublishCount > 0) {
                                Button(
                                    onClick = { onPublishToGithub(githubTokenInput) },
                                    enabled = !uiState.isPublishingToGithub,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("dev_publish_now_shortcut_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CloudUpload,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Şimdi GitHub'a Yayınla (${uiState.pendingPublishCount} değişiklik)")
                                }
                            }

                            if (uiState.incomingReports.isEmpty()) {
                                Text(
                                    text = "Merkezi bildirim havuzunda (pending_reports.json) henüz bekleyen veya incelenen bildirim yok.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                uiState.incomingReports.forEach { incomingReport ->
                                    val reportBarcodes = incomingReport.allBarcodes()
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onOpenAdminReportReview(incomingReport) }
                                            .testTag("dev_incoming_report_${incomingReport.id}"),
                                        shape = MaterialTheme.shapes.small,
                                        color = MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(1.dp, extraColors.cardBorder)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = incomingReport.markaAdi,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                ReportStatusBadge(statusLabel = incomingReport.durumEtiketi)
                                            }
                                            Text(
                                                text = "${incomingReport.bildirimTuru} • ${incomingReport.kategori} • ${incomingReport.tarihEtiketi}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (reportBarcodes.isNotEmpty()) {
                                                Text(
                                                    text = "Barkod: ${reportBarcodes.joinToString(", ")}",
                                                    fontFamily = JetBrainsMonoFamily,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                            val deviceSummary = listOf(
                                                incomingReport.cihazModeli,
                                                incomingReport.cihazKimligi
                                            ).filter { it.isNotBlank() }.joinToString(" • ")
                                            if (deviceSummary.isNotBlank()) {
                                                Text(
                                                    text = "Cihaz: $deviceSummary",
                                                    fontFamily = JetBrainsMonoFamily,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = extraColors.cardBorder)

                    // 3. Live Brand Status Toggle
                    Text(
                        text = "Test: Marka Durumunu Canlı Değiştir (Boykot ↔ Yerli)",
                        style = MaterialTheme.typography.titleSmall
                    )

                    OutlinedTextField(
                        value = filterText,
                        onValueChange = { filterText = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Marka filtrele...") },
                        singleLine = true,
                        colors = fieldColors
                    )

                    if (filteredBrands.size > displayedBrands.size) {
                        Text(
                            text = "İlk ${displayedBrands.size} / ${filteredBrands.size} marka gösteriliyor. Aradığınız markayı bulmak için filtreleyin.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        displayedBrands.forEach { brand ->
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.background,
                                border = BorderStroke(1.dp, extraColors.cardBorder)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = brand.markaAdi,
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                        Text(
                                            text = "${brand.kategori} • ${brand.barkodlar.size} barkod/ön ek",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = if (brand.isBoycott) "Boykot Listesinde" else "Yerli & Bağımsız",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (brand.isBoycott) extraColors.boycottAccent else extraColors.localAccent
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        OutlinedButton(
                                            onClick = { brandIdForBarcodeAdd = brand.id },
                                            modifier = Modifier.testTag("dev_add_barcode_${brand.id}"),
                                            border = BorderStroke(1.dp, extraColors.inputBorder),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Text("+ Barkod", style = MaterialTheme.typography.labelMedium)
                                        }
                                        OutlinedButton(
                                            onClick = { onToggleBrandStatus(brand.id) },
                                            modifier = Modifier.testTag("dev_toggle_${brand.id}"),
                                            border = BorderStroke(1.dp, extraColors.inputBorder),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.SwapHoriz,
                                                contentDescription = null,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text("Değiştir", style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val targetBrandForBarcode = uiState.database.markalar.find { it.id == brandIdForBarcodeAdd }
    if (targetBrandForBarcode != null) {
        AddBarcodeToBrandDialog(
            brand = targetBrandForBarcode,
            onDismiss = { brandIdForBarcodeAdd = null },
            onConfirmAdd = { rawEntries ->
                onAddBarcodesToBrand(targetBrandForBarcode.id, rawEntries)
                devFeedbackMessage = "\"${targetBrandForBarcode.markaAdi}\" markasına barkod/ön ek eklendi."
                brandIdForBarcodeAdd = null
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddBarcodeToBrandDialog(
    brand: BrandItem,
    onDismiss: () -> Unit,
    onConfirmAdd: (String) -> Unit
) {
    val extraColors = LocalYerliBakColors.current
    var entriesInput by remember { mutableStateOf("") }
    val parsedCount = BarcodeMatcher.parseEntries(entriesInput).size
    val isValid = entriesInput.isNotBlank() && parsedCount > 0 && BarcodeMatcher.areValidDeveloperEntries(entriesInput)

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.QrCode2,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text("${brand.markaAdi} — Barkod Ekle") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (brand.barkodlar.isNotEmpty()) {
                    Text(
                        text = "Kayıtlı Barkodlar / Ön Ekler:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        brand.barkodlar.forEach { code ->
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.background,
                                border = BorderStroke(1.dp, extraColors.cardBorder)
                            ) {
                                Text(
                                    text = code,
                                    fontFamily = JetBrainsMonoFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = entriesInput,
                    onValueChange = {
                        entriesInput = it.filter { ch -> ch.isDigit() || ch == ',' || ch == ' ' }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dev_brand_extra_barcode_input"),
                    label = { Text("Yeni Barkod veya Şirket Ön Eki") },
                    placeholder = { Text("8690624, 8690624000015") },
                    supportingText = {
                        Text("Virgülle ayırarak tam barkod veya 6-9 haneli şirket ön eki girin.")
                    },
                    isError = entriesInput.isNotBlank() && !isValid,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = extraColors.inputBorder
                    )
                )

                if (entriesInput.isNotBlank() && !isValid) {
                    Text(
                        text = "Her değer 6-9 veya 12-13 haneli sayısal olmalıdır.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmAdd(entriesInput) },
                enabled = isValid,
                modifier = Modifier.testTag("dev_confirm_add_barcode_button")
            ) {
                Text("Ekle")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("İptal")
            }
        }
    )
}
