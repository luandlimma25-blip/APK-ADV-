package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Troubleshoot
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.model.DiagnosticReport
import com.example.core.model.DiagnosticStatus
import com.example.core.model.OperationType
import com.example.data.local.OperationRecordEntity
import com.example.ui.components.EmptyStateView
import com.example.ui.components.SectionHeader
import com.example.ui.components.formatDatePt

private data class QuickModuleItem(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val tag: String,
    val onClick: () -> Unit,
)

@Composable
fun DashboardScreen(
    installedAppsCount: Int,
    analyzedCount: Int,
    signedCount: Int,
    recentHistory: List<OperationRecordEntity>,
    diagnostics: DiagnosticReport?,
    onOpenInstalledApps: () -> Unit,
    onOpenAnalyzer: () -> Unit,
    onOpenKeystores: () -> Unit,
    onOpenSigner: () -> Unit,
    onOpenComparator: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenProcessedFiles: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDiagnostics: () -> Unit,
) {
    val modules = listOf(
        QuickModuleItem("Apps Instalados", "$installedAppsCount visíveis", Icons.Default.Apps, "module_apps", onOpenInstalledApps),
        QuickModuleItem("Analisador APK", "v1 · v2 · v3 · v4", Icons.Default.Troubleshoot, "module_analyzer", onOpenAnalyzer),
        QuickModuleItem("Certificados", "JKS & PKCS12", Icons.Default.Key, "module_keystores", onOpenKeystores),
        QuickModuleItem("Assinatura APK", "Modo A e B", Icons.Default.Draw, "module_signer", onOpenSigner),
        QuickModuleItem("Comparador", "SHA-256 lado a lado", Icons.Default.CompareArrows, "module_comparator", onOpenComparator),
        QuickModuleItem("Histórico", "${recentHistory.size} registros", Icons.Default.History, "module_history", onOpenHistory),
        QuickModuleItem("Processados", "$signedCount assinados", Icons.Default.FolderCopy, "module_processed", onOpenProcessedFiles),
        QuickModuleItem("Configurações", "Tema & segurança", Icons.Default.Settings, "module_settings", onOpenSettings),
    )

    val coreOkCount = diagnostics?.checks?.count { it.status == DiagnosticStatus.OK } ?: 0
    val coreTotal = diagnostics?.checks?.size ?: 0
    val hasCriticalError = diagnostics?.checks?.any { it.status == DiagnosticStatus.ERROR } == true

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("dashboard_screen"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Header row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.Security,
                        contentDescription = stringResource(R.string.cd_app_logo),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "Android APK Signature Manager",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = onOpenDiagnostics,
                    modifier = Modifier.testTag("dashboard_diagnostics_button"),
                ) {
                    Icon(
                        imageVector = Icons.Default.MonitorHeart,
                        contentDescription = stringResource(R.string.cd_diagnostics),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("dashboard_settings_button"),
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = stringResource(R.string.cd_settings),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Hero Banner Card with real engine stats
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF090D14)),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Image(
                        painter = painterResource(id = R.drawable.hero_banner_crypto),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .matchParentSize(),
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        Color(0xF0090D14),
                                        Color(0xC0090D14),
                                        Color(0x50090D14),
                                    ),
                                ),
                            ),
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = (if (hasCriticalError) Color(0xFFF87171) else Color(0xFF34D399)).copy(alpha = 0.16f),
                            border = BorderStroke(
                                1.dp,
                                (if (hasCriticalError) Color(0xFFF87171) else Color(0xFF34D399)).copy(alpha = 0.5f),
                            ),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(if (hasCriticalError) Color(0xFFF87171) else Color(0xFF34D399)),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (coreTotal > 0) {
                                        "MOTOR LOCAL · $coreOkCount/$coreTotal OK"
                                    } else {
                                        "PROCESSAMENTO 100% LOCAL"
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (hasCriticalError) Color(0xFFFECACA) else Color(0xFF99F6D2),
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            HeroMetric(value = installedAppsCount.toString(), label = "Apps\nidentificados")
                            HeroMetric(value = analyzedCount.toString(), label = "APKs\nanalisados")
                            HeroMetric(value = signedCount.toString(), label = "Assinaturas\nrealizadas")
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Text(
                            text = "Nenhuma chave privada, senha ou arquivo APK sai deste dispositivo.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFB5C4D8),
                        )
                    }
                }
            }
        }

        // Real engine status strip (tappable -> Diagnostics)
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenDiagnostics)
                    .testTag("dashboard_engine_status_card"),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = if (hasCriticalError) Icons.Default.ErrorOutline else Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = if (hasCriticalError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Status dos componentes internos",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = if (diagnostics == null) {
                                "Verificando apksig, BouncyCastle e armazenamento…"
                            } else {
                                "apksig · BouncyCastle · PKCS12 · ${diagnostics.checks.firstOrNull { it.id == "storage" }?.value ?: ""}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(
                        imageVector = Icons.Outlined.ChevronRight,
                        contentDescription = "Abrir diagnóstico",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // 8 Modules Grid (2 columns)
        item {
            SectionHeader(
                title = "Módulos",
                subtitle = "Acesso direto às ferramentas reais de inspeção e assinatura",
            )
        }

        items(modules.chunked(2)) { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                pair.forEach { mod ->
                    ModuleCard(
                        item = mod,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
            }
        }

        // Recent Operations Feed
        item {
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                SectionHeader(
                    title = "Últimas operações",
                    subtitle = "Registros reais do banco local",
                    modifier = Modifier.weight(1f),
                )
                if (recentHistory.isNotEmpty()) {
                    Surface(
                        modifier = Modifier
                            .clickable(onClick = onOpenHistory)
                            .testTag("dashboard_see_all_history"),
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                    ) {
                        Text(
                            text = "Ver tudo",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        )
                    }
                }
            }
        }

        if (recentHistory.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    EmptyStateView(
                        icon = Icons.Default.History,
                        title = "Nenhuma operação ainda",
                        description = "Analise um app instalado, importe um APK ou gere um keystore para registrar eventos reais aqui.",
                    )
                }
            }
        } else {
            items(recentHistory.take(5), key = { it.id }) { rec ->
                OperationSummaryRow(record = rec, onClick = onOpenHistory)
            }
        }
    }
}

@Composable
private fun HeroMetric(value: String, label: String) {
    Column {
        Text(
            text = value,
            style = MaterialTheme.typography.displaySmall,
            color = Color.White,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFFB5C4D8),
        )
    }
}

@Composable
private fun ModuleCard(
    item: QuickModuleItem,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier
            .clickable(onClick = item.onClick)
            .testTag(item.tag),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = item.icon,
                    contentDescription = item.title,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = item.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun OperationSummaryRow(
    record: OperationRecordEntity,
    onClick: () -> Unit,
) {
    val typeLabel = runCatching { OperationType.valueOf(record.operationType).label }
        .getOrDefault(record.operationType)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (record.success) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                contentDescription = if (record.success) "Sucesso" else "Falha",
                tint = if (record.success) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                modifier = Modifier.size(22.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = record.fileName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "$typeLabel · ${formatDatePt(record.timestampMillis)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (record.schemesSummary.isNotBlank() && record.schemesSummary != "N/A") {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Text(
                        text = record.schemesSummary.take(14),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                    )
                }
            }
        }
    }
}
