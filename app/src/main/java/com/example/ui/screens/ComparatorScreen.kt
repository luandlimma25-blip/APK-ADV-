package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.crypto.CertificateExtractor
import com.example.core.model.ApkAnalysisResult
import com.example.core.model.CertificateInfo
import com.example.core.model.ComparisonResult
import com.example.core.model.ComparisonVerdict
import com.example.core.model.InstalledAppInfo
import com.example.ui.ComparatorSlotSelection
import com.example.ui.components.ApkAdvTopBar
import com.example.ui.components.EmptyStateView
import com.example.ui.components.FingerprintRow

@Composable
fun ComparatorScreen(
    installedApps: List<InstalledAppInfo>,
    analyzedApks: List<ApkAnalysisResult>,
    slotA: ComparatorSlotSelection?,
    slotB: ComparatorSlotSelection?,
    comparisonResult: ComparisonResult?,
    onSelectSlotA: (String, CertificateInfo?) -> Unit,
    onSelectSlotB: (String, CertificateInfo?) -> Unit,
    onRunComparison: () -> Unit,
    onCopied: (String) -> Unit,
    onBack: () -> Unit,
) {
    val sources = remember(installedApps, analyzedApks) {
        buildList {
            installedApps.forEach { app ->
                add("[App] ${app.appName}" to app.certificates.firstOrNull())
            }
            analyzedApks.forEach { apk ->
                add("[APK] ${apk.displayName}" to apk.certificates.firstOrNull())
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("comparator_screen"),
    ) {
        ApkAdvTopBar(
            title = "Comparador de Assinaturas",
            subtitle = "Comparação estrita por SHA-256 e DER",
            onBack = onBack,
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Text(
                        text = "Dois certificados NUNCA são considerados iguais apenas pelo mesmo CN, titular ou emissor. A identidade exige correspondência exata do SHA-256 e bytes DER.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            item {
                ComparatorSlotPicker(
                    title = "Origem A (Ex.: App instalado ou APK original)",
                    current = slotA,
                    sources = sources,
                    tag = "comparator_slot_a",
                    onSelect = onSelectSlotA,
                )
            }

            item {
                ComparatorSlotPicker(
                    title = "Origem B (Ex.: APK modificado ou chave)",
                    current = slotB,
                    sources = sources,
                    tag = "comparator_slot_b",
                    onSelect = onSelectSlotB,
                )
            }

            item {
                Button(
                    onClick = onRunComparison,
                    enabled = slotA != null && slotB != null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("comparator_run_button"),
                ) {
                    Icon(Icons.Default.CompareArrows, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Comparar Certificados")
                }
            }

            if (comparisonResult == null) {
                item {
                    EmptyStateView(
                        icon = Icons.Default.CompareArrows,
                        title = "Selecione duas origens",
                        description = "Compare um aplicativo instalado com um APK importado para verificar se o Android permitirá atualização direta.",
                    )
                }
            } else {
                item {
                    val accent = when (comparisonResult.verdict) {
                        ComparisonVerdict.MATCH -> MaterialTheme.colorScheme.secondary
                        ComparisonVerdict.DIFFERENT -> MaterialTheme.colorScheme.error
                        ComparisonVerdict.UNVERIFIABLE -> MaterialTheme.colorScheme.tertiary
                    }
                    val icon = when (comparisonResult.verdict) {
                        ComparisonVerdict.MATCH -> Icons.Default.CheckCircle
                        ComparisonVerdict.DIFFERENT -> Icons.Default.Cancel
                        ComparisonVerdict.UNVERIFIABLE -> Icons.Default.HelpOutline
                    }

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("comparator_result_card"),
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.5.dp, accent.copy(alpha = 0.7f)),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(30.dp))
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "IDENTIDADE DE ASSINATURA",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = comparisonResult.verdict.label,
                                        style = MaterialTheme.typography.headlineSmall,
                                        color = accent,
                                    )
                                }
                            }
                            Text(
                                text = comparisonResult.explanation,
                                style = MaterialTheme.typography.bodySmall,
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            Text("SHA-256 — ${comparisonResult.sourceALabel}", style = MaterialTheme.typography.labelLarge)
                            FingerprintRow(
                                label = "ORIGEM A",
                                value = comparisonResult.certA?.sha256 ?: "Sem certificado disponível",
                                onCopied = onCopied,
                            )

                            Text("SHA-256 — ${comparisonResult.sourceBLabel}", style = MaterialTheme.typography.labelLarge)
                            FingerprintRow(
                                label = "ORIGEM B",
                                value = comparisonResult.certB?.sha256 ?: "Sem certificado disponível",
                                onCopied = onCopied,
                            )

                            if (comparisonResult.certA != null && comparisonResult.certB != null) {
                                val normA = CertificateExtractor.normalizeFingerprint(comparisonResult.certA.sha256)
                                val normB = CertificateExtractor.normalizeFingerprint(comparisonResult.certB.sha256)
                                if (normA != normB) {
                                    Text(
                                        text = "Titular A: ${comparisonResult.certA.subjectCommonName} · Titular B: ${comparisonResult.certB.subjectCommonName}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ComparatorSlotPicker(
    title: String,
    current: ComparatorSlotSelection?,
    sources: List<Pair<String, CertificateInfo?>>,
    tag: String,
    onSelect: (String, CertificateInfo?) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.labelLarge)
            OutlinedButton(
                onClick = { expanded = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(tag),
            ) {
                Text(
                    text = current?.label ?: "Escolher origem...",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                if (sources.isEmpty()) {
                    DropdownMenuItem(
                        text = { Text("Nenhum app ou APK disponível") },
                        onClick = { expanded = false },
                    )
                } else {
                    sources.forEach { (label, cert) ->
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        cert?.sha256?.take(20)?.plus("…") ?: "Sem certificado",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            },
                            onClick = {
                                onSelect(label, cert)
                                expanded = false
                            },
                        )
                    }
                }
            }
            current?.certificate?.let {
                Text(
                    text = "SHA-256: ${it.sha256.take(26)}…",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}
