package com.example.core.model

import android.graphics.drawable.Drawable

enum class ThemePreference(val label: String) {
    SYSTEM("Sistema"),
    DARK("Escuro"),
    LIGHT("Claro"),
}

enum class OperationType(val label: String) {
    ANALYZE_INSTALLED("Análise de app instalado"),
    ANALYZE_APK("Análise de APK"),
    ANALYZE_SPLIT("Análise de APK dividido"),
    SIGN_ORIGINAL("Assinatura (Chave Original)"),
    SIGN_CUSTOM("Assinatura (Personalizada)"),
    VERIFY("Verificação criptográfica"),
    COMPARE("Comparação de assinaturas"),
    CREATE_KEYSTORE("Criação de keystore"),
    IMPORT_KEYSTORE("Importação de keystore"),
    EXPORT("Exportação de APK"),
}

enum class SigningMode(val label: String, val shortLabel: String) {
    ORIGINAL_KEY("Modo A — Chave Original", "Chave Original"),
    CUSTOM_KEY("Modo B — Assinatura Personalizada", "Personalizada"),
}

enum class KeyAlgorithm(val label: String, val jcaName: String, val keySize: Int, val sigAlg: String) {
    RSA_2048("RSA 2048-bit (Padrão)", "RSA", 2048, "SHA256withRSA"),
    RSA_4096("RSA 4096-bit (Alta Segurança)", "RSA", 4096, "SHA256withRSA"),
    EC_P256("EC P-256 (Moderno / Compacto)", "EC", 256, "SHA256withECDSA"),
}

data class SignatureSchemes(
    val v1: Boolean = false,
    val v2: Boolean = false,
    val v3: Boolean = false,
    val v31: Boolean = false,
    val v4: Boolean = false,
) {
    fun activeList(): List<String> = buildList {
        if (v1) add("v1")
        if (v2) add("v2")
        if (v3) add("v3")
        if (v31) add("v3.1")
        if (v4) add("v4")
    }

    fun summary(): String {
        val active = activeList()
        return if (active.isEmpty()) "Nenhum" else active.joinToString(" · ")
    }
}

data class CertificateInfo(
    val sha256: String,
    val sha1: String,
    val md5: String,
    val subjectDn: String,
    val subjectCommonName: String,
    val issuerDn: String,
    val issuerCommonName: String,
    val serialNumberHex: String,
    val signatureAlgorithm: String,
    val publicKeyAlgorithm: String,
    val publicKeySizeBits: Int,
    val publicKeyFingerprintSha256: String,
    val validFromMillis: Long,
    val validUntilMillis: Long,
    val version: Int,
    val isSelfSigned: Boolean,
    val isExpired: Boolean,
    val isNotYetValid: Boolean,
    val derBytes: ByteArray = ByteArray(0),
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CertificateInfo) return false
        return sha256 == other.sha256 && serialNumberHex == other.serialNumberHex && subjectDn == other.subjectDn
    }

    override fun hashCode(): Int = 31 * sha256.hashCode() + serialNumberHex.hashCode()
}

data class InstalledAppInfo(
    val appName: String,
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val firstInstallTimeMillis: Long,
    val lastUpdateTimeMillis: Long,
    val sourceDir: String,
    val splitSourceDirs: List<String>,
    val nativeLibraryDir: String?,
    val detectedAbis: List<String>,
    val apkSizeBytes: Long,
    val isSystemApp: Boolean,
    val minSdk: Int,
    val targetSdk: Int,
    val certificates: List<CertificateInfo>,
    val schemes: SignatureSchemes,
    val icon: Drawable? = null,
    val hasMultipleSigners: Boolean = false,
)

enum class SplitRole(val label: String) {
    STANDALONE("APK Completo"),
    BASE("Base (base.apk)"),
    ABI("Split de Arquitetura (ABI)"),
    DENSITY("Split de Densidade (DPI)"),
    LANGUAGE("Split de Idioma"),
    FEATURE("Split de Recurso"),
    UNKNOWN_SPLIT("Split Desconhecido"),
}

data class ApkAnalysisResult(
    val displayName: String,
    val localPath: String,
    val fileSizeBytes: Long,
    val packageName: String?,
    val appLabel: String?,
    val versionName: String?,
    val versionCode: Long?,
    val minSdk: Int?,
    val targetSdk: Int?,
    val abis: List<String>,
    val dexCount: Int,
    val entryCount: Int,
    val hasAndroidManifest: Boolean,
    val hasResourcesArsc: Boolean,
    val hasV1MetaInfFiles: Boolean,
    val isSplit: Boolean,
    val splitRole: SplitRole,
    val certificates: List<CertificateInfo>,
    val schemes: SignatureSchemes,
    val isCryptographicallyVerified: Boolean,
    val isStructurallyValid: Boolean,
    val isCorrupted: Boolean,
    val isAndroidParseable: Boolean,
    val hasIdsigCompanion: Boolean,
    val compatibilityNotes: List<String>,
    val verificationErrors: List<String>,
    val verificationWarnings: List<String>,
    val analyzedAtMillis: Long = System.currentTimeMillis(),
)

data class KeystoreEntryInfo(
    val alias: String,
    val hasPrivateKey: Boolean,
    val certificate: CertificateInfo?,
)

data class LoadedKeystoreInfo(
    val displayName: String,
    val localPath: String,
    val detectedType: String,
    val entries: List<KeystoreEntryInfo>,
) {
    val privateKeyEntries: List<KeystoreEntryInfo>
        get() = entries.filter { it.hasPrivateKey }
}

data class VerificationStepResult(
    val stepNumber: Int,
    val title: String,
    val passed: Boolean,
    val detail: String,
)

data class VerificationReport(
    val overallPassed: Boolean,
    val outputFileName: String,
    val outputLocalPath: String,
    val idsigLocalPath: String?,
    val outputFileSizeBytes: Long,
    val expectedCertSha256: String?,
    val actualCertSha256: String?,
    val detectedSchemes: SignatureSchemes,
    val packageName: String?,
    val versionName: String?,
    val versionCode: Long?,
    val steps: List<VerificationStepResult>,
    val errors: List<String>,
    val warnings: List<String>,
    val technicalReportText: String,
    val verifiedAtMillis: Long = System.currentTimeMillis(),
)

data class SigningBatchItemResult(
    val sourceDisplayName: String,
    val report: VerificationReport?,
    val errorMessage: String?,
) {
    val succeeded: Boolean get() = report?.overallPassed == true && errorMessage == null
}

enum class ComparisonVerdict(val label: String) {
    MATCH("Correspondente"),
    DIFFERENT("Diferente"),
    UNVERIFIABLE("Não foi possível verificar"),
}

data class ComparisonResult(
    val verdict: ComparisonVerdict,
    val sourceALabel: String,
    val sourceBLabel: String,
    val certA: CertificateInfo?,
    val certB: CertificateInfo?,
    val explanation: String,
    val sameSubjectButDifferentKey: Boolean,
    val comparedAtMillis: Long = System.currentTimeMillis(),
)

data class DiagnosticCheck(
    val id: String,
    val title: String,
    val value: String,
    val detail: String,
    val status: DiagnosticStatus,
)

enum class DiagnosticStatus {
    OK,
    WARNING,
    ERROR,
}

data class DiagnosticReport(
    val checks: List<DiagnosticCheck>,
    val generatedAtMillis: Long = System.currentTimeMillis(),
)

sealed interface UiState<out T> {
    data object Idle : UiState<Nothing>
    data class Loading(val message: String) : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
