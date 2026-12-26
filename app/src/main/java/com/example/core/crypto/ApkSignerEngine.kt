package com.example.core.crypto

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.android.apksig.ApkSigner
import com.android.apksig.ApkVerifier
import com.example.core.model.SignatureSchemes
import com.example.core.model.SigningMode
import com.example.core.model.VerificationReport
import com.example.core.model.VerificationStepResult
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipFile

data class SigningRequest(
    val inputApkFile: File,
    val inputDisplayName: String,
    val outputApkFile: File,
    val idsigOutputFile: File? = null,
    val credentials: ResolvedSigningCredentials,
    val mode: SigningMode,
    val expectedOriginalCertSha256: String? = null,
    val enableV1: Boolean = true,
    val enableV2: Boolean = true,
    val enableV3: Boolean = true,
    val enableV4: Boolean = false,
    val minSdkVersion: Int = 24,
)

object ApkSignerEngine {

    /**
     * Signs a copy of the APK using Android apksig and immediately runs the mandatory
     * 6-step post-signing verification. Never reports success if any step fails.
     */
    fun signAndVerify(
        context: Context?,
        request: SigningRequest,
    ): Result<VerificationReport> {
        if (!request.inputApkFile.exists() || request.inputApkFile.length() == 0L) {
            return Result.failure(IllegalArgumentException("O arquivo APK de entrada não existe ou está vazio."))
        }
        if (!request.enableV1 && !request.enableV2 && !request.enableV3) {
            return Result.failure(IllegalArgumentException("Selecione ao menos um esquema de assinatura (v1, v2 ou v3)."))
        }
        if (request.enableV4 && !request.enableV2 && !request.enableV3) {
            return Result.failure(IllegalArgumentException("O esquema v4 requer que v2 ou v3 também esteja habilitado."))
        }

        // Pre-check ZIP structural validity before signing
        val preCheck = runCatching {
            ZipFile(request.inputApkFile).use { zip ->
                if (zip.getEntry("AndroidManifest.xml") == null) {
                    error("O arquivo selecionado não contém AndroidManifest.xml.")
                }
            }
        }
        if (preCheck.isFailure) {
            return Result.failure(
                IllegalArgumentException(
                    "APK de entrada inválido ou corrompido: ${preCheck.exceptionOrNull()?.message}",
                ),
            )
        }

        val signerCertInfo = CertificateExtractor.fromX509(request.credentials.certificateChain.first())

        // MODE A strict verification: expected original certificate must match selected private key cert
        if (request.mode == SigningMode.ORIGINAL_KEY) {
            val expectedRaw = request.expectedOriginalCertSha256.orEmpty()
            if (expectedRaw.isBlank()) {
                return Result.failure(
                    IllegalStateException(
                        "No Modo A (Chave Original), informe ou selecione o aplicativo/APK original de referência para validar se a chave privada corresponde ao certificado esperado.",
                    ),
                )
            }
            val expectedNorm = CertificateExtractor.normalizeFingerprint(expectedRaw)
            val keyNorm = CertificateExtractor.normalizeFingerprint(signerCertInfo.sha256)
            if (expectedNorm != keyNorm) {
                return Result.failure(
                    SecurityException(
                        "A chave privada selecionada NÃO corresponde ao certificado original esperado.\n" +
                            "Esperado: ${expectedRaw.take(23)}…\n" +
                            "Fornecido: ${signerCertInfo.sha256.take(23)}…\n" +
                            "Não é possível reproduzir a assinatura original apenas copiando o certificado público.",
                    ),
                )
            }
        }

        // Work on an isolated temp file so output is only finalized after atomic write
        val workDir = request.outputApkFile.parentFile ?: File(System.getProperty("java.io.tmpdir") ?: ".")
        workDir.mkdirs()
        val tempUnsignedCopy = File(workDir, "src_${System.nanoTime()}.apk")
        val tempSignedOut = File(workDir, "tmp_signed_${System.nanoTime()}.apk")
        val tempIdsig = if (request.enableV4) {
            request.idsigOutputFile ?: File(workDir, "${request.outputApkFile.name}.idsig")
        } else {
            null
        }

        try {
            request.inputApkFile.copyTo(tempUnsignedCopy, overwrite = true)

            val signerConfig = ApkSigner.SignerConfig.Builder(
                request.credentials.alias,
                request.credentials.privateKey,
                request.credentials.certificateChain,
            ).build()

            val effectiveSignerMinSdk = if (request.enableV1) {
                minOf(request.minSdkVersion.coerceAtLeast(1), 21)
            } else {
                request.minSdkVersion.coerceAtLeast(24)
            }

            val signerBuilder = ApkSigner.Builder(listOf(signerConfig))
                .setInputApk(tempUnsignedCopy)
                .setOutputApk(tempSignedOut)
                .setV1SigningEnabled(request.enableV1)
                .setV2SigningEnabled(request.enableV2)
                .setV3SigningEnabled(request.enableV3)
                .setV4SigningEnabled(request.enableV4)
                .setMinSdkVersion(effectiveSignerMinSdk)
                .setOtherSignersSignaturesPreserved(false)
                .setCreatedBy("APK ADV")

            if (request.enableV4 && tempIdsig != null) {
                signerBuilder.setV4SignatureOutputFile(tempIdsig)
            }

            signerBuilder.build().sign()

            if (!tempSignedOut.exists() || tempSignedOut.length() == 0L) {
                return Result.failure(IllegalStateException("O mecanismo apksig não gerou o arquivo APK de saída."))
            }

            // Atomic move/copy to target output path
            if (request.outputApkFile.exists()) request.outputApkFile.delete()
            if (!tempSignedOut.renameTo(request.outputApkFile)) {
                tempSignedOut.copyTo(request.outputApkFile, overwrite = true)
                tempSignedOut.delete()
            }

            // MANDATORY 6-STEP POST-SIGN VERIFICATION
            val report = verifySignedApk(
                context = context,
                signedApkFile = request.outputApkFile,
                outputDisplayName = request.outputApkFile.name,
                idsigFile = tempIdsig?.takeIf { it.exists() },
                expectedCertSha256 = signerCertInfo.sha256,
                expectedSchemes = SignatureSchemes(
                    v1 = request.enableV1,
                    v2 = request.enableV2,
                    v3 = request.enableV3,
                    v4 = request.enableV4,
                ),
            )
            // Security safeguard: NEVER leave an unverified signed APK or .idsig on disk
            if (!report.overallPassed) {
                runCatching { request.outputApkFile.delete() }
                tempIdsig?.let { runCatching { it.delete() } }
                return Result.success(
                    report.copy(outputLocalPath = "", idsigLocalPath = null),
                )
            }
            return Result.success(report)
        } catch (e: Exception) {
            runCatching { request.outputApkFile.delete() }
            tempIdsig?.let { runCatching { it.delete() } }
            return Result.failure(e)
        } finally {
            tempUnsignedCopy.delete()
            tempSignedOut.delete()
        }
    }

