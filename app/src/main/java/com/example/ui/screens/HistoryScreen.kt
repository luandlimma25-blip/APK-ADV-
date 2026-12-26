package com.example.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.model.OperationType
import com.example.data.local.OperationRecordEntity
import com.example.ui.components.ApkAdvTopBar
import com.example.ui.components.EmptyStateView
import com.example.ui.components.InfoKeyValue
import com.example.ui.components.formatDatePt

@Composable
fun HistoryScreen(
    records: List<OperationRecordEntity>,
    onDeleteItem: (Long) -> Unit,
    onClearAll: () -> Unit,
    onBack: () -> Unit,
) {
    var confirmClear by remember { mutableStateOf(false) }
    var selectedRecord by remember { mutableStateOf<OperationRecordEntity?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("history_screen"),
    ) {
        ApkAdvTopBar(
            title = "Histórico de Operações",
            subtitle = "${records.size} registros locais",
            onBack = onBack,
            actions = {
                if (records.isNotEmpty()) {
                    IconButton(
                        onClick = { confirmClear = true },
                        modifier = Modifier.testTag("history_clear_all_button"),
                    ) {
                        Icon(
                            Icons.Default.DeleteSweep,
                            contentDescription = "Limpar histórico",
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            },
        )

        if (records.isEmpty()) {
            EmptyStateView(
                icon = Icons.Default.History,
                title = "Histórico vazio",
                description = "Todas as análises, assinaturas, verificações e comparações realizadas ficam registradas localmente aqui.",
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(records, key = { it.id }) { rec ->
                    val typeLabel = runCatching { OperationType.valueOf(rec.operationType).label }
                        .getOrDefault(rec.operationType)
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedRecord = rec },
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = if (rec.success) Icons.Default.CheckCircle else Icons.Default.Error,
                                contentDescription = if (rec.success) "Sucesso" else "Falha",
                                tint = if (rec.success) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(22.dp),
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(rec.fileName, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "$typeLabel · ${formatDatePt(rec.timestampMillis)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    rec.errorMessage ?: rec.technicalSummary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (rec.success) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                                )
                            }
                            IconButton(onClick = { onDeleteItem(rec.id) }) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = stringResource(R.string.cd_delete),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    selectedRecord?.let { rec ->
        val typeLabel = runCatching { OperationType.valueOf(rec.operationType).label }
            .getOrDefault(rec.operationType)
        AlertDialog(
            onDismissRequest = { selectedRecord = null },
            title = { Text(typeLabel) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    InfoKeyValue("Data e horário", formatDatePt(rec.timestampMillis))
                    InfoKeyValue("Arquivo", rec.fileName)
                    InfoKeyValue("Pacote", rec.packageName, mono = true)
                    InfoKeyValue("Esquemas / Algoritmo", rec.schemesSummary)
                    rec.certSha256?.let { InfoKeyValue("Certificado SHA-256", it, mono = true) }
                    InfoKeyValue("Resultado", if (rec.success) "Sucesso" else "Falha")
                    rec.errorMessage?.let { InfoKeyValue("Erro encontrado", it) }
                    InfoKeyValue("Resumo", rec.technicalSummary)
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedRecord = null }) { Text("Fechar") }
            },
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Limpar todo o histórico?") },
            text = { Text("Esta ação removerá permanentemente todos os registros de operações do banco local.") },
            confirmButton = {
                Button(
                    onClick = {
                        onClearAll()
                        confirmClear = false
                    },
                ) { Text("Limpar") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("Cancelar") }
            },
        )
    }
}
