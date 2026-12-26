package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Troubleshoot
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.crypto.ApkSignerEngine
import com.example.core.model.ApkAnalysisResult
import com.example.ui.components.ApkAdvTopBar
import com.example.ui.components.CertificateDetailCard
import com.example.ui.components.EmptyStateView
import com.example.ui.components.InfoKeyValue
import com.example.ui.components.SchemeBadgesRow

@Composable
fun ApkAnalyzerScreen(
    analyzedApks: List<ApkAnalysisResult>,
    activeApk: ApkAnalysisResult?,
    isAnalyzing: Boolean,
    onImportApks: (List<android.net.Uri>, android.net.Uri?) -> Unit,
    onAttachIdsig: (ApkAnalysisResult, android.net.Uri) -> Unit,
    onSelectApk: (ApkAnalysisResult) -> Unit,
    onSendToSigner: (ApkAnalysisResult) -> Unit,
    onSendAllToSigner: (List<ApkAnalysisResult>) -> Unit,
    onSendToComparator: (ApkAnalysisResult) -> Unit,
    onCopied: (String) -> Unit,
    onBack: () -> Unit,
) {
    val multiApkLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) onImportApks(uris, null)
    }

    val idsigLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { idsigUri ->
        if (idsigUri != null && activeApk != null) {
            onAttachIdsig(activeApk, idsigUri)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("apk_analyzer_screen"),
    ) {
        ApkAdvTopBar(
            title = "Analisador de APK",
            subtitle = "Inspeção estrutural e esquemas v1–v4",
            onBack = onBack,
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Import buttons
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "Importar via Storage Access Framework",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = "Selecione um APK completo ou múltiplos splits (base.apk, split_config.*). O arquivo original nunca é alterado — a análise ocorre em uma cópia temporária.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = {
                                    multiApkLauncher.launch(arrayOf("*/*"))
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("analyzer_import_apk_button"),
                            ) {
                                Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Selecionar APK(s)")
                            }
                            if (activeApk != null) {
                                OutlinedButton(
                                    onClick = { idsigLauncher.launch(arrayOf("*/*")) },
                                    modifier = Modifier.testTag("analyzer_import_idsig_button"),
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(".idsig (v4)")
                                }
                            }
                        }
                    }
                }
            }

            if (isAnalyzing) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("Analisando estrutura ZIP, manifesto e apksig...")
                    }
                }
            }

            if (analyzedApks.size > 1) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Arquivos analisados (${analyzedApks.size})",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                text = "Assinar lote",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .clickable { onSendAllToSigner(analyzedApks) }
                                    .padding(8.dp),
                            )
                        }
                        analyzedApks.forEach { item ->
                            FilterChip(
                                selected = activeApk?.localPath == item.localPath,
                                onClick = { onSelectApk(item) },
                                label = {
                                    Text(
                                        text = "${item.displayName} (${item.splitRole.label})",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }

            if (activeApk == null && !isAnalyzing) {
                item {
                    EmptyStateView(
                        icon = Icons.Default.Troubleshoot,
                        title = "Nenhum APK analisado",
                        description = "Toque em \"Selecionar APK(s)\" acima para inspecionar pacote, versão, ABIs, integridade ZIP, esquemas v1–v4 e certificados.",
                    )
                }
            }

            activeApk?.let { result ->
                // Status summary banner
                item {
                    val statusColor = when {
                        result.isCorrupted -> MaterialTheme.colorScheme.error
                        result.isCryptographicallyVerified -> MaterialTheme.colorScheme.secondary
                        else -> MaterialTheme.colorScheme.tertiary
                    }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        color = statusColor.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.5f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = when {
                                    result.isCorrupted -> Icons.Default.Error
                                    result.isCryptographicallyVerified -> Icons.Default.CheckCircle
                                    else -> Icons.Default.Warning
                                },
                                contentDescription = null,
                                tint = statusColor,
                                modifier = Modifier.size(28.dp),
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = when {
                                        result.isCorrupted -> "Arquivo corrompido / inválido"
                                        result.isCryptographicallyVerified -> "Assinatura criptográfica verificada"
                                        else -> "APK sem assinatura válida"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = statusColor,
                                )
                                Text(
                                    text = "${result.displayName} · ${ApkSignerEngine.formatBytes(result.fileSizeBytes)} · ${result.splitRole.label}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }

                // Details card
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text("Metadados & Estrutura", style = MaterialTheme.typography.titleMedium)
                            SchemeBadgesRow(schemes = result.schemes)
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            InfoKeyValue("Nome do pacote", result.packageName ?: "Não identificado", mono = true)
                            InfoKeyValue("Nome do app", result.appLabel ?: "N/D")
                            InfoKeyValue(
                                "Versão",
                                if (result.versionName != null) "${result.versionName} (${result.versionCode ?: "N/D"})" else "N/D",
                            )
                            InfoKeyValue("SDK Mínimo / Alvo", "API ${result.minSdk ?: "N/D"} / API ${result.targetSdk ?: "N/D"}")
                            InfoKeyValue("Arquiteturas (ABI)", result.abis.joinToString(", ").ifBlank { "Nenhuma biblioteca nativa (lib/)" })
                            InfoKeyValue(
                                "Integridade ZIP",
                                "${result.entryCount} entradas · ${result.dexCount} DEX · Manifest: ${if (result.hasAndroidManifest) "Sim" else "Não"} · resources.arsc: ${if (result.hasResourcesArsc) "Sim" else "Não"}",
                            )
                            InfoKeyValue("Compatível com PackageManager", if (result.isAndroidParseable) "Sim" else "Não / Split parcial")
                        }
                    }
                }

                // Compatibility notes / warnings / errors
                if (result.compatibilityNotes.isNotEmpty() || result.verificationErrors.isNotEmpty() || result.verificationWarnings.isNotEmpty()) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text("Compatibilidade e Diagnóstico", style = MaterialTheme.typography.titleSmall)
                                result.compatibilityNotes.forEach { note ->
                                    Text("• $note", style = MaterialTheme.typography.bodySmall)
                                }
                                result.verificationWarnings.forEach { warn ->
                                    Text(
                                        "Aviso: $warn",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.tertiary,
                                    )
                                }
                                result.verificationErrors.forEach { err ->
                                    Text(
                                        "Erro: $err",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    }
                }

                // Actions
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { onSendToSigner(result) },
                            enabled = !result.isCorrupted && result.hasAndroidManifest,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("analyzer_send_to_signer_button"),
                        ) {
                            Icon(Icons.Default.Draw, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Assinar APK")
                        }
                        OutlinedButton(
                            onClick = { onSendToComparator(result) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("analyzer_send_to_comparator_button"),
                        ) {
                            Icon(Icons.Default.CompareArrows, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Comparar")
                        }
                    }
                }

                // Extracted Certificates
                itemsIndexed(result.certificates) { idx, cert ->
                    CertificateDetailCard(
                        certificate = cert,
                        title = if (result.certificates.size > 1) "Certificado #${idx + 1}" else "Certificado Extraído do APK",
                        onCopied = onCopied,
                    )
                }
            }
        }
    }
}
