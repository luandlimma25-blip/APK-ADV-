package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ApkAdvApplication
import com.example.core.crypto.ApkSignerEngine
import com.example.core.crypto.CertificateComparator
import com.example.core.crypto.KeystoreManager
import com.example.core.crypto.KeystoreResult
import com.example.core.export.ApkExportHelper
import com.example.core.model.ApkAnalysisResult
import com.example.core.model.CertificateInfo
import com.example.core.model.ComparisonResult
import com.example.core.model.DiagnosticReport
import com.example.core.model.InstalledAppInfo
import com.example.core.model.KeyAlgorithm
import com.example.core.model.LoadedKeystoreInfo
import com.example.core.model.OperationType
import com.example.core.model.SigningBatchItemResult
import com.example.core.model.SigningMode
import com.example.core.model.ThemePreference
import com.example.core.model.VerificationReport
import com.example.data.local.ApkAdvRepository
import com.example.data.local.OperationRecordEntity
import com.example.data.local.ProcessedFileEntity
import com.example.data.local.SavedKeystoreEntity
import com.example.data.local.UserSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class ComparatorSlotSelection(
    val label: String,
    val certificate: CertificateInfo?,
)

data class SignWorkspaceState(
    val importedApks: List<ApkAnalysisResult> = emptyList(),
    val isImporting: Boolean = false,
    val mode: SigningMode = SigningMode.CUSTOM_KEY,
    val expectedReferenceLabel: String? = null,
    val expectedOriginalCertSha256: String? = null,
    val selectedKeystore: SavedKeystoreEntity? = null,
    val unlockedKeystore: LoadedKeystoreInfo? = null,
    val selectedAlias: String? = null,
    val enableV1: Boolean = true,
    val enableV2: Boolean = true,
    val enableV3: Boolean = true,
    val enableV4: Boolean = false,
    val isSigning: Boolean = false,
    val batchResults: List<SigningBatchItemResult> = emptyList(),
    val lastError: String? = null,
)

data class MainUiState(
    val installedApps: List<InstalledAppInfo> = emptyList(),
    val isLoadingApps: Boolean = false,
    val appSearchQuery: String = "",
    val selectedInstalledApp: InstalledAppInfo? = null,
    val isLoadingAppDetail: Boolean = false,
    val analyzedApks: List<ApkAnalysisResult> = emptyList(),
    val isAnalyzingApk: Boolean = false,
    val activeAnalyzedApk: ApkAnalysisResult? = null,
    val loadedKeystorePreview: LoadedKeystoreInfo? = null,
    val isKeystoreBusy: Boolean = false,
    val keystoreMessage: String? = null,
    val keystoreError: String? = null,
    val comparatorSlotA: ComparatorSlotSelection? = null,
    val comparatorSlotB: ComparatorSlotSelection? = null,
    val comparisonResult: ComparisonResult? = null,
    val diagnostics: DiagnosticReport? = null,
    val isRunningDiagnostics: Boolean = false,
    val signState: SignWorkspaceState = SignWorkspaceState(),
    val statusBannerMessage: String? = null,
)

class ApkAdvViewModel(application: Application) : AndroidViewModel(application) {

    private val repo: ApkAdvRepository = (application as ApkAdvApplication).repository

