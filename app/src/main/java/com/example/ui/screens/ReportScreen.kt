package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.model.BrandCategories
import com.example.model.ReportTypes
import com.example.model.TurkishSearchNormalizer
import com.example.model.UserReport
import com.example.ui.YerliBakUiState
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalYerliBakColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReportScreen(
    uiState: YerliBakUiState,
    onSelectReportType: (String) -> Unit,
    onBrandNameChange: (String) -> Unit,
    onBarcodeChange: (String) -> Unit,
    onOpenBarcodeScanner: () -> Unit,
    onSelectCategory: (String) -> Unit,
    onNotesChange: (String) -> Unit,
    onSubmitReport: () -> Unit,
    onDismissMailBanner: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val extraColors = LocalYerliBakColors.current

    val barcodeTrimmed = uiState.reportBarcode.trim()
    val isBarcodeValid = barcodeTrimmed.isEmpty() || TurkishSearchNormalizer.isValidBarcode(barcodeTrimmed)
    val notesCount = uiState.reportNotes.trim().length
    val isNotesValid = notesCount >= 20
    val isBrandValid = uiState.reportBrandName.trim().isNotEmpty()
    val isCooldownActive = uiState.cooldownRemainingSeconds > 0L

    val canSubmit = isBrandValid && isBarcodeValid && isNotesValid && !isCooldownActive && !uiState.isSubmittingReport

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
                        text = "Ürün Bildir",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Yeni ürün önerisi, düzeltme talebi veya geri bildirim gönderin",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Editorial Moderation Notice
            item {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = extraColors.subtleSurface,
                    border = BorderStroke(1.dp, extraColors.cardBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Otomatik Yayın Yok: Tüm bildirimler editör ekibimizin doğrulamasının ardından listeye eklenir.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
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
                                    "Kayıt sunucuya iletildi ve \"İnceleme Bekliyor\" olarak eklendi."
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

            // Form Card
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
                        // 1. Report Type
                        Column {
                            Text(
                                text = "Bildirim Türü",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ReportTypes.all.forEach { type ->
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
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surface,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = extraColors.inputBorder
                            )
                        )

                        // 3. Barcode Number (Optional, 8 or 13 digits + camera scan icon)
                        Column {
                            OutlinedTextField(
                                value = uiState.reportBarcode,
                                onValueChange = onBarcodeChange,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("report_barcode_input"),
                                label = { Text("Barkod Numarası (İsteğe Bağlı)") },
                                placeholder = { Text("8 veya 13 haneli EAN/UPC") },
                                singleLine = true,
                                isError = !isBarcodeValid,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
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
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                                    unfocusedBorderColor = extraColors.inputBorder
                                )
                            )
                            if (!isBarcodeValid) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Geçerli 8 veya 13 haneli sayısal EAN/UPC formatında barkod giriniz.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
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

                        // 5. Rationale / Source Note (Min 20 chars)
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
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                                    unfocusedBorderColor = extraColors.inputBorder
                                )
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
                                text = "Gönder",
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
                                text = "Gönderilen tüm bildirimler editör ekibimiz tarafından resmi şirket kayıtları üzerinden doğrulandıktan sonra listeye eklenir.",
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
                        onMailtoClick = { launchReportMailto(context, item) }
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(8.dp)) }
        }
    }
}

@Composable
private fun SubmittedReportCard(
    report: UserReport,
    onMailtoClick: () -> Unit
) {
    val extraColors = LocalYerliBakColors.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("submitted_report_${report.id}"),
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
                Surface(
                    shape = RoundedCornerShape(50),
                    color = extraColors.warningContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.HourglassTop,
                            contentDescription = null,
                            tint = extraColors.warningAccent,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = report.durumEtiketi,
                            style = MaterialTheme.typography.labelMedium,
                            color = extraColors.warningAccent
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "${report.bildirimTuru} • ${report.kategori} • ${report.tarihEtiketi}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (report.barkod.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Barkod: ${report.barkod}",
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

private fun launchReportMailto(context: Context, report: UserReport) {
    val subject = "[YerliBak Bildirim] ${report.bildirimTuru} - ${report.markaAdi}"
    val body = buildString {
        appendLine("Bildirim Türü: ${report.bildirimTuru}")
        appendLine("Marka / Ürün Adı: ${report.markaAdi}")
        appendLine("Kategori: ${report.kategori}")
        if (report.barkod.isNotBlank()) {
            appendLine("Barkod: ${report.barkod}")
        }
        appendLine("Tarih: ${report.tarihEtiketi}")
        appendLine()
        appendLine("Gerekçe / Kaynak Notu:")
        appendLine(report.gerekce)
    }

    val intent = Intent(Intent.ACTION_SENDTO).apply {
        data = Uri.parse("mailto:")
        putExtra(Intent.EXTRA_EMAIL, arrayOf("editor@yerlibak.example.org"))
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, body)
    }

    runCatching {
        context.startActivity(Intent.createChooser(intent, "E-posta ile Gönder"))
    }.onFailure {
        Toast.makeText(context, "Cihazda e-posta uygulaması bulunamadı.", Toast.LENGTH_SHORT).show()
    }
}
