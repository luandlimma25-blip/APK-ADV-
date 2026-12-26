package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.crypto.ApkSignerEngine
import com.example.core.export.ApkExportHelper
import com.example.core.model.ApkAnalysisResult
import com.example.core.model.InstalledAppInfo
import com.example.core.model.SigningBatchItemResult
import com.example.core.model.SigningMode
import com.example.data.local.SavedKeystoreEntity
import com.example.ui.SignWorkspaceState
import com.example.ui.components.ApkAdvTopBar
import com.example.ui.components.SchemeBadgesRow
import java.io.File

@Composable
fun SignApkScreen(
    state: SignWorkspaceState,
    savedKeystores: List<SavedKeystoreEntity>,
    installedApps: List<InstalledAppInfo>,
    analyzedApks: List<ApkAnalysisResult>,
    onImportApks: (List<android.net.Uri>) -> Unit,
    onSetMode: (SigningMode) -> Unit,
    onSetSchemes: (Boolean, Boolean, Boolean, Boolean) -> Unit,
    onSetExpectedReference: (String, String?) -> Unit,
    onSelectKeystore: (SavedKeystoreEntity) -> Unit,
    onUnlockKeystore: (String) -> Unit,
    onSelectAlias: (String) -> Unit,
    onOpenKeystoreManager: () -> Unit,
    onExecuteSign: (keystorePassword: String, keyPassword: String) -> Unit,
    onExportLogged: (fileName: String, packageName: String, ok: Boolean, error: String?) -> Unit,
    onMessage: (String) -> Unit,
    onBack: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    var keystorePassword by remember { mutableStateOf("") }
    var keyPassword by remember { mutableStateOf("") }
    var showStorePwd by remember { mutableStateOf(false) }
    var showKeyPwd by remember { mutableStateOf(false) }
    var refDropdownExpanded by remember { mutableStateOf(false) }
    var pendingExportFile by remember { mutableStateOf<Triple<File, String, String>?>(null) }

    val apkPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) onImportApks(uris)
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*"),
    ) { destUri ->
        val src = pendingExportFile
        if (destUri != null && src != null) {
            val res = ApkExportHelper.exportFileToUri(context, src.first, destUri)
            res.onSuccess { bytes ->
                onExportLogged(src.first.name, src.second, true, null)
                onMessage("${src.third} exportado (${ApkSignerEngine.formatBytes(bytes)}).")
            }.onFailure { err ->
                onExportLogged(src.first.name, src.second, false, err.message)
                onMessage("Erro ao exportar: ${err.message}")
            }
        }
        pendingExportFile = null
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("sign_apk_screen"),
    ) {
        ApkAdvTopBar(
            title = "Assinatura de APK",
            subtitle = "Android apksig · Verificação em 6 etapas",
            onBack = onBack,
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // STEP 1: Target APK(s)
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
                        Text("1. APK de Destino (ou Splits)", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "O processamento é feito em cópia temporária; o arquivo original permanece intacto.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedButton(
                            onClick = { apkPicker.launch(arrayOf("*/*")) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sign_import_apk_button"),
                        ) {
                            Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (state.importedApks.isEmpty()) "Selecionar APK / Splits" else "Trocar arquivo(s)")
                        }
                        if (state.isImporting) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(10.dp))
                                Text("Importando e analisando...", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        state.importedApks.forEach { apk ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(apk.displayName, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "${apk.packageName ?: "Pacote N/D"} · ${apk.splitRole.label} · ${ApkSignerEngine.formatBytes(apk.fileSizeBytes)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    SchemeBadgesRow(schemes = apk.schemes)
                                }
                            }
                        }
                    }
                }
            }

            // STEP 2: Mode A / Mode B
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
                        Text("2. Modo de Assinatura", style = MaterialTheme.typography.titleMedium)
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            SigningMode.entries.forEachIndexed { index, mode ->
                                SegmentedButton(
                                    selected = state.mode == mode,
                                    onClick = { onSetMode(mode) },
                                    shape = SegmentedButtonDefaults.itemShape(index, SigningMode.entries.size),
                                    modifier = Modifier.testTag("sign_mode_${mode.name.lowercase()}"),
                                ) {
                                    Text(mode.shortLabel, maxLines = 1)
                                }
                            }
                        }

                        if (state.mode == SigningMode.ORIGINAL_KEY) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)),
                            ) {
                                Text(
                                    text = "Modo A exige o keystore privado legítimo fornecido pelo desenvolvedor. O APK ADV valida se o SHA-256 da chave corresponde ao certificado esperado e bloqueia a assinatura se divergir. Não é possível recriar a assinatura original apenas copiando o certificado público.",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(10.dp),
                                )
                            }
                            Text(
                                text = "Certificado original de referência:",
                                style = MaterialTheme.typography.labelLarge,
                            )
                            if (state.expectedOriginalCertSha256 != null) {
                                Text(
                                    text = "${state.expectedReferenceLabel.orEmpty()}\nSHA-256: ${state.expectedOriginalCertSha256}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.secondary,
                                )
                            } else {
                                Text(
                                    text = "Nenhum selecionado. Escolha um app instalado abaixo ou use o Analisador/Apps:",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            val refSources = remember(installedApps, analyzedApks) {
                                buildList {
                                    installedApps.forEach { app ->
                                        app.certificates.firstOrNull()?.let { cert ->
                                            add("[App] ${app.appName}" to cert.sha256)
                                        }
                                    }
                                    analyzedApks.forEach { apk ->
                                        apk.certificates.firstOrNull()?.let { cert ->
                                            add("[APK] ${apk.displayName}" to cert.sha256)
                                        }
                                    }
                                }
                            }
                            OutlinedButton(
                                onClick = { refDropdownExpanded = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("sign_mode_a_ref_picker"),
                            ) {
                                Text(
                                    text = state.expectedReferenceLabel ?: "Selecionar app ou APK de referência...",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            DropdownMenu(
                                expanded = refDropdownExpanded,
                                onDismissRequest = { refDropdownExpanded = false },
                            ) {
                                if (refSources.isEmpty()) {
                                    DropdownMenuItem(
                                        text = { Text("Nenhum certificado de referência disponível") },
                                        onClick = { refDropdownExpanded = false },
                                    )
                                } else {
                                    refSources.forEach { (label, sha) ->
                                        DropdownMenuItem(
                                            text = {
                                                Column {
                                                    Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                    Text(
                                                        sha.take(24) + "…",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                }
                                            },
                                            onClick = {
                                                onSetExpectedReference(label, sha)
                                                refDropdownExpanded = false
                                            },
                                        )
                                    }
                                }
                            }
                        } else {
                            Text(
                                text = "Gera uma assinatura criptograficamente válida com sua própria chave ou keystore criado no APK ADV. Ideal para testes, distribuição própria e builds modificados autorizados.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // STEP 3: Keystore & Credentials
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("3. Keystore e Alias", style = MaterialTheme.typography.titleMedium)
                            OutlinedButton(
                                onClick = onOpenKeystoreManager,
                                modifier = Modifier.testTag("sign_manage_keystores_button"),
                            ) {
                                Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Gerenciar")
                            }
                        }

                        if (savedKeystores.isEmpty()) {
                            Text(
                                text = "Nenhum keystore cadastrado. Toque em \"Gerenciar\" para importar um arquivo PKCS12/JKS autorizado ou gerar uma nova chave local.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            savedKeystores.forEach { ks ->
                                val selected = state.selectedKeystore?.id == ks.id
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            keystorePassword = ""
                                            keyPassword = ""
                                            onSelectKeystore(ks)
                                        },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                    else MaterialTheme.colorScheme.surfaceContainerLow,
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                    ),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        RadioButton(
                                            selected = selected,
                                            onClick = {
                                                keystorePassword = ""
                                                keyPassword = ""
                                                onSelectKeystore(ks)
                                            },
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("${ks.displayName} (${ks.keystoreType})", style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                "Aliases: ${ks.aliasSummary}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (state.selectedKeystore != null) {
                            OutlinedTextField(
                                value = keystorePassword,
                                onValueChange = { keystorePassword = it },
                                label = { Text("Senha do keystore (não é salva)") },
                                singleLine = true,
                                visualTransformation = if (showStorePwd) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = {
                                    IconButton(onClick = { showStorePwd = !showStorePwd }) {
                                        Icon(
                                            if (showStorePwd) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            contentDescription = stringResource(R.string.cd_toggle_password),
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("sign_keystore_password_input"),
                                shape = RoundedCornerShape(12.dp),
                            )

                            OutlinedButton(
                                onClick = { onUnlockKeystore(keystorePassword) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("sign_unlock_keystore_button"),
                            ) {
                                Icon(Icons.Default.LockOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Carregar aliases do keystore")
                            }

                            state.unlockedKeystore?.let { unlocked ->
                                Text("Selecione o alias (chave privada):", style = MaterialTheme.typography.labelLarge)
                                unlocked.privateKeyEntries.forEach { entry ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onSelectAlias(entry.alias) }
                                            .padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        RadioButton(
                                            selected = state.selectedAlias == entry.alias,
                                            onClick = { onSelectAlias(entry.alias) },
                                        )
                                        Column {
                                            Text(entry.alias, style = MaterialTheme.typography.titleSmall)
                                            entry.certificate?.let {
                                                Text(
                                                    "SHA-256: ${it.sha256.take(23)}…",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.secondary,
                                                )
                                            }
                                        }
                                    }
                                }

                                OutlinedTextField(
                                    value = keyPassword,
                                    onValueChange = { keyPassword = it },
                                    label = { Text("Senha da chave privada (opcional se igual)") },
                                    singleLine = true,
                                    visualTransformation = if (showKeyPwd) VisualTransformation.None else PasswordVisualTransformation(),
                                    trailingIcon = {
                                        IconButton(onClick = { showKeyPwd = !showKeyPwd }) {
                                            Icon(
                                                if (showKeyPwd) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                                contentDescription = stringResource(R.string.cd_toggle_password),
                                            )
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("sign_key_password_input"),
                                    shape = RoundedCornerShape(12.dp),
                                )
                            }
                        }
                    }
                }
            }

            // STEP 4: Signing Schemes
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
                        Text("4. Esquemas de Assinatura", style = MaterialTheme.typography.titleMedium)
                        SchemeToggleRow("Esquema v1 (JAR)", "Compatibilidade com Android antigos", state.enableV1) {
                            onSetSchemes(it, state.enableV2, state.enableV3, state.enableV4)
                        }
                        SchemeToggleRow("Esquema v2 (APK Signature)", "Obrigatório Android 11+ (targetSdk 30+)", state.enableV2) {
                            onSetSchemes(state.enableV1, it, state.enableV3, state.enableV4 && (it || state.enableV3))
                        }
                        SchemeToggleRow("Esquema v3 (Rotação de Chave)", "Padrão moderno Android 9+", state.enableV3) {
                            onSetSchemes(state.enableV1, state.enableV2, it, state.enableV4 && (state.enableV2 || it))
                        }
                        SchemeToggleRow("Esquema v4 (.idsig)", "Incremental APK signing (requer v2 ou v3)", state.enableV4) {
                            onSetSchemes(state.enableV1, state.enableV2 || it, state.enableV3, it)
                        }
                    }
                }
            }

            // Error display
            item {
                AnimatedVisibility(visible = !state.lastError.isNullOrBlank()) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.errorContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Icon(Icons.Default.Error, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = state.lastError.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                    }
                }
            }

            // Execute Sign CTA
            item {
                Button(
                    onClick = {
                        val sp = keystorePassword
                        val kp = keyPassword
                        keystorePassword = ""
                        keyPassword = ""
                        onExecuteSign(sp, kp)
                    },
                    enabled = !state.isSigning && state.importedApks.isNotEmpty() && state.selectedAlias != null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("sign_execute_button"),
                ) {
                    if (state.isSigning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp,
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Assinando e verificando...")
                    } else {
                        Icon(Icons.Default.Draw, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Assinar e Verificar APK")
                    }
                }
            }

            // Post-Signing Verification Reports
            items(state.batchResults) { itemResult ->
                SigningVerificationCard(
                    itemResult = itemResult,
                    onExport = { file, pkg, label ->
                        pendingExportFile = Triple(file, pkg, label)
                        exportLauncher.launch(file.name)
                    },
                    onShare = { file ->
                        ApkExportHelper.shareApkFile(context, file)
                            .onFailure { onMessage(it.message ?: "Erro ao compartilhar.") }
                    },
                    onInstall = { file ->
                        ApkExportHelper.openAndroidInstaller(context, file)
                            .onFailure { onMessage(it.message ?: "Não foi possível abrir o instalador.") }
                    },
                    onShareReport = { reportText ->
                        ApkExportHelper.shareTextReport(context, "Relatório APK ADV", reportText)
                    },
                )
            }
        }
    }
}

@Composable
private fun SchemeToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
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
private fun SigningVerificationCard(
    itemResult: SigningBatchItemResult,
    onExport: (File, String, String) -> Unit,
    onShare: (File) -> Unit,
    onInstall: (File) -> Unit,
    onShareReport: (String) -> Unit,
) {
    val report = itemResult.report
    val passed = itemResult.succeeded
    val accent = if (passed) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sign_verification_report_card"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.5.dp, accent.copy(alpha = 0.65f)),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (passed) Icons.Default.CheckCircle else Icons.Default.Error,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(26.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (passed) "Aprovado na Verificação (6/6)" else "Falha na Assinatura / Verificação",
                        style = MaterialTheme.typography.titleMedium,
                        color = accent,
                    )
                    Text(
                        text = report?.outputFileName ?: itemResult.sourceDisplayName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (report != null) {
                SchemeBadgesRow(schemes = report.detectedSchemes)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                report.steps.forEach { step ->
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(
                            imageVector = if (step.passed) Icons.Default.CheckCircle else Icons.Default.Warning,
                            contentDescription = null,
                            tint = if (step.passed) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text("${step.stepNumber}. ${step.title}", style = MaterialTheme.typography.titleSmall)
                            Text(
                                step.detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                if (passed && report.outputLocalPath.isNotBlank()) {
                    val outFile = File(report.outputLocalPath)
                    val idsigFile = report.idsigLocalPath?.let { File(it) }?.takeIf { it.exists() }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text(
                        text = "Nota: Uma assinatura válida não substitui a chave original — se já houver uma versão instalada com outra chave, o Android recusará atualização (INSTALL_FAILED_UPDATE_INCOMPATIBLE).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onExport(outFile, report.packageName ?: "apk", "APK") },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("report_export_apk_button"),
                        ) {
                            Icon(Icons.Default.SaveAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Exportar APK")
                        }
                        OutlinedButton(
                            onClick = { onShare(outFile) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("report_share_apk_button"),
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Enviar")
                        }
                    }
                    if (idsigFile != null) {
                        OutlinedButton(
                            onClick = { onExport(idsigFile, report.packageName ?: "apk", ".idsig") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("report_export_idsig_button"),
                        ) {
                            Icon(Icons.Default.SaveAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Exportar assinatura v4 (.idsig)")
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onInstall(outFile) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("report_install_apk_button"),
                        ) {
                            Icon(Icons.Default.InstallMobile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Instalar")
                        }
                        OutlinedButton(
                            onClick = { onShareReport(report.technicalReportText) },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Relatório")
                        }
                    }
                }
            } else if (!itemResult.errorMessage.isNullOrBlank()) {
                Text(
                    text = itemResult.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}