    val settings: StateFlow<UserSettings> = repo.settingsFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        UserSettings(),
    )

    val history: StateFlow<List<OperationRecordEntity>> = repo.historyFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList(),
    )

    val processedFiles: StateFlow<List<ProcessedFileEntity>> = repo.processedFilesFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList(),
    )

    val savedKeystores: StateFlow<List<SavedKeystoreEntity>> = repo.savedKeystoresFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList(),
    )

    val analyzedCount: StateFlow<Int> = repo.analyzedCountFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        0,
    )

    val signedCount: StateFlow<Int> = repo.signedCountFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        0,
    )

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    init {
        refreshInstalledApps(includeSystem = false)
        viewModelScope.launch {
            repo.settingsFlow.collect { s ->
                _uiState.update { state ->
                    state.copy(
                        signState = state.signState.copy(
                            enableV1 = if (state.signState.importedApks.isEmpty()) s.defaultV1 else state.signState.enableV1,
                            enableV2 = if (state.signState.importedApks.isEmpty()) s.defaultV2 else state.signState.enableV2,
                            enableV3 = if (state.signState.importedApks.isEmpty()) s.defaultV3 else state.signState.enableV3,
                            enableV4 = if (state.signState.importedApks.isEmpty()) s.defaultV4 else state.signState.enableV4,
                        ),
                    )
                }
            }
        }
    }

    fun consumeBannerMessage() {
        _uiState.update { it.copy(statusBannerMessage = null) }
    }

    fun showMessage(msg: String) {
        _uiState.update { it.copy(statusBannerMessage = msg) }
    }

    fun updateAppSearchQuery(query: String) {
        _uiState.update { it.copy(appSearchQuery = query) }
    }

    fun refreshInstalledApps(includeSystem: Boolean = settings.value.showSystemApps) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingApps = true) }
            val apps = runCatching { repo.listInstalledApps(includeSystem) }.getOrDefault(emptyList())
            _uiState.update { it.copy(installedApps = apps, isLoadingApps = false) }
            refreshDiagnosticsInternal(apps.size)
        }
    }

    fun selectInstalledApp(packageName: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingAppDetail = true) }
            val detail = repo.inspectInstalledAppDetail(packageName)
            _uiState.update {
                it.copy(
                    selectedInstalledApp = detail,
                    isLoadingAppDetail = false,
                )
            }
        }
    }

    fun sendInstalledAppToReferenceForSigning(app: InstalledAppInfo) {
        val cert = app.certificates.firstOrNull()
        _uiState.update {
            it.copy(
                signState = it.signState.copy(
                    mode = SigningMode.ORIGINAL_KEY,
                    expectedReferenceLabel = "${app.appName} (${app.packageName})",
                    expectedOriginalCertSha256 = cert?.sha256,
                ),
                statusBannerMessage = if (cert != null) {
                    "Certificado de ${app.appName} definido como referência para Modo A."
                } else {
                    "Atenção: ${app.appName} não possui certificado legível."
                },
            )
        }
    }

    fun importAndAnalyzeApks(uris: List<Uri>, idsigUri: Uri? = null, alsoSendToSigner: Boolean = false) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isAnalyzingApk = true,
                    signState = if (alsoSendToSigner) it.signState.copy(isImporting = true, batchResults = emptyList(), lastError = null) else it.signState,
                )
            }
            val ctx = getApplication<Application>()
            val idsigFile = if (idsigUri != null) {
                runCatching {
                    withContext(Dispatchers.IO) { ApkExportHelper.copyUriToTempFile(ctx, idsigUri).first }
                }.getOrNull()
            } else {
                null
            }

            val results = mutableListOf<ApkAnalysisResult>()
            var copyError: String? = null
            for (uri in uris) {
                try {
                    val (tempFile, displayName) = withContext(Dispatchers.IO) {
                        ApkExportHelper.copyUriToTempFile(ctx, uri)
                    }
                    val analysis = repo.analyzeApkFile(tempFile, displayName, idsigFile)
                    results.add(analysis)
                } catch (e: Exception) {
                    copyError = e.message ?: "Erro ao importar arquivo."
                }
            }

            _uiState.update { state ->
                val merged = (results + state.analyzedApks).distinctBy { it.localPath }
                state.copy(
                    isAnalyzingApk = false,
                    analyzedApks = merged,
                    activeAnalyzedApk = results.firstOrNull() ?: state.activeAnalyzedApk,
                    signState = if (alsoSendToSigner) {
                        state.signState.copy(
                            importedApks = results,
                            isImporting = false,
                            batchResults = emptyList(),
                            lastError = copyError,
                        )
                    } else {
                        state.signState
                    },
                    statusBannerMessage = copyError ?: "${results.size} arquivo(s) APK analisado(s) localmente.",
                )
            }
        }
    }

    fun reanalyzeWithIdsig(target: ApkAnalysisResult, idsigUri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isAnalyzingApk = true) }
            val ctx = getApplication<Application>()
            var tempIdsig: File? = null
            try {
                tempIdsig = withContext(Dispatchers.IO) {
                    ApkExportHelper.copyUriToTempFile(ctx, idsigUri).first
                }
                val updated = repo.analyzeApkFile(File(target.localPath), target.displayName, tempIdsig)
                _uiState.update { state ->
                    val replaced = state.analyzedApks.map {
                        if (it.localPath == target.localPath) updated else it
                    }
                    state.copy(
                        isAnalyzingApk = false,
                        analyzedApks = replaced,
                        activeAnalyzedApk = updated,
                        statusBannerMessage = if (updated.schemes.v4) {
                            "Esquema v4 verificado com o arquivo .idsig fornecido!"
                        } else {
                            "Arquivo .idsig anexado, mas a assinatura v4 não pôde ser verificada."
                        },
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isAnalyzingApk = false,
                        statusBannerMessage = "Erro ao anexar .idsig: ${e.message}",
                    )
                }
            } finally {
                runCatching { tempIdsig?.delete() }
            }
        }
    }

    fun selectAnalyzedApk(result: ApkAnalysisResult) {
        _uiState.update { it.copy(activeAnalyzedApk = result) }
    }

    fun sendApkToSigner(result: ApkAnalysisResult) {
        _uiState.update {
            it.copy(
                signState = it.signState.copy(
                    importedApks = listOf(result),
                    batchResults = emptyList(),
                    lastError = null,
                ),
                statusBannerMessage = "${result.displayName} pronto para assinatura.",
            )
        }
    }

    fun sendAnalyzedListToSigner(results: List<ApkAnalysisResult>) {
        if (results.isEmpty()) return
        _uiState.update {
            it.copy(
                signState = it.signState.copy(
                    importedApks = results,
                    batchResults = emptyList(),
                    lastError = null,
                ),
                statusBannerMessage = "${results.size} APK(s) enviados para assinatura.",
            )
        }
    }

    fun setSigningMode(mode: SigningMode) {
        _uiState.update {
            it.copy(signState = it.signState.copy(mode = mode, lastError = null))
        }
    }

    fun setSigningSchemes(v1: Boolean, v2: Boolean, v3: Boolean, v4: Boolean) {
        _uiState.update {
            it.copy(
                signState = it.signState.copy(
                    enableV1 = v1,
                    enableV2 = v2,
                    enableV3 = v3,
                    enableV4 = v4,
                    lastError = null,
                ),
            )
        }
    }

    fun setExpectedReference(label: String, sha256: String?) {
        _uiState.update {
            it.copy(
                signState = it.signState.copy(
                    expectedReferenceLabel = label,
                    expectedOriginalCertSha256 = sha256,
                    lastError = null,
                ),
            )
        }
    }

    fun selectSavedKeystoreForSigning(ks: SavedKeystoreEntity) {
        _uiState.update {
            it.copy(
                signState = it.signState.copy(
                    selectedKeystore = ks,
                    unlockedKeystore = null,
                    selectedAlias = null,
                    lastError = null,
                ),
            )
        }
    }

    fun unlockSelectedKeystoreForSigning(password: String) {
        val selected = _uiState.value.signState.selectedKeystore ?: return
        viewModelScope.launch {
            val pwdChars = password.toCharArray()
            try {
                val res = withContext(Dispatchers.IO) {
                    KeystoreManager.loadKeystoreInfo(
                        file = File(selected.localPath),
                        displayName = selected.displayName,
                        password = pwdChars,
                        preferredType = selected.keystoreType,
                    )
                }
                when (res) {
                    is KeystoreResult.Success -> {
                        val firstAlias = res.data.privateKeyEntries.firstOrNull()?.alias
                        _uiState.update {
                            it.copy(
                                signState = it.signState.copy(
                                    unlockedKeystore = res.data,
                                    selectedAlias = firstAlias,
                                    lastError = if (firstAlias == null) {
                                        "O keystore não contém chaves privadas utilizáveis para assinatura."
                                    } else {
                                        null
                                    },
                                ),
                            )
                        }
                    }
                    is KeystoreResult.Error -> {
                        _uiState.update {
                            it.copy(
                                signState = it.signState.copy(
                                    unlockedKeystore = null,
                                    selectedAlias = null,
                                    lastError = res.message,
                                ),
                            )
                        }
                    }
                }
            } finally {
                pwdChars.fill('\u0000')
            }
        }
    }

    fun selectSigningAlias(alias: String) {
        _uiState.update {
            it.copy(signState = it.signState.copy(selectedAlias = alias))
        }
    }

    fun executeSigning(keystorePassword: String, keyPassword: String) {
        val state = _uiState.value.signState
        val targetApks = state.importedApks
        val savedKs = state.selectedKeystore
        val alias = state.selectedAlias

        if (targetApks.isEmpty()) {
            _uiState.update { it.copy(signState = it.signState.copy(lastError = "Importe ao menos um arquivo APK antes de assinar.")) }
            return
        }
        if (savedKs == null || alias.isNullOrBlank()) {
            _uiState.update { it.copy(signState = it.signState.copy(lastError = "Selecione e desbloqueie um keystore com chave privada válida.")) }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(signState = it.signState.copy(isSigning = true, lastError = null, batchResults = emptyList()))
            }

            val storePwdChars = keystorePassword.toCharArray()
            val keyPwdChars = keyPassword.toCharArray()
            try {
                val credRes = withContext(Dispatchers.IO) {
                    KeystoreManager.resolveCredentials(
                        file = File(savedKs.localPath),
                        displayName = savedKs.displayName,
                        keystorePassword = storePwdChars,
                        alias = alias,
                        keyPassword = keyPwdChars,
                        preferredType = savedKs.keystoreType,
                    )
                }

                if (credRes is KeystoreResult.Error) {
                    _uiState.update {
                        it.copy(
                            signState = it.signState.copy(
                                isSigning = false,
                                lastError = credRes.message,
                            ),
                        )
                    }
                    return@launch
                }

                val creds = (credRes as KeystoreResult.Success).data
                val batch = mutableListOf<SigningBatchItemResult>()

                for (apk in targetApks) {
                    val res = repo.signApk(
                        inputApkFile = File(apk.localPath),
                        inputDisplayName = apk.displayName,
                        credentials = creds,
                        mode = state.mode,
                        expectedOriginalCertSha256 = state.expectedOriginalCertSha256,
                        enableV1 = state.enableV1,
                        enableV2 = state.enableV2,
                        enableV3 = state.enableV3,
                        enableV4 = state.enableV4,
                        isSplit = apk.isSplit,
                    )
                    res.onSuccess { report ->
                        batch.add(SigningBatchItemResult(apk.displayName, report, null))
                    }.onFailure { err ->
                        batch.add(SigningBatchItemResult(apk.displayName, null, err.message ?: err::class.simpleName))
                    }
                }

                val anyFailure = batch.firstOrNull { !it.succeeded }
                val okCount = batch.count { it.succeeded }
                _uiState.update {
                    it.copy(
                        signState = it.signState.copy(
                            isSigning = false,
                            batchResults = batch,
                            lastError = if (okCount == 0) anyFailure?.errorMessage ?: "Falha na assinatura." else null,
                        ),
                        statusBannerMessage = if (okCount == batch.size) {
                            "$okCount APK(s) assinado(s) e verificado(s) com sucesso!"
                        } else {
                            "$okCount de ${batch.size} assinado(s). Verifique os erros no relatório."
                        },
                    )
                }

                if (settings.value.autoCleanTempFiles && okCount == batch.size) {
                    val activePaths = buildSet {
                        _uiState.value.analyzedApks.forEach { add(it.localPath) }
                        _uiState.value.signState.importedApks.forEach { add(it.localPath) }
                    }
                    repo.cleanupTempFiles(protectedPaths = activePaths)
                    refreshDiagnostics()
                }
            } finally {
                storePwdChars.fill('\u0000')
                keyPwdChars.fill('\u0000')
            }
        }
    }

    fun importKeystoreFromUri(uri: Uri, password: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isKeystoreBusy = true, keystoreError = null, keystoreMessage = null) }
            val pwdChars = password.toCharArray()
            try {
                val ctx = getApplication<Application>()
                val (tempFile, displayName) = withContext(Dispatchers.IO) {
                    ApkExportHelper.copyUriToTempFile(ctx, uri)
                }
                val res = repo.inspectAndSaveKeystore(tempFile, displayName, pwdChars, persistCopy = true)
                tempFile.delete()
                when (res) {
                    is KeystoreResult.Success -> _uiState.update {
                        it.copy(
                            isKeystoreBusy = false,
                            loadedKeystorePreview = res.data,
                            keystoreMessage = "Keystore \"${res.data.displayName}\" importado (${res.data.detectedType}). A senha não foi salva.",
                        )
                    }
                    is KeystoreResult.Error -> _uiState.update {
                        it.copy(
                            isKeystoreBusy = false,
                            keystoreError = res.message,
                        )
                    }
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isKeystoreBusy = false, keystoreError = e.message ?: "Erro ao importar keystore.")
                }
            } finally {
                pwdChars.fill('\u0000')
            }
        }
    }

    fun createNewKeystore(
        fileName: String,
        alias: String,
        storePassword: String,
        keyPassword: String,
        commonName: String,
        organization: String,
        organizationalUnit: String,
        locality: String,
        state: String,
        country: String,
        validityDays: Int,
        algorithm: KeyAlgorithm,
        keystoreType: String,
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isKeystoreBusy = true, keystoreError = null, keystoreMessage = null) }
            val storeChars = storePassword.toCharArray()
            val keyChars = keyPassword.toCharArray()
            try {
                val res = repo.createKeystore(
                    alias = alias,
                    fileName = fileName,
                    storePassword = storeChars,
                    keyPassword = keyChars,
                    commonName = commonName,
                    organization = organization,
                    organizationalUnit = organizationalUnit,
                    locality = locality,
                    state = state,
                    country = country,
                    validityDays = validityDays,
                    algorithm = algorithm,
                    keystoreType = keystoreType,
                )
                when (res) {
                    is KeystoreResult.Success -> _uiState.update {
                        it.copy(
                            isKeystoreBusy = false,
                            loadedKeystorePreview = res.data,
                            keystoreMessage = "Keystore ${res.data.detectedType} criado localmente com sucesso!",
                        )
                    }
                    is KeystoreResult.Error -> _uiState.update {
                        it.copy(isKeystoreBusy = false, keystoreError = res.message)
                    }
                }
            } finally {
                storeChars.fill('\u0000')
                keyChars.fill('\u0000')
            }
        }
    }

    fun clearKeystoreFeedback() {
        _uiState.update { it.copy(keystoreMessage = null, keystoreError = null) }
    }

    fun deleteSavedKeystore(entity: SavedKeystoreEntity) {
        viewModelScope.launch {
            repo.deleteSavedKeystore(entity)
            if (_uiState.value.signState.selectedKeystore?.id == entity.id) {
                _uiState.update {
                    it.copy(
                        signState = it.signState.copy(
                            selectedKeystore = null,
                            unlockedKeystore = null,
                            selectedAlias = null,
                        ),
                    )
                }
            }
            showMessage("Keystore removido.")
        }
    }

    fun setComparatorSlotA(label: String, cert: CertificateInfo?) {
        _uiState.update { state ->
            val slotA = ComparatorSlotSelection(label, cert)
            val result = state.comparatorSlotB?.let { slotB ->
                CertificateComparator.compare(slotA.label, slotA.certificate, slotB.label, slotB.certificate)
            }
            state.copy(comparatorSlotA = slotA, comparisonResult = result)
        }
    }

    fun setComparatorSlotB(label: String, cert: CertificateInfo?) {
        _uiState.update { state ->
            val slotB = ComparatorSlotSelection(label, cert)
            val result = state.comparatorSlotA?.let { slotA ->
                CertificateComparator.compare(slotA.label, slotA.certificate, slotB.label, slotB.certificate)
            }
            state.copy(comparatorSlotB = slotB, comparisonResult = result)
        }
    }

    fun runComparisonAndLog() {
        val a = _uiState.value.comparatorSlotA ?: return
        val b = _uiState.value.comparatorSlotB ?: return
        val res = CertificateComparator.compare(a.label, a.certificate, b.label, b.certificate)
        _uiState.update { it.copy(comparisonResult = res) }
        viewModelScope.launch {
            repo.logOperation(
                fileName = "${a.label} vs ${b.label}",
                packageName = "Comparação",
                type = OperationType.COMPARE,
                certSha256 = a.certificate?.sha256,
                certSubject = res.verdict.label,
                schemes = "SHA-256",
                success = true,
                error = null,
                summary = "${res.verdict.label}: ${res.explanation}",
            )
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            repo.clearHistory()
            showMessage("Histórico de operações limpo.")
        }
    }

    fun deleteHistoryItem(id: Long) {
        viewModelScope.launch {
            repo.deleteHistoryItem(id)
        }
    }

    fun deleteProcessedFile(entity: ProcessedFileEntity) {
        viewModelScope.launch {
            repo.deleteProcessedFile(entity)
            showMessage("Arquivo processado removido.")
        }
    }

    fun logExportOperation(fileName: String, packageName: String, success: Boolean, error: String?) {
        viewModelScope.launch {
            repo.logOperation(
                fileName = fileName,
                packageName = packageName,
                type = OperationType.EXPORT,
                certSha256 = null,
                certSubject = null,
                schemes = "SAF",
                success = success,
                error = error,
                summary = if (success) "Arquivo exportado com sucesso via SAF." else "Falha na exportação.",
            )
        }
    }

    fun refreshDiagnostics() {
        refreshDiagnosticsInternal(_uiState.value.installedApps.size)
    }

    private fun refreshDiagnosticsInternal(visibleCount: Int) {
        viewModelScope.launch {
            _uiState.update { it.copy(isRunningDiagnostics = true) }
            val report = repo.runDiagnostics(visibleCount)
            _uiState.update { it.copy(diagnostics = report, isRunningDiagnostics = false) }
        }
    }

    fun cleanupTempFiles() {
        viewModelScope.launch {
            val freed = repo.cleanupTempFiles(protectedPaths = emptySet())
            _uiState.update { state ->
                val remainingAnalyzed = state.analyzedApks.filter { File(it.localPath).exists() }
                val remainingSign = state.signState.importedApks.filter { File(it.localPath).exists() }
                state.copy(
                    analyzedApks = remainingAnalyzed,
                    activeAnalyzedApk = state.activeAnalyzedApk?.takeIf { File(it.localPath).exists() },
                    signState = state.signState.copy(importedApks = remainingSign),
                    statusBannerMessage = "Cache limpo: ${ApkSignerEngine.formatBytes(freed)} liberados.",
                )
            }
            refreshDiagnostics()
        }
    }

    fun setTheme(theme: ThemePreference) {
        viewModelScope.launch { repo.setTheme(theme) }
    }

    fun setDefaultSchemes(v1: Boolean, v2: Boolean, v3: Boolean, v4: Boolean) {
        viewModelScope.launch { repo.setDefaultSchemes(v1, v2, v3, v4) }
    }

    fun setAutoCleanTemp(enabled: Boolean) {
        viewModelScope.launch { repo.setAutoCleanTemp(enabled) }
    }

    fun setShowSystemApps(enabled: Boolean) {
        viewModelScope.launch {
            repo.setShowSystemApps(enabled)
            refreshInstalledApps(includeSystem = enabled)
        }
    }
}