    @Suppress("DEPRECATION")
    fun verifySignedApk(
        context: Context?,
        signedApkFile: File,
        outputDisplayName: String = signedApkFile.name,
        idsigFile: File? = null,
        expectedCertSha256: String? = null,
        expectedSchemes: SignatureSchemes? = null,
    ): VerificationReport {
        val steps = mutableListOf<VerificationStepResult>()
        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        // STEP 1: Cryptographic signature verification via ApkVerifier
        var cryptoVerified = false
        var actualSchemes = SignatureSchemes()
        var actualCertSha256: String? = null

        try {
            val builder = ApkVerifier.Builder(signedApkFile)
            // Use API 21 as check floor so apksig verifies v1 (API < 24) alongside v2, v3, and v4
            builder.setMinCheckedPlatformVersion(21)
            if (idsigFile != null && idsigFile.exists()) {
                builder.setV4SignatureFile(idsigFile)
            }
            val result = builder.build().verify()
            cryptoVerified = result.isVerified
            actualSchemes = SignatureSchemes(
                v1 = result.isVerifiedUsingV1Scheme,
                v2 = result.isVerifiedUsingV2Scheme,
                v3 = result.isVerifiedUsingV3Scheme,
                v31 = result.isVerifiedUsingV31Scheme,
                v4 = result.isVerifiedUsingV4Scheme,
            )
            result.signerCertificates.firstOrNull()?.let { cert ->
                actualCertSha256 = CertificateExtractor.fromX509(cert).sha256
            }
            result.errors.forEach { errors.add(it.toString()) }
            result.warnings.forEach { warnings.add(it.toString()) }

            steps.add(
                VerificationStepResult(
                    stepNumber = 1,
                    title = "Verificação criptográfica da assinatura",
                    passed = cryptoVerified,
                    detail = if (cryptoVerified) {
                        "Assinatura validada com sucesso via Android apksig."
                    } else {
                        "Falha na validação: ${errors.firstOrNull() ?: "assinatura inválida"}."
                    },
                ),
            )
        } catch (e: Exception) {
            errors.add("Erro ao verificar assinatura: ${e.message}")
            steps.add(
                VerificationStepResult(
                    stepNumber = 1,
                    title = "Verificação criptográfica da assinatura",
                    passed = false,
                    detail = e.message ?: "Erro inesperado na verificação.",
                ),
            )
        }

        // STEP 2: Confirm used certificate
        val certMatches = if (!expectedCertSha256.isNullOrBlank() && !actualCertSha256.isNullOrBlank()) {
            CertificateExtractor.normalizeFingerprint(expectedCertSha256) ==
                CertificateExtractor.normalizeFingerprint(actualCertSha256)
        } else {
            actualCertSha256 != null
        }
        steps.add(
            VerificationStepResult(
                stepNumber = 2,
                title = "Conferência do certificado utilizado",
                passed = certMatches,
                detail = if (certMatches) {
                    "SHA-256 confirmado: ${actualCertSha256?.take(23)}…"
                } else {
                    "Divergência de certificado! Esperado: ${expectedCertSha256?.take(17)}… / Encontrado: ${actualCertSha256?.take(17) ?: "nenhum"}."
                },
            ),
        )
        if (!certMatches) {
            errors.add("O certificado gravado no APK final não corresponde à chave selecionada.")
        }

        // STEP 3: File / ZIP structural integrity
        var zipValid = false
        var zipDetail = ""
        try {
            ZipFile(signedApkFile).use { zip ->
                val count = zip.size()
                val manifest = zip.getEntry("AndroidManifest.xml")
                if (count > 0 && manifest != null) {
                    zipValid = true
                    zipDetail = "Arquivo ZIP íntegro ($count entradas, AndroidManifest.xml presente)."
                } else {
                    zipDetail = "Arquivo ZIP sem AndroidManifest.xml ou vazio."
                }
            }
        } catch (e: Exception) {
            zipDetail = "Falha de integridade ZIP: ${e.message}"
        }
        steps.add(
            VerificationStepResult(
                stepNumber = 3,
                title = "Integridade estrutural do arquivo",
                passed = zipValid,
                detail = zipDetail,
            ),
        )
        if (!zipValid) errors.add(zipDetail)

        // STEP 4: Confirm active signature schemes
        val schemesOk = if (expectedSchemes != null) {
            val missing = buildList {
                if (expectedSchemes.v1 && !actualSchemes.v1) add("v1")
                if (expectedSchemes.v2 && !actualSchemes.v2) add("v2")
                if (expectedSchemes.v3 && !actualSchemes.v3) add("v3")
                if (expectedSchemes.v4 && !actualSchemes.v4) add("v4")
            }
            if (missing.isEmpty()) {
                steps.add(
                    VerificationStepResult(
                        stepNumber = 4,
                        title = "Confirmação dos esquemas de assinatura",
                        passed = true,
                        detail = "Esquemas ativos verificados: ${actualSchemes.summary()}.",
                    ),
                )
                true
            } else {
                val msg = "Esquemas esperados não verificados: ${missing.joinToString(", ")}. Ativos: ${actualSchemes.summary()}."
                steps.add(
                    VerificationStepResult(
                        stepNumber = 4,
                        title = "Confirmação dos esquemas de assinatura",
                        passed = false,
                        detail = msg,
                    ),
                )
                errors.add(msg)
                false
            }
        } else {
            val any = actualSchemes.activeList().isNotEmpty()
            steps.add(
                VerificationStepResult(
                    stepNumber = 4,
                    title = "Confirmação dos esquemas de assinatura",
                    passed = any,
                    detail = if (any) "Esquemas detectados: ${actualSchemes.summary()}." else "Nenhum esquema válido encontrado.",
                ),
            )
            any
        }

        // STEP 5: Android PackageManager parseability check
        var pkgName: String? = null
        var verName: String? = null
        var verCode: Long? = null
        val parseStepPassed: Boolean
        if (context != null) {
            val pm = context.packageManager
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                PackageManager.GET_SIGNING_CERTIFICATES
            } else {
                PackageManager.GET_SIGNATURES
            }
            val pi = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageArchiveInfo(
                        signedApkFile.absolutePath,
                        PackageManager.PackageInfoFlags.of(flags.toLong()),
                    )
                } else {
                    pm.getPackageArchiveInfo(signedApkFile.absolutePath, flags)
                }
            }.getOrNull()
            if (pi != null) {
                pkgName = pi.packageName
                verName = pi.versionName
                verCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) pi.longVersionCode else pi.versionCode.toLong()
                parseStepPassed = true
                steps.add(
                    VerificationStepResult(
                        stepNumber = 5,
                        title = "Leitura pelo Android PackageManager",
                        passed = true,
                        detail = "Interpretado com sucesso: ${pi.packageName} (${verName ?: "N/D"}).",
                    ),
                )
            } else {
                parseStepPassed = false
                val msg = "O Android PackageManager não conseguiu interpretar o APK gerado."
                steps.add(
                    VerificationStepResult(
                        stepNumber = 5,
                        title = "Leitura pelo Android PackageManager",
                        passed = false,
                        detail = msg,
                    ),
                )
                errors.add(msg)
            }
        } else {
            parseStepPassed = zipValid
            steps.add(
                VerificationStepResult(
                    stepNumber = 5,
                    title = "Leitura estrutural do pacote (JVM)",
                    passed = parseStepPassed,
                    detail = "PackageManager indisponível em execução JVM pura; integridade ZIP usada como validação.",
                ),
            )
        }

        val overall = cryptoVerified && certMatches && zipValid && schemesOk && parseStepPassed

        // STEP 6: Technical report generation
        val reportText = buildTechnicalReport(
            fileName = outputDisplayName,
            fileSize = signedApkFile.length(),
            overallPassed = overall,
            pkgName = pkgName,
            versionName = verName,
            versionCode = verCode,
            certSha256 = actualCertSha256,
            schemes = actualSchemes,
            steps = steps,
            errors = errors,
            warnings = warnings,
        )
        steps.add(
            VerificationStepResult(
                stepNumber = 6,
                title = "Geração do relatório técnico",
                passed = true,
                detail = if (overall) {
                    "Relatório concluído — todas as verificações aprovadas."
                } else {
                    "Relatório concluído com ${errors.size} falha(s) crítica(s)."
                },
            ),
        )

        return VerificationReport(
            overallPassed = overall,
            outputFileName = outputDisplayName,
            outputLocalPath = signedApkFile.absolutePath,
            idsigLocalPath = idsigFile?.absolutePath,
            outputFileSizeBytes = signedApkFile.length(),
            expectedCertSha256 = expectedCertSha256,
            actualCertSha256 = actualCertSha256,
            detectedSchemes = actualSchemes,
            packageName = pkgName,
            versionName = verName,
            versionCode = verCode,
            steps = steps,
            errors = errors,
            warnings = warnings,
            technicalReportText = reportText,
        )
    }

    private fun buildTechnicalReport(
        fileName: String,
        fileSize: Long,
        overallPassed: Boolean,
        pkgName: String?,
        versionName: String?,
        versionCode: Long?,
        certSha256: String?,
        schemes: SignatureSchemes,
        steps: List<VerificationStepResult>,
        errors: List<String>,
        warnings: List<String>,
    ): String = buildString {
        val dateStr = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.forLanguageTag("pt-BR")).format(Date())
        appendLine("═══ RELATÓRIO TÉCNICO APK ADV ═══")
        appendLine("Data: $dateStr")
        appendLine("Arquivo: $fileName (${formatBytes(fileSize)})")
        appendLine("Status Final: ${if (overallPassed) "APROVADO" else "REPROVADO"}")
        if (pkgName != null) appendLine("Pacote: $pkgName")
        if (versionName != null || versionCode != null) appendLine("Versão: ${versionName ?: "N/D"} (${versionCode ?: "N/D"})")
        appendLine("Esquemas verificados: ${schemes.summary()}")
        appendLine("SHA-256 do certificado: ${certSha256 ?: "N/D"}")
        appendLine()
        appendLine("Etapas:")
        steps.forEach { step ->
            val mark = if (step.passed) "[OK]" else "[FALHA]"
            appendLine("  ${step.stepNumber}. $mark ${step.title} — ${step.detail}")
        }
        if (warnings.isNotEmpty()) {
            appendLine()
            appendLine("Avisos (${warnings.size}):")
            warnings.forEach { appendLine("  • $it") }
        }
        if (errors.isNotEmpty()) {
            appendLine()
            appendLine("Erros (${errors.size}):")
            errors.forEach { appendLine("  • $it") }
        }
        appendLine()
        appendLine("Nota de compatibilidade Android:")
        appendLine("Uma assinatura criptograficamente válida não garante atualização sobre um app existente caso o certificado difira da assinatura instalada.")
    }

    fun cleanupTempWorkDir(context: Context, protectedPaths: Set<String> = emptySet()): Long {
        val dirs = listOf(
            File(context.cacheDir, "apk_adv_work"),
            File(context.cacheDir, "apk_adv_exports"),
        )
        val canonicalProtected = protectedPaths.mapNotNull { runCatching { File(it).canonicalPath }.getOrNull() }.toSet()
        var freed = 0L
        dirs.forEach { dir ->
            if (dir.exists()) {
                dir.walkBottomUp().forEach { f ->
                    if (f.isFile) {
                        val cp = runCatching { f.canonicalPath }.getOrNull()
                        if (cp == null || cp !in canonicalProtected) {
                            val len = f.length()
                            if (f.delete()) freed += len
                        }
                    }
                }
                if (dir.listFiles().isNullOrEmpty()) dir.delete()
            }
        }
        return freed
    }

    fun formatBytes(bytes: Long): String {
        val locale = Locale.forLanguageTag("pt-BR")
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(locale, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(locale, "%.2f MB", mb)
        val gb = mb / 1024.0
        return String.format(locale, "%.2f GB", gb)
    }
}
