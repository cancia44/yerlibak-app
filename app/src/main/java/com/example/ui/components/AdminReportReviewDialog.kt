package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.ManageSearch
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.ReportStatus
import com.example.model.UserReport
import com.example.ui.PendingReportApproval
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalYerliBakColors

@Composable
fun ReportStatusBadge(
    statusLabel: String,
    modifier: Modifier = Modifier
) {
    val extraColors = LocalYerliBakColors.current
    val normalized = statusLabel.trim()
    val (containerColor, contentColor, icon) = when (normalized) {
        ReportStatus.APPROVED -> Triple(
            extraColors.localContainer,
            extraColors.localAccent,
            Icons.Rounded.CheckCircle
        )
        ReportStatus.IN_REVIEW -> Triple(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.primary,
            Icons.Rounded.ManageSearch
        )
        else -> Triple(
            extraColors.warningContainer,
            extraColors.warningAccent,
            Icons.Rounded.HourglassTop
        )
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = containerColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = normalized.ifEmpty { ReportStatus.PENDING },
                style = MaterialTheme.typography.labelMedium,
                color = contentColor
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminReportReviewDialog(
    report: UserReport,
    pendingConflictApproval: PendingReportApproval?,
    isPublishingToGithub: Boolean,
    githubPublishMessage: String?,
    githubPublishSuccess: Boolean?,
    onDismiss: () -> Unit,
    onMarkInReview: (String) -> Unit,
    onRejectOrDelete: (String) -> Unit,
    onMarkFeedbackApproved: (String) -> Unit = {},
    onRequestApproveAndAddBrand: (UserReport, Boolean, String) -> Unit,
    onConfirmConflictApproval: () -> Unit,
    onDismissConflictApproval: () -> Unit,
    onPublishNow: () -> Unit
) {
    val extraColors = LocalYerliBakColors.current
    val defaultBoycott = remember(report.id, report.bildirimTuru) {
        report.bildirimTuru.contains("Boykot", ignoreCase = true)
    }
    var isBoycott by remember(report.id) { mutableStateOf(defaultBoycott) }
    var companyOriginInput by remember(report.id) {
        mutableStateOf(if (defaultBoycott) "Çok Uluslu Şirket - Çok Uluslu" else "Bağımsız Üretici - Türkiye")
    }
    val reportBarcodes = remember(report) { report.allBarcodes() }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.AdminPanelSettings,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = if (report.isAppFeedback) {
                    "Uygulama Geri Bildirimi İncelemesi"
                } else {
                    "Yönetici Bildirim İncelemesi"
                },
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = report.istekBasligi.ifBlank { report.markaAdi },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    ReportStatusBadge(statusLabel = report.durumEtiketi)
                }

                val metaPrefix = if (report.sekmeTuru.isNotBlank()) "${report.sekmeTuru} • " else ""
                Text(
                    text = "$metaPrefix${report.bildirimTuru} • ${report.kategori} • ${report.tarihEtiketi}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (report.isIncorrectInfoReport) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_review_incorrect_details"),
                        shape = MaterialTheme.shapes.small,
                        color = extraColors.warningContainer.copy(alpha = 0.7f),
                        border = BorderStroke(1.dp, extraColors.warningAccent.copy(alpha = 0.4f))
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (report.hataTuru.isNotBlank()) {
                                Text(
                                    text = "Hata Türü: ${report.hataTuru}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = extraColors.warningAccent
                                )
                            }
                            if (report.dogruBilgi.isNotBlank()) {
                                Text(
                                    text = "Doğru Olması Gereken Bilgi:",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = report.dogruBilgi,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                if (reportBarcodes.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = if (reportBarcodes.size > 1) "Bildirilen Barkodlar:" else "Barkod:",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            reportBarcodes.forEach { code ->
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
                                ) {
                                    Text(
                                        text = code,
                                        fontFamily = JetBrainsMonoFamily,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.background,
                    border = BorderStroke(1.dp, extraColors.cardBorder)
                ) {
                    Text(
                        text = report.gerekce,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp)
                    )
                }

                // Sender Device Info (Visible ONLY in Admin Review Dialog)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_review_device_info"),
                    shape = MaterialTheme.shapes.small,
                    color = extraColors.subtleSurface,
                    border = BorderStroke(1.dp, extraColors.cardBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.PhoneAndroid,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Gönderen Cihaz Bilgisi",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = "Cihaz Modeli: ${report.cihazModeli.ifBlank { "Bilinmiyor" }}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "İşletim Sistemi: ${report.platform.ifBlank { "Bilinmiyor" }}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "Cihaz Kimliği: ${report.cihazKimligi.ifBlank { "Bilinmiyor" }}",
                            fontFamily = JetBrainsMonoFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                HorizontalDivider(color = extraColors.cardBorder)

                if (report.isAppFeedback) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_feedback_non_db_notice"),
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                    ) {
                        Text(
                            text = "Bu kayıt uygulama istek/şikayet bildirimidir; marka veritabanına eklenmez, yalnızca durum takibi için güncellenir.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(10.dp)
                        )
                    }

                    OutlinedButton(
                        onClick = { onMarkInReview(report.id) },
                        enabled = report.durumEtiketi != ReportStatus.IN_REVIEW &&
                            report.durumEtiketi != ReportStatus.APPROVED,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_mark_in_review_button"),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ManageSearch,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("İnceleniyor Olarak İşaretle")
                    }

                    Button(
                        onClick = { onMarkFeedbackApproved(report.id) },
                        enabled = report.durumEtiketi != ReportStatus.APPROVED,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_approve_feedback_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = extraColors.localAccent,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (report.durumEtiketi == ReportStatus.APPROVED) {
                                "Onaylandı / Değerlendirildi"
                            } else {
                                "Onayla / Çözüldü İşaretle"
                            }
                        )
                    }

                    OutlinedButton(
                        onClick = { onRejectOrDelete(report.id) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_reject_delete_button"),
                        border = BorderStroke(1.dp, extraColors.boycottAccent.copy(alpha = 0.6f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = extraColors.boycottAccent
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Reddet / Sil")
                    }
                } else {
                    Text(
                        text = "Veritabanına Ekleme Ayarları",
                        style = MaterialTheme.typography.labelLarge
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !isBoycott,
                            onClick = {
                                isBoycott = false
                                if (companyOriginInput == "Çok Uluslu Şirket - Çok Uluslu") {
                                    companyOriginInput = "Bağımsız Üretici - Türkiye"
                                }
                            },
                            modifier = Modifier.testTag("admin_approve_local_chip"),
                            label = { Text("Yerli & Bağımsız") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = extraColors.localAccent,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            )
                        )
                        FilterChip(
                            selected = isBoycott,
                            onClick = {
                                isBoycott = true
                                if (companyOriginInput == "Bağımsız Üretici - Türkiye") {
                                    companyOriginInput = "Çok Uluslu Şirket - Çok Uluslu"
                                }
                            },
                            modifier = Modifier.testTag("admin_approve_boycott_chip"),
                            label = { Text("Boykot Listesinde") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = extraColors.boycottAccent,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            )
                        )
                    }

                    OutlinedTextField(
                        value = companyOriginInput,
                        onValueChange = { companyOriginInput = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_approve_company_input"),
                        label = { Text("Çatı Şirket & Menşei") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = extraColors.inputBorder
                        )
                    )

                    Spacer(modifier = Modifier.height(2.dp))

                    OutlinedButton(
                        onClick = { onMarkInReview(report.id) },
                        enabled = report.durumEtiketi != ReportStatus.IN_REVIEW &&
                            report.durumEtiketi != ReportStatus.APPROVED,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_mark_in_review_button"),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ManageSearch,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("İnceleniyor Olarak İşaretle")
                    }

                    Button(
                        onClick = {
                            onRequestApproveAndAddBrand(
                                report,
                                isBoycott,
                                companyOriginInput.trim().ifEmpty {
                                    if (isBoycott) "Çok Uluslu Şirket - Çok Uluslu" else "Bağımsız Üretici - Türkiye"
                                }
                            )
                        },
                        enabled = report.durumEtiketi != ReportStatus.APPROVED,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_approve_and_add_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = extraColors.localAccent,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (report.durumEtiketi == ReportStatus.APPROVED) {
                                "Onaylandı ve Listeye Eklendi"
                            } else {
                                "Onayla ve Listeye Ekle"
                            }
                        )
                    }

                    OutlinedButton(
                        onClick = { onRejectOrDelete(report.id) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_reject_delete_button"),
                        border = BorderStroke(1.dp, extraColors.boycottAccent.copy(alpha = 0.6f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = extraColors.boycottAccent
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Reddet / Sil")
                    }

                    AnimatedVisibility(visible = report.durumEtiketi == ReportStatus.APPROVED) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onPublishNow,
                                enabled = !isPublishingToGithub,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("admin_publish_now_shortcut_button"),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                )
                            ) {
                                if (isPublishingToGithub) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("GitHub'a Yayınlanıyor...")
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.CloudUpload,
                                        contentDescription = null,
                                        modifier = Modifier.size(17.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Şimdi GitHub'a Yayınla")
                                }
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = githubPublishMessage != null) {
                    val isOk = githubPublishSuccess != false
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small,
                        color = if (isOk) extraColors.localContainer else extraColors.boycottContainer,
                        border = BorderStroke(
                            1.dp,
                            if (isOk) extraColors.localAccent.copy(alpha = 0.35f)
                            else extraColors.boycottAccent.copy(alpha = 0.35f)
                        )
                    ) {
                        Text(
                            text = githubPublishMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isOk) extraColors.onLocalContainer else extraColors.onBoycottContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Kapat")
            }
        }
    )

    // Barcode Conflict Warning Confirmation Dialog
    if (pendingConflictApproval != null) {
        AlertDialog(
            onDismissRequest = onDismissConflictApproval,
            modifier = Modifier.testTag("admin_barcode_conflict_dialog"),
            icon = {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = extraColors.warningAccent
                )
            },
            title = {
                Text(
                    text = "Barkod Çakışma Uyarısı",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Girilen barkodlardan bazıları veritabanında zaten kayıtlı:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    pendingConflictApproval.conflicts.forEach { conflict ->
                        val brand = conflict.existingBrand
                        val statusText = if (brand.isBoycott) "Boykot Listesinde" else "Yerli & Bağımsız"
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = extraColors.warningContainer,
                            border = BorderStroke(1.dp, extraColors.warningAccent.copy(alpha = 0.4f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(8.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = conflict.barcode,
                                    fontFamily = JetBrainsMonoFamily,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = extraColors.warningAccent
                                )
                                Text(
                                    text = "Mevcut Marka: ${brand.markaAdi} (${brand.kategori} • $statusText)",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                    Text(
                        text = "Yine de onaylayıp yeni kayıt olarak eklemek istiyor musunuz?",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = onConfirmConflictApproval,
                    modifier = Modifier.testTag("admin_conflict_confirm_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = extraColors.localAccent,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Text("Yine de Onayla ve Ekle")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismissConflictApproval,
                    modifier = Modifier.testTag("admin_conflict_cancel_button")
                ) {
                    Text("İptal")
                }
            }
        )
    }
}
