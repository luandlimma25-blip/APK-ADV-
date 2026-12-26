package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Troubleshoot
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.model.DiagnosticReport
import com.example.core.model.ThemePreference
import com.example.data.local.UserSettings
import com.example.ui.components.ApkAdvTopBar
import com.example.ui.components.StatusIcon

@Composable
fun DiagnosticsScreen(
    report: DiagnosticReport?,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("diagnostics_screen"),
    ) {
        ApkAdvTopBar(
            title = "Diagnóstico Técnico",
            subtitle = "Estado real dos componentes internos",
            onBack = onBack,
            actions = {
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier.testTag("diagnostics_refresh_button"),
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.cd_refresh))
                }
            },
        )

        if (report == null || isRefreshing) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                CircularProgressIndicator()
                Spacer(modifier = Modifier.height(12.dp))
                Text("Executando verificações reais do sistema...")
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(report.checks, key = { it.id }) { check ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            StatusIcon(
                                status = check.status,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(22.dp),
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = check.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = check.value,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = check.detail,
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

@Composable
fun SettingsScreen(
    settings: UserSettings,
    onSetTheme: (ThemePreference) -> Unit,
    onSetDefaultSchemes: (Boolean, Boolean, Boolean, Boolean) -> Unit,
    onSetAutoCleanTemp: (Boolean) -> Unit,
    onSetShowSystemApps: (Boolean) -> Unit,
    onCleanupTempNow: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onBack: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("settings_screen"),
    ) {
        ApkAdvTopBar(
            title = "Configurações",
            subtitle = "Aparência, padrões e segurança local",
            onBack = onBack,
        )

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
                        Text("Tema do aplicativo", style = MaterialTheme.typography.titleMedium)
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            ThemePreference.entries.forEachIndexed { idx, pref ->
                                SegmentedButton(
                                    selected = settings.theme == pref,
                                    onClick = { onSetTheme(pref) },
                                    shape = SegmentedButtonDefaults.itemShape(idx, ThemePreference.entries.size),
                                    modifier = Modifier.testTag("theme_option_${pref.name.lowercase()}"),
                                ) {
                                    Text(pref.label)
                                }
                            }
                        }
                    }
                }
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("Esquemas padrão de assinatura", style = MaterialTheme.typography.titleMedium)
                        SettingSwitchRow("Esquema v1 (JAR)", "Compatibilidade legada", settings.defaultV1) {
                            onSetDefaultSchemes(it, settings.defaultV2, settings.defaultV3, settings.defaultV4)
                        }
                        SettingSwitchRow("Esquema v2", "Android 7+", settings.defaultV2) {
                            onSetDefaultSchemes(settings.defaultV1, it, settings.defaultV3, settings.defaultV4 && (it || settings.defaultV3))
                        }
                        SettingSwitchRow("Esquema v3", "Android 9+ com rotação", settings.defaultV3) {
                            onSetDefaultSchemes(settings.defaultV1, settings.defaultV2, it, settings.defaultV4 && (settings.defaultV2 || it))
                        }
                        SettingSwitchRow("Esquema v4 (.idsig)", "Gera arquivo complementar", settings.defaultV4) {
                            onSetDefaultSchemes(settings.defaultV1, settings.defaultV2 || it, settings.defaultV3, it)
                        }
                    }
                }
            }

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
                        Text("Privacidade & Manutenção", style = MaterialTheme.typography.titleMedium)
                        SettingSwitchRow(
                            "Incluir apps de sistema por padrão",
                            "Amplia a lista no módulo de apps instalados",
                            settings.showSystemApps,
                            onSetShowSystemApps,
                        )
                        SettingSwitchRow(
                            "Limpeza automática pós-assinatura",
                            "Remove cópias temporárias desnecessárias",
                            settings.autoCleanTempFiles,
                            onSetAutoCleanTemp,
                        )
                        OutlinedButton(
                            onClick = onCleanupTempNow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_clean_cache_button"),
                        ) {
                            Icon(Icons.Default.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Limpar arquivos temporários agora")
                        }
                        OutlinedButton(
                            onClick = onOpenDiagnostics,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_open_diagnostics_button"),
                        ) {
                            Icon(Icons.Default.MonitorHeart, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Abrir Diagnóstico Técnico")
                        }
                    }
                }
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(Icons.Default.Security, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Processamento 100% Local", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "O APK ADV não envia APKs, chaves privadas, certificados ou senhas para servidores externos. Nenhuma senha é persistida em texto puro e o backup automático em nuvem está desativado.",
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

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun ToolsHubScreen(
    historyCount: Int,
    processedCount: Int,
    keystoreCount: Int,
    onOpenAnalyzer: () -> Unit,
    onOpenComparator: () -> Unit,
    onOpenKeystores: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenProcessedFiles: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val entries = listOf(
        Triple("Analisador de APK / Splits", "Estrutura ZIP, manifesto e esquemas v1–v4", Icons.Default.Troubleshoot) to onOpenAnalyzer,
        Triple("Comparador de Assinaturas", "Comparação lado a lado por SHA-256 e DER", Icons.Default.CompareArrows) to onOpenComparator,
        Triple("Gerenciador de Certificados", "$keystoreCount keystore(s) cadastrados (PKCS12/JKS)", Icons.Default.Key) to onOpenKeystores,
        Triple("Arquivos Processados", "$processedCount APK(s) assinados prontos para exportar", Icons.Default.FolderCopy) to onOpenProcessedFiles,
        Triple("Histórico de Operações", "$historyCount evento(s) registrados localmente", Icons.Default.History) to onOpenHistory,
        Triple("Diagnóstico Técnico", "Estado real do apksig, BouncyCastle e APIs", Icons.Default.MonitorHeart) to onOpenDiagnostics,
        Triple("Configurações", "Tema, esquemas padrão e limpeza de cache", Icons.Default.Settings) to onOpenSettings,
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("tools_hub_screen"),
    ) {
        ApkAdvTopBar(
            title = "Ferramentas",
            subtitle = "Inspeção, chaves, auditoria e sistema",
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(entries) { (meta, action) ->
                val (title, subtitle, icon) = meta
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = action),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(icon, contentDescription = title, tint = MaterialTheme.colorScheme.primary)
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(title, style = MaterialTheme.typography.titleMedium)
                            Text(
                                subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            Icons.Outlined.ChevronRight,
                            contentDescription = "Abrir $title",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
