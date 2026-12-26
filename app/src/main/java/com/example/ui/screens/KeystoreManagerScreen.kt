package com.example.ui.screens

import android.net.Uri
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.model.KeyAlgorithm
import com.example.core.model.LoadedKeystoreInfo
import com.example.data.local.SavedKeystoreEntity
import com.example.ui.components.ApkAdvTopBar
import com.example.ui.components.CertificateDetailCard
import com.example.ui.components.EmptyStateView
import com.example.ui.components.formatDatePt

@Composable
fun KeystoreManagerScreen(
    savedKeystores: List<SavedKeystoreEntity>,
    loadedPreview: LoadedKeystoreInfo?,
    isBusy: Boolean,
    message: String?,
    error: String?,
    onImportKeystore: (Uri, String) -> Unit,
    onCreateKeystore: (
        fileName: String,
        alias: String,
        storePassword: String,
        keyPassword: String,
        cn: String,
        org: String,
        ou: String,
        locality: String,
        state: String,
        country: String,
        validityDays: Int,
        algorithm: KeyAlgorithm,
        keystoreType: String,
    ) -> Unit,
    onDeleteKeystore: (SavedKeystoreEntity) -> Unit,
    onCopied: (String) -> Unit,
    onBack: () -> Unit,
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Salvos/Importar, 1 = Criar Novo
    var pendingImportUri by remember { mutableStateOf<Uri?>(null) }
    var importPassword by remember { mutableStateOf("") }
    var deleteCandidate by remember { mutableStateOf<SavedKeystoreEntity?>(null) }

    val ksPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            importPassword = ""
            pendingImportUri = uri
        }
    }

    // Create form states
    var fileName by remember { mutableStateOf("minha_chave.p12") }
    var alias by remember { mutableStateOf("release_key") }
    var storePassword by remember { mutableStateOf("") }
    var keyPassword by remember { mutableStateOf("") }
    var showPwd by remember { mutableStateOf(false) }
    var commonName by remember { mutableStateOf("Desenvolvedor") }
    var org by remember { mutableStateOf("") }
    var ou by remember { mutableStateOf("") }
    var locality by remember { mutableStateOf("") }
    var stateName by remember { mutableStateOf("") }
    var country by remember { mutableStateOf("BR") }
    var validityDays by remember { mutableStateOf("9125") }
    var algorithm by remember { mutableStateOf(KeyAlgorithm.RSA_2048) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("keystore_manager_screen"),
    ) {
        ApkAdvTopBar(
            title = "Gerenciador de Certificados",
            subtitle = "Keystores locais · Sem envio externo",
            onBack = onBack,
        )

        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                listOf("Importar / Salvos", "Criar Keystore").forEachIndexed { idx, label ->
                    SegmentedButton(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        shape = SegmentedButtonDefaults.itemShape(idx, 2),
                        modifier = Modifier.testTag("keystore_tab_$idx"),
                    ) {
                        Text(label)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Security notice
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f)),
                ) {
                    Text(
                        text = "Segurança: Senhas de keystore nunca são salvas em disco ou texto puro. Apenas o arquivo protegido e seus metadados públicos são indexados localmente.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            if (!message.isNullOrBlank()) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(message, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            if (!error.isNullOrBlank()) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.errorContainer,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Icon(Icons.Default.Error, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
                        }
                    }
                }
            }

            if (selectedTab == 0) {
                item {
                    Button(
                        onClick = { ksPicker.launch(arrayOf("*/*")) },
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("keystore_import_button"),
                    ) {
                        Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Importar Keystore (PKCS12 / JKS)")
                    }
                }

                if (isBusy) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(8.dp),
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("Validando keystore...")
                        }
                    }
                }

                if (savedKeystores.isEmpty()) {
                    item {
                        EmptyStateView(
                            icon = Icons.Default.Key,
                            title = "Nenhum keystore cadastrado",
                            description = "Importe um keystore legítimo (.p12, .pfx, .jks) ou mude para a aba \"Criar Keystore\".",
                        )
                    }
                } else {
                    items(savedKeystores, key = { it.id }) { ks ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Key, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${ks.displayName} (${ks.keystoreType})", style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            "Aliases: ${ks.aliasSummary}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    IconButton(
                                        onClick = { deleteCandidate = ks },
                                        modifier = Modifier.testTag("delete_keystore_${ks.id}"),
                                    ) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = stringResource(R.string.cd_delete),
                                            tint = MaterialTheme.colorScheme.error,
                                        )
                                    }
                                }
                                ks.certSha256?.let {
                                    Text(
                                        "SHA-256: $it",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.secondary,
                                    )
                                }
                                Text(
                                    "Adicionado em ${formatDatePt(ks.addedAtMillis)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            } else {
                // Create new PKCS12 keystore form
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
                            Text("Novo Keystore PKCS12 (.p12)", style = MaterialTheme.typography.titleMedium)
                            OutlinedTextField(
                                value = fileName,
                                onValueChange = { fileName = it },
                                label = { Text("Nome do arquivo") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("create_ks_filename_input"),
                            )
                            OutlinedTextField(
                                value = alias,
                                onValueChange = { alias = it },
                                label = { Text("Alias da chave") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("create_ks_alias_input"),
                            )
                            OutlinedTextField(
                                value = storePassword,
                                onValueChange = { storePassword = it },
                                label = { Text("Senha do keystore (mín. 6 caracteres)") },
                                singleLine = true,
                                visualTransformation = if (showPwd) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = {
                                    IconButton(onClick = { showPwd = !showPwd }) {
                                        Icon(
                                            if (showPwd) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            contentDescription = stringResource(R.string.cd_toggle_password),
                                        )
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().testTag("create_ks_password_input"),
                            )
                            OutlinedTextField(
                                value = keyPassword,
                                onValueChange = { keyPassword = it },
                                label = { Text("Senha da chave (vazio = mesma senha)") },
                                singleLine = true,
                                visualTransformation = if (showPwd) VisualTransformation.None else PasswordVisualTransformation(),
                                modifier = Modifier.fillMaxWidth(),
                            )

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Text("Algoritmo criptográfico", style = MaterialTheme.typography.labelLarge)
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                KeyAlgorithm.entries.forEach { alg ->
                                    FilterChip(
                                        selected = algorithm == alg,
                                        onClick = { algorithm = alg },
                                        label = { Text(alg.label) },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Text("Identificação do certificado X.509", style = MaterialTheme.typography.labelLarge)
                            OutlinedTextField(
                                value = commonName,
                                onValueChange = { commonName = it },
                                label = { Text("Nome comum (CN) *") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("create_ks_cn_input"),
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = org,
                                    onValueChange = { org = it },
                                    label = { Text("Organização (O)") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                                OutlinedTextField(
                                    value = ou,
                                    onValueChange = { ou = it },
                                    label = { Text("Unidade (OU)") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = locality,
                                    onValueChange = { locality = it },
                                    label = { Text("Cidade (L)") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                                OutlinedTextField(
                                    value = stateName,
                                    onValueChange = { stateName = it },
                                    label = { Text("Estado (ST)") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = country,
                                    onValueChange = { country = it.take(2).uppercase() },
                                    label = { Text("País (C)") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                                OutlinedTextField(
                                    value = validityDays,
                                    onValueChange = { validityDays = it.filter { ch -> ch.isDigit() } },
                                    label = { Text("Validade (dias)") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f),
                                )
                            }

                            Button(
                                onClick = {
                                    val sp = storePassword
                                    val kp = keyPassword
                                    storePassword = ""
                                    keyPassword = ""
                                    onCreateKeystore(
                                        fileName,
                                        alias,
                                        sp,
                                        kp,
                                        commonName,
                                        org,
                                        ou,
                                        locality,
                                        stateName,
                                        country,
                                        validityDays.toIntOrNull() ?: 9125,
                                        algorithm,
                                        "PKCS12",
                                    )
                                },
                                enabled = !isBusy,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("create_ks_submit_button"),
                            ) {
                                if (isBusy) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp,
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Gerando par de chaves...")
                                } else {
                                    Icon(Icons.Default.AddCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Gerar Keystore Local")
                                }
                            }
                        }
                    }
                }
            }

            loadedPreview?.entries?.firstOrNull()?.certificate?.let { cert ->
                item {
                    CertificateDetailCard(
                        certificate = cert,
                        title = "Último certificado carregado (${loadedPreview.detectedType})",
                        onCopied = onCopied,
                    )
                }
            }
        }
    }

    // Password prompt when importing a keystore
    pendingImportUri?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingImportUri = null },
            title = { Text("Senha do Keystore") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Informe a senha para validar as entradas e o certificado. A senha não será armazenada.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    OutlinedTextField(
                        value = importPassword,
                        onValueChange = { importPassword = it },
                        label = { Text("Senha do keystore") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onImportKeystore(uri, importPassword)
                        importPassword = ""
                        pendingImportUri = null
                    },
                ) { Text("Validar e Importar") }
            },
            dismissButton = {
                TextButton(onClick = { pendingImportUri = null }) { Text("Cancelar") }
            },
        )
    }

    // Delete confirmation
    deleteCandidate?.let { ks ->
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            title = { Text("Remover Keystore?") },
            text = { Text("Tem certeza que deseja excluir \"${ks.displayName}\" do armazenamento local do APK ADV? Certifique-se de possuir backup externo.") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteKeystore(ks)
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
