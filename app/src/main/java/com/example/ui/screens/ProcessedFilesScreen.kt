package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.crypto.ApkSignerEngine
import com.example.core.export.ApkExportHelper
import com.example.data.local.ProcessedFileEntity
import com.example.ui.components.ApkAdvTopBar
import com.example.ui.components.EmptyStateView
import com.example.ui.components.formatDatePt
import java.io.File

@Composable
fun ProcessedFilesScreen(
    files: List<ProcessedFileEntity>,
    onDeleteFile: (ProcessedFileEntity) -> Unit,
    onExportLogged: (fileName: String, packageName: String, ok: Boolean, error: String?) -> Unit,
    onMessage: (String) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    var pendingExport by remember { mutableStateOf<Triple<File, String, String>?>(null) }
    var deleteCandidate by remember { mutableStateOf<ProcessedFileEntity?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*"),
    ) { destUri ->
        val src = pendingExport
        if (destUri != null && src != null) {
            ApkExportHelper.exportFileToUri(context, src.first, destUri)
                .onSuccess { bytes ->
                    onExportLogged(src.first.name, src.second, true, null)
                    onMessage("${src.third} exportado: ${ApkSignerEngine.formatBytes(bytes)}")
                }
                .onFailure { err ->
                    onExportLogged(src.first.name, src.second, false, err.message)
                    onMessage("Falha na exportação: ${err.message}")
                }
        }
        pendingExport = null
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("processed_files_screen"),
    ) {
        ApkAdvTopBar(
            title = "Arquivos Processados",
            subtitle = "${files.size} APK(s) assinados localmente",
            onBack = onBack,
        )

        if (files.isEmpty()) {
            EmptyStateView(
                icon = Icons.Default.FolderCopy,
                title = "Nenhum APK gerado ainda",
                description = "Os APKs assinados e aprovados na verificação pós-assinatura aparecerão aqui para exportação, compartilhamento ou instalação.",
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(files, key = { it.id }) { entity ->
                    val exists = remember(entity.localPath) { File(entity.localPath).exists() }
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.VerifiedUser,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(22.dp),
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(entity.displayName, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "${entity.packageName} · v${entity.versionName} (${entity.versionCode})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(onClick = { deleteCandidate = entity }) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = stringResource(R.string.cd_delete),
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                            Text(
                                "${ApkSignerEngine.formatBytes(entity.fileSizeBytes)} · ${entity.schemesSummary} · ${entity.signingMode} · ${formatDatePt(entity.createdAtMillis)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                "SHA-256: ${entity.certSha256.take(26)}…",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            if (exists) {
                                val idsigFile = remember(entity.idsigLocalPath) {
                                    entity.idsigLocalPath?.let { File(it) }?.takeIf { it.exists() }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = {
                                            pendingExport = Triple(File(entity.localPath), entity.packageName, "APK")
                                            exportLauncher.launch(entity.displayName)
                                        },
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Icon(Icons.Default.SaveAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Exportar")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            ApkExportHelper.shareApkFile(context, File(entity.localPath))
                                                .onFailure { onMessage(it.message ?: "Erro ao compartilhar.") }
                                        },
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Enviar")
                                    }
                                }
                                if (idsigFile != null) {
                                    OutlinedButton(
                                        onClick = {
                                            pendingExport = Triple(idsigFile, entity.packageName, ".idsig")
                                            exportLauncher.launch(idsigFile.name)
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Icon(Icons.Default.SaveAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Exportar assinatura v4 (.idsig)")
                                    }
                                }
                                OutlinedButton(
                                    onClick = {
                                        ApkExportHelper.openAndroidInstaller(context, File(entity.localPath))
                                            .onFailure { onMessage(it.message ?: "Erro ao abrir instalador.") }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Icon(Icons.Default.InstallMobile, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Abrir instalador Android")
                                }
                            } else {
                                Text(
                                    "Arquivo físico não encontrado no armazenamento interno.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    deleteCandidate?.let { entity ->
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            title = { Text("Excluir arquivo processado?") },
            text = { Text("Remover \"${entity.displayName}\" do armazenamento local do APK ADV?") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteFile(entity)
                        deleteCandidate = null
                    },
                ) { Text("Excluir") }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidate = null }) { Text("Cancelar") }
            },
        )
    }
}
