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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.crypto.ApkSignerEngine
import com.example.core.model.InstalledAppInfo
import com.example.ui.components.ApkAdvTopBar
import com.example.ui.components.AppIconImage
import com.example.ui.components.CertificateDetailCard
import com.example.ui.components.EmptyStateView
import com.example.ui.components.InfoKeyValue
import com.example.ui.components.SchemeBadgesRow
import com.example.ui.components.formatDatePt

@Composable
fun CertificateDetailScreen(
    app: InstalledAppInfo?,
    isLoading: Boolean,
    onBack: () -> Unit,
    onUseAsModeAReference: (InstalledAppInfo) -> Unit,
    onSendToComparator: (InstalledAppInfo) -> Unit,
    onCopied: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("certificate_detail_screen"),
    ) {
        ApkAdvTopBar(
            title = app?.appName ?: "Análise do Aplicativo",
            subtitle = app?.packageName,
            onBack = onBack,
        )

        if (isLoading) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                CircularProgressIndicator()
                Spacer(modifier = Modifier.height(12.dp))
                Text("Extraindo certificados e verificando esquemas v1–v4...")
            }
        } else if (app == null) {
            EmptyStateView(
                icon = Icons.Default.VerifiedUser,
                title = "Aplicativo indisponível",
                description = "Não foi possível ler os detalhes deste pacote com as permissões atuais.",
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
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
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                AppIconImage(
                                    drawable = app.icon,
                                    contentDescription = "Ícone de ${app.appName}",
                                    size = 56.dp,
                                )
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(text = app.appName, style = MaterialTheme.typography.titleLarge)
                                    Text(
                                        text = app.packageName,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    Text(
                                        text = "v${app.versionName} (código ${app.versionCode})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            Text(
                                text = "Esquemas de assinatura detectados",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            SchemeBadgesRow(schemes = app.schemes)

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            InfoKeyValue("Data de instalação", formatDatePt(app.firstInstallTimeMillis))
                            InfoKeyValue("Última atualização", formatDatePt(app.lastUpdateTimeMillis))
                            InfoKeyValue("SDK Mínimo / Alvo", "API ${app.minSdk} / API ${app.targetSdk}")
                            InfoKeyValue(
                                "Arquiteturas (ABI)",
                                app.detectedAbis.joinToString(", ").ifBlank { "Não identificável / Universal" },
                            )
                            InfoKeyValue("Tamanho do base.apk", ApkSignerEngine.formatBytes(app.apkSizeBytes))
                            InfoKeyValue("Diretório de origem", app.sourceDir, mono = true)
                            if (app.splitSourceDirs.isNotEmpty()) {
                                InfoKeyValue(
                                    "APKs divididos (${app.splitSourceDirs.size})",
                                    app.splitSourceDirs.joinToString("\n") { it.substringAfterLast('/') },
                                    mono = true,
                                )
                            }
                        }
                    }
                }

                // Quick actions
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = { onUseAsModeAReference(app) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("cert_use_as_reference_button"),
                        ) {
                            Icon(Icons.Default.Draw, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Referência Modo A")
                        }
                        OutlinedButton(
                            onClick = { onSendToComparator(app) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("cert_send_to_comparator_button"),
                        ) {
                            Icon(Icons.Default.CompareArrows, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Comparar")
                        }
                    }
                }

                if (app.certificates.isEmpty()) {
                    item {
                        EmptyStateView(
                            icon = Icons.Default.VerifiedUser,
                            title = "Certificado não acessível",
                            description = "O sistema não expôs certificados X.509 para este pacote.",
                        )
                    }
                } else {
                    itemsIndexed(app.certificates) { idx, cert ->
                        CertificateDetailCard(
                            certificate = cert,
                            title = if (app.certificates.size > 1) {
                                "Certificado Público #${idx + 1}"
                            } else {
                                "Certificado Digital Público"
                            },
                            onCopied = onCopied,
                        )
                    }
                }
            }
        }
    }
}
