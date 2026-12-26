package com.example.data.local

import android.content.Context
import com.example.core.crypto.ApkAnalyzer
import com.example.core.crypto.ApkSignerEngine
import com.example.core.crypto.DiagnosticsProvider
import com.example.core.crypto.KeystoreManager
import com.example.core.crypto.KeystoreResult
import com.example.core.crypto.ResolvedSigningCredentials
import com.example.core.crypto.SigningRequest
import com.example.core.model.ApkAnalysisResult
import com.example.core.model.DiagnosticReport
import com.example.core.model.InstalledAppInfo
import com.example.core.model.KeyAlgorithm
import com.example.core.model.LoadedKeystoreInfo
import com.example.core.model.OperationType
import com.example.core.model.SigningMode
import com.example.core.model.ThemePreference
import com.example.core.model.VerificationReport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File

class ApkAdvRepository(
    private val context: Context,
    private val dao: ApkAdvDao,
    private val prefs: AppPreferences,
) {
    val historyFlow: Flow<List<OperationRecordEntity>> = dao.observeHistory()
    val processedFilesFlow: Flow<List<ProcessedFileEntity>> = dao.observeProcessedFiles()
    val savedKeystoresFlow: Flow<List<SavedKeystoreEntity>> = dao.observeSavedKeystores()
    val analyzedCountFlow: Flow<Int> = dao.observeAnalyzedCount()
    val signedCountFlow: Flow<Int> = dao.observeSignedCount()
    val settingsFlow: Flow<UserSettings> = prefs.settingsFlow

    suspend fun listInstalledApps(includeSystemApps: Boolean): List<InstalledAppInfo> =
        withContext(Dispatchers.IO) {
            ApkAnalyzer.listInstalledApps(context, includeSystemApps)
        }

    suspend fun inspectInstalledAppDetail(packageName: String): InstalledAppInfo? =
        withContext(Dispatchers.IO) {
            val info = ApkAnalyzer.inspectInstalledAppDetail(context, packageName)
            if (info != null) {
                logOperation(
                    fileName = info.appName,
                    packageName = info.packageName,
                    type = OperationType.ANALYZE_INSTALLED,
                    certSha256 = info.certificates.firstOrNull()?.sha256,
                    certSubject = info.certificates.firstOrNull()?.subjectCommonName,
                    schemes = info.schemes.summary(),
                    success = true,
                    error = null,
                    summary = "Versão ${info.versionName} (${info.versionCode}) — ${info.certificates.size} certificado(s) identificado(s).",
                )
            }
            info
        }

    suspend fun analyzeApkFile(
        apkFile: File,
        displayName: String,
        idsigFile: File? = null,
    ): ApkAnalysisResult = withContext(Dispatchers.IO) {
        val result = ApkAnalyzer.analyzeApkFile(context, apkFile, displayName, idsigFile)
        val opType = if (result.isSplit) OperationType.ANALYZE_SPLIT else OperationType.ANALYZE_APK
        logOperation(
            fileName = displayName,
            packageName = result.packageName ?: "Desconhecido",
            type = opType,
            certSha256 = result.certificates.firstOrNull()?.sha256,
            certSubject = result.certificates.firstOrNull()?.subjectCommonName,
            schemes = result.schemes.summary(),
            success = !result.isCorrupted && result.isStructurallyValid,
            error = result.verificationErrors.firstOrNull(),
            summary = buildString {
                append(result.splitRole.label)
                append(" · ")
                append(if (result.isCryptographicallyVerified) "Assinatura válida" else "Sem assinatura válida")
                if (result.abis.isNotEmpty()) append(" · ABIs: ${result.abis.joinToString(", ")}")
            },
        )
        result
    }

    suspend fun createKeystore(
        alias: String,
        fileName: String,
        storePassword: CharArray,
        keyPassword: CharArray,
        commonName: String,
        organization: String,
        organizationalUnit: String,
        locality: String,
        state: String,
        country: String,
        validityDays: Int,
        algorithm: KeyAlgorithm,
        keystoreType: String = "PKCS12",
    ): KeystoreResult<LoadedKeystoreInfo> = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, "keystores").apply { mkdirs() }
        val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "apkadv_key.p12" }
        val ext = if (keystoreType.equals("JKS", true)) ".jks" else ".p12"
        val finalName = if (safeName.endsWith(".p12", true) || safeName.endsWith(".jks", true)) safeName else "$safeName$ext"
        val targetFile = File(dir, "${System.currentTimeMillis()}_$finalName")

        val res = KeystoreManager.createKeystore(
            outputFile = targetFile,
            displayName = finalName,
            alias = alias,
            storePassword = storePassword,
            keyPassword = keyPassword,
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
            is KeystoreResult.Success -> {
                val entry = res.data.entries.firstOrNull()
                dao.insertKeystore(
                    SavedKeystoreEntity(
                        displayName = finalName,
                        localPath = targetFile.absolutePath,
                        keystoreType = res.data.detectedType,
                        aliasSummary = alias,
                        certSha256 = entry?.certificate?.sha256,
                        subjectDn = entry?.certificate?.subjectDn,
                    ),
                )
                logOperation(
                    fileName = finalName,
                    packageName = "N/A",
                    type = OperationType.CREATE_KEYSTORE,
                    certSha256 = entry?.certificate?.sha256,
                    certSubject = entry?.certificate?.subjectCommonName,
                    schemes = algorithm.label,
                    success = true,
                    error = null,
                    summary = "Keystore ${res.data.detectedType} criado com alias \"$alias\" (senha não armazenada).",
                )
            }
            is KeystoreResult.Error -> {
                targetFile.delete()
                logOperation(
                    fileName = finalName,
                    packageName = "N/A",
                    type = OperationType.CREATE_KEYSTORE,
                    certSha256 = null,
                    certSubject = null,
                    schemes = "N/A",
                    success = false,
                    error = res.message,
                    summary = "Falha ao criar keystore.",
                )
            }
        }
        res
    }

    suspend fun inspectAndSaveKeystore(
        tempFile: File,
        displayName: String,
        password: CharArray,
        persistCopy: Boolean = true,
    ): KeystoreResult<LoadedKeystoreInfo> = withContext(Dispatchers.IO) {
        val targetFile = if (persistCopy) {
            val dir = File(context.filesDir, "keystores").apply { mkdirs() }
            val safeName = displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            File(dir, "${System.currentTimeMillis()}_$safeName").also { tempFile.copyTo(it, overwrite = true) }
        } else {
            tempFile
        }

        val res = KeystoreManager.loadKeystoreInfo(targetFile, displayName, password)
        when (res) {
            is KeystoreResult.Success -> {
                val firstKey = res.data.privateKeyEntries.firstOrNull() ?: res.data.entries.firstOrNull()
                if (persistCopy) {
                    dao.insertKeystore(
                        SavedKeystoreEntity(
                            displayName = displayName,
                            localPath = targetFile.absolutePath,
                            keystoreType = res.data.detectedType,
                            aliasSummary = res.data.entries.joinToString(", ") { it.alias },
                            certSha256 = firstKey?.certificate?.sha256,
                            subjectDn = firstKey?.certificate?.subjectDn,
                        ),
                    )
                }
                logOperation(
                    fileName = displayName,
                    packageName = "N/A",
                    type = OperationType.IMPORT_KEYSTORE,
                    certSha256 = firstKey?.certificate?.sha256,
                    certSubject = firstKey?.certificate?.subjectCommonName,
                    schemes = res.data.detectedType,
                    success = true,
                    error = null,
                    summary = "${res.data.privateKeyEntries.size} chave(s) privada(s) e ${res.data.entries.size} entrada(s) encontradas.",
                )
            }
            is KeystoreResult.Error -> {
                if (persistCopy) targetFile.delete()
                logOperation(
                    fileName = displayName,
                    packageName = "N/A",
                    type = OperationType.IMPORT_KEYSTORE,
                    certSha256 = null,
                    certSubject = null,
                    schemes = "N/A",
                    success = false,
                    error = res.message,
                    summary = "Falha ao abrir keystore (${res.kind.name}).",
                )
            }
        }
        res
    }

    suspend fun signApk(
        inputApkFile: File,
        inputDisplayName: String,
        credentials: ResolvedSigningCredentials,
        mode: SigningMode,
        expectedOriginalCertSha256: String?,
        enableV1: Boolean,
        enableV2: Boolean,
        enableV3: Boolean,
        enableV4: Boolean,
        isSplit: Boolean = false,
    ): Result<VerificationReport> = withContext(Dispatchers.IO) {
        val outDir = File(context.filesDir, "processed_apks").apply { mkdirs() }
        val baseName = inputDisplayName.removeSuffix(".apk").replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val outFileName = "${baseName}_signed_${System.currentTimeMillis() % 100000}.apk"
        val outFile = File(outDir, outFileName)
        val idsigFile = if (enableV4) File(outDir, "$outFileName.idsig") else null

        val result = ApkSignerEngine.signAndVerify(
            context = context,
            request = SigningRequest(
                inputApkFile = inputApkFile,
                inputDisplayName = inputDisplayName,
                outputApkFile = outFile,
                idsigOutputFile = idsigFile,
                credentials = credentials,
                mode = mode,
                expectedOriginalCertSha256 = expectedOriginalCertSha256,
                enableV1 = enableV1,
                enableV2 = enableV2,
                enableV3 = enableV3,
                enableV4 = enableV4,
            ),
        )

        val opType = if (mode == SigningMode.ORIGINAL_KEY) OperationType.SIGN_ORIGINAL else OperationType.SIGN_CUSTOM

        result.onSuccess { report ->
            if (report.overallPassed) {
                dao.insertProcessedFile(
                    ProcessedFileEntity(
                        displayName = report.outputFileName,
                        localPath = report.outputLocalPath,
                        idsigLocalPath = report.idsigLocalPath,
                        packageName = report.packageName ?: "Desconhecido",
                        versionName = report.versionName ?: "N/D",
                        versionCode = report.versionCode ?: 0L,
                        fileSizeBytes = report.outputFileSizeBytes,
                        certSha256 = report.actualCertSha256.orEmpty(),
                        schemesSummary = report.detectedSchemes.summary(),
                        isSplit = isSplit,
                        signingMode = mode.shortLabel,
                        verified = true,
                    ),
                )
            }
            logOperation(
                fileName = report.outputFileName,
                packageName = report.packageName ?: "Desconhecido",
                type = opType,
                certSha256 = report.actualCertSha256,
                certSubject = credentials.alias,
                schemes = report.detectedSchemes.summary(),
                success = report.overallPassed,
                error = if (report.overallPassed) null else report.errors.firstOrNull(),
                summary = if (report.overallPassed) {
                    "Assinado e verificado em 6 etapas (${report.detectedSchemes.summary()})."
                } else {
                    "Assinatura gerada mas REPROVADA na verificação pós-assinatura."
                },
            )
        }.onFailure { err ->
            outFile.delete()
            idsigFile?.delete()
            logOperation(
                fileName = inputDisplayName,
                packageName = "N/A",
                type = opType,
                certSha256 = null,
                certSubject = credentials.alias,
                schemes = "N/A",
                success = false,
                error = err.message ?: err::class.simpleName,
                summary = "Operação de assinatura falhou antes da conclusão.",
            )
        }
        result
    }

    suspend fun logOperation(
        fileName: String,
        packageName: String,
        type: OperationType,
        certSha256: String?,
        certSubject: String?,
        schemes: String,
        success: Boolean,
        error: String?,
        summary: String,
    ) = withContext(Dispatchers.IO) {
        dao.insertOperation(
            OperationRecordEntity(
                fileName = fileName,
                packageName = packageName,
                operationType = type.name,
                certSha256 = certSha256,
                certSubject = certSubject,
                schemesSummary = schemes,
                success = success,
                errorMessage = error,
                technicalSummary = summary,
            ),
        )
    }

    suspend fun deleteHistoryItem(id: Long) = withContext(Dispatchers.IO) {
        dao.deleteOperation(id)
    }

    suspend fun clearHistory() = withContext(Dispatchers.IO) {
        dao.clearHistory()
    }

    suspend fun deleteProcessedFile(entity: ProcessedFileEntity) = withContext(Dispatchers.IO) {
        deleteIfInsideDir(File(entity.localPath), File(context.filesDir, "processed_apks"))
        entity.idsigLocalPath?.let { deleteIfInsideDir(File(it), File(context.filesDir, "processed_apks")) }
        dao.deleteProcessedFile(entity.id)
    }

    suspend fun deleteSavedKeystore(entity: SavedKeystoreEntity) = withContext(Dispatchers.IO) {
        deleteIfInsideDir(File(entity.localPath), File(context.filesDir, "keystores"))
        dao.deleteKeystore(entity.id)
    }

    suspend fun runDiagnostics(visibleAppsCount: Int): DiagnosticReport = withContext(Dispatchers.IO) {
        val lastErr = dao.getLastErrorMessage()
        DiagnosticsProvider.collect(context, visibleAppsCount, lastErr)
    }

    suspend fun cleanupTempFiles(protectedPaths: Set<String> = emptySet()): Long = withContext(Dispatchers.IO) {
        ApkSignerEngine.cleanupTempWorkDir(context, protectedPaths)
    }

    private fun deleteIfInsideDir(file: File, baseDir: File) {
        runCatching {
            val basePrefix = baseDir.canonicalPath + File.separator
            if (file.canonicalPath.startsWith(basePrefix) && file.exists()) {
                file.delete()
            }
        }
    }

    suspend fun setTheme(theme: ThemePreference) = prefs.setTheme(theme)
    suspend fun setDefaultSchemes(v1: Boolean, v2: Boolean, v3: Boolean, v4: Boolean) =
        prefs.setDefaultSchemes(v1, v2, v3, v4)
    suspend fun setAutoCleanTemp(enabled: Boolean) = prefs.setAutoCleanTemp(enabled)
    suspend fun setShowSystemApps(enabled: Boolean) = prefs.setShowSystemApps(enabled)
}
