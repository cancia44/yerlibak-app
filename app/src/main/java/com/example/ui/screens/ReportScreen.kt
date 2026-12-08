package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Feedback
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.ReportProblem
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.AppFeedbackTypes
import com.example.model.BarcodeMatcher
import com.example.model.BrandCategories
import com.example.model.BrandItem
import com.example.model.ErrorReportTypes
import com.example.model.ReportTabMode
import com.example.model.ReportTypes
import com.example.model.TurkishSearchNormalizer
import com.example.model.UserReport
import com.example.ui.YerliBakUiState
import com.example.ui.components.ReportStatusBadge
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalYerliBakColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReportScreen(
    uiState: YerliBakUiState,
    onSelectReportTabMode: (ReportTabMode) -> Unit = {},
    onSelectReportType: (String) -> Unit,
    onBrandNameChange: (String) -> Unit,
    onBarcodeChange: (String) -> Unit,
    onAddBarcodes: () -> Unit = {},
    onRemoveBarcode: (String) -> Unit = {},
    onOpenBarcodeScanner: () -> Unit,
    onSelectCategory: (String) -> Unit,
    onNotesChange: (String) -> Unit,
    // Mode 2: Hatalı Bildir
    incorrectBrandSuggestions: List<BrandItem> = emptyList(),
    onIncorrectSearchQueryChange: (String) -> Unit = {},
    onSelectIncorrectBrand: (BrandItem) -> Unit = {},
    onClearIncorrectBrand: () -> Unit = {},
    onIncorrectBarcodeChange: (String) -> Unit = {},
    onOpenIncorrectBarcodeScanner: () -> Unit = {},
    onSelectIncorrectErrorType: (String) -> Unit = {},
    onIncorrectCorrectInfoChange: (String) -> Unit = {},
    onIncorrectNotesChange: (String) -> Unit = {},
    // Mode 3: Uygulama İstek / Şikayet
    onSelectFeedbackType: (String) -> Unit = {},
    onFeedbackTitleChange: (String) -> Unit = {},
    onFeedbackDetailsChange: (String) -> Unit = {},
    // Shared
    onSubmitReport: () -> Unit,
    onDismissMailBanner: () -> Unit,
    onSyncReportStatuses: () -> Unit = {},
    onAdminInspectReport: (UserReport) -> Unit = {},
    onPublishNow: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val extraColors = LocalYerliBakColors.current

    LaunchedEffect(Unit) {
        onSyncReportStatuses()
    }

    // Mode 1 validation
    val inlineTokens = remember(uiState.reportBarcode) {
        BarcodeMatcher.parseStrictTokens(uiState.reportBarcode)
    }
    val hasInvalidInlineBarcode = inlineTokens.any { !TurkishSearchNormalizer.isValidBarcode(it) }
    val barcodeErrorText = uiState.reportBarcodeError ?: if (hasInvalidInlineBarcode) {
        "Her barkod yalnızca 8 veya 13 haneli rakamlardan oluşmalıdır."
    } else {
        null
    }
    val notesCount = uiState.reportNotes.trim().length
    val canSubmitNewProduct = uiState.reportBrandName.trim().isNotEmpty() &&
        !hasInvalidInlineBarcode &&
        notesCount >= 20

    // Mode 2 validation
    val incorrectTokens = remember(uiState.incorrectBarcode) {
        BarcodeMatcher.parseStrictTokens(uiState.incorrectBarcode)
    }
    val hasInvalidIncorrectBarcode = incorrectTokens.any { !TurkishSearchNormalizer.isValidBarcode(it) }
    val incorrectBarcodeErrorText = uiState.incorrectBarcodeError ?: if (hasInvalidIncorrectBarcode) {
        "Her barkod yalnızca 8 veya 13 haneli rakamlardan oluşmalıdır."
    } else {
        null
    }
    val hasIncorrectTarget = uiState.selectedIncorrectBrand != null ||
        uiState.incorrectSearchQuery.trim().isNotEmpty() ||
        incorrectTokens.isNotEmpty()
    val incorrectNotesCount = uiState.incorrectNotes.trim().length
    val canSubmitIncorrectInfo = hasIncorrectTarget &&
        !hasInvalidIncorrectBarcode &&
        uiState.incorrectCorrectInfo.trim().isNotEmpty() &&
        incorrectNotesCount >= 20

    // Mode 3 validation
    val feedbackDetailsCount = uiState.feedbackDetails.trim().length
    val canSubmitFeedback = uiState.feedbackTitle.trim().isNotEmpty() &&
        feedbackDetailsCount >= 20

    val isCooldownActive = uiState.cooldownRemainingSeconds > 0L
    val canSubmit = !isCooldownActive && !uiState.isSubmittingReport && when (uiState.reportTabMode) {
        ReportTabMode.NEW_PRODUCT -> canSubmitNewProduct
        ReportTabMode.INCORRECT_INFO -> canSubmitIncorrectInfo
        ReportTabMode.APP_FEEDBACK -> canSubmitFeedback
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = MaterialTheme.colorScheme.surface,
        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
        focusedBorderColor = MaterialTheme.colorScheme.primary,
        unfocusedBorderColor = extraColors.inputBorder
    )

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
                        text = "Bildirim Merkezi",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Yeni ürün önerisi, hatalı bilgi düzeltme veya uygulama geri bildirimi gönderin",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Top Tabbed Card Selector
            item {
                ReportTabModeSelector(
                    selectedMode = uiState.reportTabMode,
                    onSelectMode = onSelectReportTabMode
                )
            }

            // Admin-only one-tap publish shortcut after approving a report
            if (uiState.isDeveloperModeUnlocked && uiState.showPublishShortcutAfterApproval && uiState.pendingPublishCount > 0) {
                item {
                    Surface(
                        modifier = Modifier.testTag("report_screen_publish_shortcut_banner"),
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Onaylanan marka yerel listeye eklendi (${uiState.pendingPublishCount} bekleyen değişiklik)",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Button(
                                onClick = onPublishNow,
                                enabled = !uiState.isPublishingToGithub,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("report_screen_publish_now_shortcut")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CloudUpload,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    if (uiState.isPublishingToGithub) "GitHub'a Yayınlanıyor..."
                                    else "Şimdi GitHub'a Yayınla"
                                )
                            }
                        }
                    }
                }
            }

            // Post-Submit Ready Email Banner
            uiState.lastSubmittedReportForMail?.let { savedReport ->
                item {
                    Surface(
                        modifier = Modifier.testTag("submission_success_banner"),
                        shape = MaterialTheme.shapes.large,
                        color = extraColors.localContainer,
                        border = BorderStroke(1.dp, extraColors.localAccent.copy(alpha = 0.4f))
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = extraColors.localAccent
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Bildiriminiz İnceleme Listesine Kaydedildi",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = extraColors.onLocalContainer
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = if (savedReport.webhookIletildi) {
                                    "Kayıt ortak havuza iletildi ve \"İnceleme Bekliyor\" olarak eklendi."
                                } else {
                                    "Kayıt cihazınıza \"İnceleme Bekliyor\" olarak eklendi. Dilerseniz editör ekibine hazır e-posta olarak da gönderebilirsiniz."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = extraColors.onLocalContainer
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { launchReportMailto(context, savedReport) },
                                    modifier = Modifier.testTag("send_mailto_button"),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = extraColors.localAccent,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    )
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Email,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("E-posta ile Gönder")
                                }
                                OutlinedButton(onClick = onDismissMailBanner) {
                                    Text("Tamam", color = extraColors.onLocalContainer)
                                }
                            }
                        }
                    }
                }
            }

            // Dynamic Form Card per Tab Mode
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, extraColors.cardBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        AnimatedContent(
                            targetState = uiState.reportTabMode,
                            label = "report_tab_form_transition"
                        ) { mode ->
                            when (mode) {
                                ReportTabMode.NEW_PRODUCT -> {
                                    NewProductFormContent(
                                        uiState = uiState,
                                        barcodeErrorText = barcodeErrorText,
                                        notesCount = notesCount,
                                        fieldColors = fieldColors,
                                        onSelectReportType = onSelectReportType,
                                        onBrandNameChange = onBrandNameChange,
                                        onBarcodeChange = onBarcodeChange,
                                        onAddBarcodes = onAddBarcodes,
                                        onRemoveBarcode = onRemoveBarcode,
                                        onOpenBarcodeScanner = onOpenBarcodeScanner,
                                        onSelectCategory = onSelectCategory,
                                        onNotesChange = onNotesChange
                                    )
                                }

                                ReportTabMode.INCORRECT_INFO -> {
                                    IncorrectInfoFormContent(
                                        uiState = uiState,
                                        suggestions = incorrectBrandSuggestions,
                                        barcodeErrorText = incorrectBarcodeErrorText,
                                        notesCount = incorrectNotesCount,
                                        fieldColors = fieldColors,
                                        onSearchQueryChange = onIncorrectSearchQueryChange,
                                        onSelectBrand = onSelectIncorrectBrand,
                                        onClearBrand = onClearIncorrectBrand,
                                        onBarcodeChange = onIncorrectBarcodeChange,
                                        onOpenBarcodeScanner = onOpenIncorrectBarcodeScanner,
                                        onSelectErrorType = onSelectIncorrectErrorType,
                                        onCorrectInfoChange = onIncorrectCorrectInfoChange,
                                        onNotesChange = onIncorrectNotesChange
                                    )
                                }

                                ReportTabMode.APP_FEEDBACK -> {
                                    AppFeedbackFormContent(
                                        uiState = uiState,
                                        detailsCount = feedbackDetailsCount,
                                        fieldColors = fieldColors,
                                        onSelectFeedbackType = onSelectFeedbackType,
                                        onTitleChange = onFeedbackTitleChange,
                                        onDetailsChange = onFeedbackDetailsChange
                                    )
                                }
                            }
                        }

                        // Flood / Spam 3-min Cooldown Warning
                        AnimatedVisibility(visible = isCooldownActive) {
                            val mins = uiState.cooldownRemainingSeconds / 60
                            val secs = uiState.cooldownRemainingSeconds % 60
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = extraColors.warningContainer
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Timer,
                                        contentDescription = null,
                                        tint = extraColors.warningAccent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Spam koruması aktif: Yeni bildirim göndermek için $mins dk ${secs.toString().padStart(2, '0')} sn bekleyiniz.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }

                        // Submit Button
                        Button(
                            onClick = {
                                focusManager.clearFocus()
                                onSubmitReport()
                            },
                            enabled = canSubmit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("submit_report_button"),
                            shape = MaterialTheme.shapes.medium
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = when (uiState.reportTabMode) {
                                    ReportTabMode.NEW_PRODUCT -> "Ürün Bildirimini Gönder"
                                    ReportTabMode.INCORRECT_INFO -> "Hata Bildirimini Gönder"
                                    ReportTabMode.APP_FEEDBACK -> "Geri Bildirimi Gönder"
                                },
                                style = MaterialTheme.typography.labelLarge
                            )
                        }

                        // Editorial Footer Note
                        Row(
                            verticalAlignment = Alignment.Top,
                            modifier = Modifier.padding(top = 2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .size(16.dp)
                                    .padding(top = 2.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = when (uiState.reportTabMode) {
                                    ReportTabMode.NEW_PRODUCT ->
                                        "Otomatik Yayın Yok: Tüm yeni ürün bildirimleri editör doğrulamasının ardından listeye eklenir."
                                    ReportTabMode.INCORRECT_INFO ->
                                        "Hata bildirimleri doğrulandıktan sonra mevcut marka kaydı güncellenir."
                                    ReportTabMode.APP_FEEDBACK ->
                                        "İstek ve hata şikayetleri marka listesine eklenmez; yalnızca geliştirme ve inceleme takibi için kaydedilir."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Submitted Reports History
            item {
                Text(
                    text = "Gönderdiğim Bildirimler (${uiState.submittedReports.size})",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            if (uiState.submittedReports.isEmpty()) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, extraColors.cardBorder)
                    ) {
                        Text(
                            text = "Henüz gönderilmiş bir bildiriminiz bulunmuyor.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                itemsIndexed(
                    items = uiState.submittedReports,
                    key = { index, item -> "${item.id}_$index" }
                ) { _, item ->
                    SubmittedReportCard(
                        report = item,
                        isDeveloperModeUnlocked = uiState.isDeveloperModeUnlocked,
                        onMailtoClick = { launchReportMailto(context, item) },
                        onAdminClick = { onAdminInspectReport(item) }
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(8.dp)) }
        }
    }
}

@Composable
private fun ReportTabModeSelector(
    selectedMode: ReportTabMode,
    onSelectMode: (ReportTabMode) -> Unit
) {
    val extraColors = LocalYerliBakColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("report_mode_selector"),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ReportTabMode.entries.forEach { mode ->
            val selected = mode == selectedMode
            val (icon, tag) = when (mode) {
                ReportTabMode.NEW_PRODUCT -> Icons.Rounded.AddCircleOutline to "report_mode_tab_product"
                ReportTabMode.INCORRECT_INFO -> Icons.Rounded.ReportProblem to "report_mode_tab_incorrect"
                ReportTabMode.APP_FEEDBACK -> Icons.Rounded.Feedback to "report_mode_tab_feedback"
            }

            Surface(
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 72.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .clickable { onSelectMode(mode) }
                    .testTag(tag),
                shape = MaterialTheme.shapes.medium,
                color = if (selected) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surface
                },
                border = BorderStroke(
                    width = if (selected) 1.5.dp else 1.dp,
                    color = if (selected) MaterialTheme.colorScheme.primary else extraColors.cardBorder
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = mode.label,
                        tint = if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = mode.label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NewProductFormContent(
    uiState: YerliBakUiState,
    barcodeErrorText: String?,
    notesCount: Int,
    fieldColors: androidx.compose.material3.TextFieldColors,
    onSelectReportType: (String) -> Unit,
    onBrandNameChange: (String) -> Unit,
    onBarcodeChange: (String) -> Unit,
    onAddBarcodes: () -> Unit,
    onRemoveBarcode: (String) -> Unit,
    onOpenBarcodeScanner: () -> Unit,
    onSelectCategory: (String) -> Unit,
    onNotesChange: (String) -> Unit
) {
    val extraColors = LocalYerliBakColors.current
    val isNotesValid = notesCount >= 20

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // 1. Product Proposal Type
        Column {
            Text(
                text = "Öneri Türü",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ReportTypes.productProposalTypes.forEach { type ->
                    val selected = uiState.reportType == type
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectReportType(type) },
                        modifier = Modifier.testTag("report_type_chip_$type"),
                        label = {
                            Text(
                                text = type,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                            )
                        },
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
            }
        }

        // 2. Brand / Product Name
        OutlinedTextField(
            value = uiState.reportBrandName,
            onValueChange = onBrandNameChange,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("report_brand_name_input"),
            label = { Text("Marka / Ürün Adı *") },
            placeholder = { Text("Örn: Marka veya ürün adı") },
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            colors = fieldColors
        )

        // 3. Multi-Barcode Input
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = uiState.reportBarcode,
                onValueChange = onBarcodeChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("report_barcode_input"),
                label = { Text("Barkod Numaraları (İsteğe Bağlı)") },
                placeholder = { Text("8697414055027, 8697414055034") },
                supportingText = {
                    Text("Virgül veya satır sonu ile birden fazla 8/13 haneli barkod girebilirsiniz.")
                },
                minLines = 1,
                maxLines = 3,
                isError = barcodeErrorText != null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                trailingIcon = {
                    IconButton(
                        onClick = onOpenBarcodeScanner,
                        modifier = Modifier.testTag("report_scan_barcode_icon")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.QrCodeScanner,
                            contentDescription = "Kamera ile Barkod Okut",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                shape = MaterialTheme.shapes.medium,
                colors = fieldColors
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onAddBarcodes,
                    enabled = uiState.reportBarcode.isNotBlank(),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("report_add_barcode_button"),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("+ Barkod Ekle")
                }

                OutlinedButton(
                    onClick = onOpenBarcodeScanner,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("report_scan_and_add_barcode_button"),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, extraColors.inputBorder)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.QrCodeScanner,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Kamerayla Ekle")
                }
            }

            if (barcodeErrorText != null) {
                Text(
                    text = barcodeErrorText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.testTag("report_barcode_error_text")
                )
            }

            if (uiState.reportBarcodes.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.testTag("report_barcode_chips_container")
                ) {
                    uiState.reportBarcodes.forEach { code ->
                        InputChip(
                            selected = true,
                            onClick = { onRemoveBarcode(code) },
                            modifier = Modifier.testTag("report_barcode_chip_$code"),
                            label = {
                                Text(
                                    text = code,
                                    fontFamily = JetBrainsMonoFamily,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "$code barkodunu kaldır",
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            colors = InputChipDefaults.inputChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                selectedTrailingIconColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        )
                    }
                }
            }
        }

        // 4. Category Selection
        Column {
            Text(
                text = "Kategori",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(8.dp))
            val formCategories = remember(uiState.database.markalar) {
                BrandCategories.allFormCategories(uiState.database.markalar)
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                formCategories.forEach { category ->
                    val selected = uiState.reportCategory == category
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectCategory(category) },
                        modifier = Modifier.testTag("report_category_chip_$category"),
                        label = { Text(category) },
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = extraColors.inputBorder,
                            borderWidth = 1.dp
                        ),
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    )
                }
            }
        }

        // 5. Rationale / Source Note
        Column {
            OutlinedTextField(
                value = uiState.reportNotes,
                onValueChange = onNotesChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("report_notes_input"),
                label = { Text("Gerekçe / Kaynak Notu *") },
                placeholder = { Text("Çatı şirket, ticaret sicil veya resmi kaynak bilgisini yazın...") },
                minLines = 3,
                maxLines = 6,
                shape = MaterialTheme.shapes.medium,
                colors = fieldColors
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (!isNotesValid) {
                        "Lütfen çatı şirket veya kaynak bilgisini kısaca belirtin (en az 20 karakter)"
                    } else {
                        "Kaynak notu yeterli uzunlukta"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isNotesValid) extraColors.localAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "$notesCount / 20",
                    fontFamily = JetBrainsMonoFamily,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isNotesValid) extraColors.localAccent else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IncorrectInfoFormContent(
    uiState: YerliBakUiState,
    suggestions: List<BrandItem>,
    barcodeErrorText: String?,
    notesCount: Int,
    fieldColors: androidx.compose.material3.TextFieldColors,
    onSearchQueryChange: (String) -> Unit,
    onSelectBrand: (BrandItem) -> Unit,
    onClearBrand: () -> Unit,
    onBarcodeChange: (String) -> Unit,
    onOpenBarcodeScanner: () -> Unit,
    onSelectErrorType: (String) -> Unit,
    onCorrectInfoChange: (String) -> Unit,
    onNotesChange: (String) -> Unit
) {
    val extraColors = LocalYerliBakColors.current
    val isNotesValid = notesCount >= 20

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // 1. Existing Brand Search or Selected Brand Card
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = uiState.incorrectSearchQuery,
                onValueChange = onSearchQueryChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("incorrect_brand_search_input"),
                label = { Text("Hatalı Marka / Ürün Ara *") },
                placeholder = { Text("Marka adı veya şirket yazarak listeden seçin...") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                trailingIcon = {
                    if (uiState.incorrectSearchQuery.isNotEmpty()) {
                        IconButton(onClick = onClearBrand) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Aramayı temizle"
                            )
                        }
                    }
                },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                colors = fieldColors
            )

            // Selected Brand Badge
            uiState.selectedIncorrectBrand?.let { brand ->
                val isBoycott = brand.isBoycott
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("incorrect_selected_brand_card"),
                    shape = MaterialTheme.shapes.medium,
                    color = if (isBoycott) extraColors.boycottContainer else extraColors.localContainer,
                    border = BorderStroke(
                        1.dp,
                        if (isBoycott) extraColors.boycottAccent.copy(alpha = 0.45f)
                        else extraColors.localAccent.copy(alpha = 0.45f)
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Seçili Marka: ${brand.markaAdi}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${brand.kategori} • ${if (isBoycott) "Boykot Listesinde" else "Yerli & Bağımsız"} • ${brand.catiSirket}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(
                            onClick = onClearBrand,
                            modifier = Modifier.testTag("incorrect_clear_brand_button")
                        ) {
                            Text("Değiştir")
                        }
                    }
                }
            }

            // Live Brand Suggestions from Database
            if (suggestions.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Veritabanından Eşleşen Markalar (Seçmek için dokunun):",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    suggestions.forEach { brand ->
                        val isBoycott = brand.isBoycott
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.small)
                                .clickable { onSelectBrand(brand) }
                                .testTag("incorrect_brand_suggestion_${brand.id}"),
                            shape = MaterialTheme.shapes.small,
                            color = extraColors.subtleSurface,
                            border = BorderStroke(1.dp, extraColors.cardBorder)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = brand.markaAdi,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "${brand.kategori} • ${brand.catiSirket}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = if (isBoycott) "Boykot" else "Yerli",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isBoycott) extraColors.boycottAccent else extraColors.localAccent
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Barcode Input (Optional, also searches/identifies product)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            OutlinedTextField(
                value = uiState.incorrectBarcode,
                onValueChange = onBarcodeChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("incorrect_barcode_input"),
                label = { Text("İlgili Barkod (İsteğe Bağlı)") },
                placeholder = { Text("Örn: 8690504101007") },
                isError = barcodeErrorText != null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                trailingIcon = {
                    IconButton(
                        onClick = onOpenBarcodeScanner,
                        modifier = Modifier.testTag("incorrect_scan_barcode_icon")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.QrCodeScanner,
                            contentDescription = "Kamera ile Barkod Okut",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                colors = fieldColors
            )
            if (barcodeErrorText != null) {
                Text(
                    text = barcodeErrorText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.testTag("incorrect_barcode_error_text")
                )
            }
        }

        // 3. Error Type Selection
        Column {
            Text(
                text = "Hata Türü *",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ErrorReportTypes.all.forEach { errType ->
                    val selected = uiState.incorrectErrorType == errType
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectErrorType(errType) },
                        modifier = Modifier.testTag("incorrect_error_type_$errType"),
                        label = {
                            Text(
                                text = errType,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                            )
                        },
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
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
        }

        // 4. Required: Correct Information
        OutlinedTextField(
            value = uiState.incorrectCorrectInfo,
            onValueChange = onCorrectInfoChange,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("incorrect_correct_info_input"),
            label = { Text("Doğru Olması Gereken Bilgi *") },
            placeholder = { Text("Örn: Doğru kategori, güncel çatı şirket veya doğru barkod...") },
            minLines = 2,
            maxLines = 4,
            shape = MaterialTheme.shapes.medium,
            colors = fieldColors
        )

        // 5. Required: Rationale / Source Note (Min 20 chars)
        Column {
            OutlinedTextField(
                value = uiState.incorrectNotes,
                onValueChange = onNotesChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("incorrect_notes_input"),
                label = { Text("Gerekçe / Kaynak Notu *") },
                placeholder = { Text("Düzeltme gerekçesini ve resmi kaynağını yazın (en az 20 karakter)...") },
                minLines = 3,
                maxLines = 6,
                shape = MaterialTheme.shapes.medium,
                colors = fieldColors
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (!isNotesValid) {
                        "Lütfen düzeltme gerekçesini belirtin (en az 20 karakter)"
                    } else {
                        "Gerekçe notu yeterli uzunlukta"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isNotesValid) extraColors.localAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "$notesCount / 20",
                    fontFamily = JetBrainsMonoFamily,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isNotesValid) extraColors.localAccent else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppFeedbackFormContent(
    uiState: YerliBakUiState,
    detailsCount: Int,
    fieldColors: androidx.compose.material3.TextFieldColors,
    onSelectFeedbackType: (String) -> Unit,
    onTitleChange: (String) -> Unit,
    onDetailsChange: (String) -> Unit
) {
    val extraColors = LocalYerliBakColors.current
    val isDetailsValid = detailsCount >= 20

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = extraColors.subtleSurface,
            border = BorderStroke(1.dp, extraColors.cardBorder)
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Uygulama deneyimiyle ilgili öneri veya hata bildirimleriniz doğrudan geliştirici inceleme havuzuna iletilir.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        // 1. Feedback Type Selection
        Column {
            Text(
                text = "Geri Bildirim Türü *",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AppFeedbackTypes.all.forEach { fbType ->
                    val selected = uiState.feedbackType == fbType
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectFeedbackType(fbType) },
                        modifier = Modifier.testTag("feedback_type_chip_$fbType"),
                        label = {
                            Text(
                                text = fbType,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                            )
                        },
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
            }
        }

        // 2. Title
        OutlinedTextField(
            value = uiState.feedbackTitle,
            onValueChange = onTitleChange,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("feedback_title_input"),
            label = { Text("Başlık *") },
            placeholder = { Text("Örn: Tarama ekranında flaş açma kısayolu...") },
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            colors = fieldColors
        )

        // 3. Detailed Description
        Column {
            OutlinedTextField(
                value = uiState.feedbackDetails,
                onValueChange = onDetailsChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("feedback_details_input"),
                label = { Text("Detaylı Açıklama *") },
                placeholder = { Text("Karşılaştığınız hatayı, adımları veya istediğiniz özelliği açıklayın...") },
                minLines = 4,
                maxLines = 7,
                shape = MaterialTheme.shapes.medium,
                colors = fieldColors
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (!isDetailsValid) {
                        "Lütfen geri bildiriminizi kısaca detaylandırın (en az 20 karakter)"
                    } else {
                        "Açıklama yeterli uzunlukta"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isDetailsValid) extraColors.localAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "$detailsCount / 20",
                    fontFamily = JetBrainsMonoFamily,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isDetailsValid) extraColors.localAccent else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SubmittedReportCard(
    report: UserReport,
    isDeveloperModeUnlocked: Boolean,
    onMailtoClick: () -> Unit,
    onAdminClick: () -> Unit
) {
    val extraColors = LocalYerliBakColors.current
    val cardModifier = Modifier
        .fillMaxWidth()
        .testTag("submitted_report_${report.id}")
        .let { base ->
            if (isDeveloperModeUnlocked) base.clickable(onClick = onAdminClick) else base
        }

    Surface(
        modifier = cardModifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, extraColors.cardBorder)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = report.markaAdi,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                ReportStatusBadge(
                    statusLabel = report.durumEtiketi,
                    modifier = Modifier.testTag("submitted_report_status_${report.id}")
                )
            }

            Spacer(modifier = Modifier.height(4.dp))
            val metaSubtitle = buildList {
                if (report.sekmeTuru.isNotBlank()) add(report.sekmeTuru)
                add(report.bildirimTuru)
                if (!report.isAppFeedback) add(report.kategori)
                add(report.tarihEtiketi)
            }.distinct().joinToString(" • ")

            Text(
                text = metaSubtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            val reportBarcodes = remember(report) { report.allBarcodes() }
            if (reportBarcodes.isNotEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (reportBarcodes.size > 1) {
                        "Barkodlar: ${reportBarcodes.joinToString(", ")}"
                    } else {
                        "Barkod: ${reportBarcodes.first()}"
                    },
                    fontFamily = JetBrainsMonoFamily,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = report.gerekce,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            if (isDeveloperModeUnlocked) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Yönetici modu: İncelemek veya onaylamak için karta dokunun",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("admin_inspect_hint_${report.id}")
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = onMailtoClick,
                shape = MaterialTheme.shapes.small,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Email,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "E-posta Uygulamasıyla İlet",
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
    }
}

internal fun buildReportMailBody(report: UserReport): String = buildString {
    val barcodes = report.allBarcodes()
    if (report.sekmeTuru.isNotBlank()) {
        appendLine("Form Sekmesi: ${report.sekmeTuru}")
    }
    appendLine("Bildirim Türü: ${report.bildirimTuru}")
    if (report.isAppFeedback) {
        appendLine("Başlık: ${report.istekBasligi.ifBlank { report.markaAdi }}")
    } else {
        appendLine("Marka / Ürün Adı: ${report.markaAdi}")
        appendLine("Kategori: ${report.kategori}")
    }
    if (report.hataTuru.isNotBlank()) {
        appendLine("Hata Türü: ${report.hataTuru}")
    }
    if (report.dogruBilgi.isNotBlank()) {
        appendLine("Doğru Olması Gereken Bilgi: ${report.dogruBilgi}")
    }
    if (barcodes.isNotEmpty()) {
        if (barcodes.size == 1) {
            appendLine("Barkod: ${barcodes.first()}")
        } else {
            appendLine("Barkodlar (${barcodes.size}): ${barcodes.joinToString(", ")}")
        }
    }
    appendLine("Tarih: ${report.tarihEtiketi}")
    appendLine("Durum: ${report.durumEtiketi}")
    appendLine()
    appendLine("Gönderen Cihaz Bilgisi:")
    appendLine("- Cihaz Modeli: ${report.cihazModeli.ifBlank { "Bilinmiyor" }}")
    appendLine("- Platform: ${report.platform.ifBlank { "Bilinmiyor" }}")
    appendLine("- Cihaz Kimliği: ${report.cihazKimligi.ifBlank { "Bilinmiyor" }}")
    appendLine()
    appendLine(if (report.isAppFeedback) "Detaylı Açıklama:" else "Gerekçe / Kaynak Notu:")
    appendLine(report.gerekce)
}

private fun launchReportMailto(context: Context, report: UserReport) {
    val tabPrefix = report.sekmeTuru.ifBlank { "Bildirim" }
    val subject = "[YerliBak $tabPrefix] ${report.bildirimTuru} - ${report.markaAdi}"
    val body = buildReportMailBody(report)

    val intent = Intent(Intent.ACTION_SENDTO).apply {
        data = Uri.parse("mailto:")
        putExtra(Intent.EXTRA_EMAIL, arrayOf(ADMIN_REPORT_EMAIL))
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, body)
    }

    runCatching {
        context.startActivity(Intent.createChooser(intent, "E-posta ile Gönder"))
    }.onFailure {
        Toast.makeText(context, "Cihazda e-posta uygulaması bulunamadı.", Toast.LENGTH_SHORT).show()
    }
}

internal const val ADMIN_REPORT_EMAIL = "cancia48@gmail.com"
