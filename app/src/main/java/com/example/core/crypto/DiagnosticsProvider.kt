package com.example.core.crypto

import android.content.Context
import android.os.Build
import android.os.StatFs
import com.example.core.model.DiagnosticCheck
import com.example.core.model.DiagnosticReport
import com.example.core.model.DiagnosticStatus
import java.io.File

object DiagnosticsProvider {

    fun collect(
        context: Context,
        visibleAppCount: Int,
        lastError: String?,
    ): DiagnosticReport {
        val checks = mutableListOf<DiagnosticCheck>()

        // 1. apksig engine
        val apksigOk = ApkAnalyzer.isApksigAvailable()
        checks.add(
            DiagnosticCheck(
                id = "apksig",
                title = "Mecanismo de assinatura (apksig)",
                value = if (apksigOk) "Operacional" else "Indisponível",
                detail = "Biblioteca oficial com.android.tools.build:apksig integrada para assinatura e verificação.",
                status = if (apksigOk) DiagnosticStatus.OK else DiagnosticStatus.ERROR,
            ),
        )

        // 2. BouncyCastle X.509 engine
        val bcOk = KeystoreManager.isBouncyCastleAvailable()
        val bcVersion = KeystoreManager.bouncyCastleVersion()
        checks.add(
            DiagnosticCheck(
                id = "bouncycastle",
                title = "Geração X.509 (BouncyCastle)",
                value = if (bcOk) "v$bcVersion" else "Indisponível",
                detail = "Provedor criptográfico para criação local de pares RSA/EC e certificados autoassinados.",
                status = if (bcOk) DiagnosticStatus.OK else DiagnosticStatus.ERROR,
            ),
        )

        // 3. KeyStore formats
        val pkcs12Ok = KeystoreManager.isKeystoreTypeSupported("PKCS12")
        val jksOk = KeystoreManager.isKeystoreTypeSupported("JKS")
        val bksOk = KeystoreManager.isKeystoreTypeSupported("BKS")
        val ksSummary = buildList {
            if (pkcs12Ok) add("PKCS12")
            if (jksOk) add("JKS")
            if (bksOk) add("BKS")
        }.joinToString(", ").ifBlank { "Nenhum" }
        checks.add(
            DiagnosticCheck(
                id = "keystores",
                title = "Formatos de KeyStore nativos",
                value = ksSummary,
                detail = if (jksOk) {
                    "PKCS12 e JKS disponíveis diretamente neste ambiente."
                } else {
                    "PKCS12 ativo nativamente. O provedor JKS não faz parte deste runtime Android (converta JKS para .p12 se necessário)."
                },
                status = if (pkcs12Ok) DiagnosticStatus.OK else DiagnosticStatus.WARNING,
            ),
        )

        // 4. Schemes supported
        checks.add(
            DiagnosticCheck(
                id = "schemes",
                title = "Esquemas de assinatura suportados",
                value = "v1 · v2 · v3 · v4",
                detail = "Suporte a JAR (v1), APK Signature Scheme v2/v3 e v4 (.idsig) via apksig.",
                status = if (apksigOk) DiagnosticStatus.OK else DiagnosticStatus.ERROR,
            ),
        )

        // 5. Android OS
        checks.add(
            DiagnosticCheck(
                id = "android_os",
                title = "Versão do Android",
                value = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
                detail = "ABIs suportadas: ${Build.SUPPORTED_ABIS.joinToString(", ").ifBlank { "N/D" }}.",
                status = DiagnosticStatus.OK,
            ),
        )

        // 6. Install unknown apps permission
        val canInstall = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(false)
        } else {
            true
        }
        checks.add(
            DiagnosticCheck(
                id = "install_perm",
                title = "Permissão de instalação de APKs",
                value = if (canInstall) "Concedida" else "Não concedida",
                detail = if (canInstall) {
                    "O APK ADV pode abrir o instalador do sistema para APKs assinados."
                } else {
                    "Ative \"Instalar apps desconhecidos\" nas configurações do Android para instalar diretamente."
                },
                status = if (canInstall) DiagnosticStatus.OK else DiagnosticStatus.WARNING,
            ),
        )

        // 7. Package visibility
        checks.add(
            DiagnosticCheck(
                id = "pkg_visibility",
                title = "Visibilidade de pacotes",
                value = "$visibleAppCount apps visíveis",
                detail = "Consultas específicas via <queries> (sem permissão irrestrita QUERY_ALL_PACKAGES).",
                status = DiagnosticStatus.OK,
            ),
        )

        // 8. Storage space
        val freeBytes = runCatching {
            val stat = StatFs(context.filesDir.absolutePath)
            stat.availableBytes
        }.getOrDefault(-1L)
        val storageStatus = when {
            freeBytes < 0 -> DiagnosticStatus.WARNING
            freeBytes < 200L * 1024 * 1024 -> DiagnosticStatus.WARNING
            else -> DiagnosticStatus.OK
        }
        checks.add(
            DiagnosticCheck(
                id = "storage",
                title = "Espaço interno disponível",
                value = if (freeBytes >= 0) ApkSignerEngine.formatBytes(freeBytes) else "Indeterminado",
                detail = "Necessário para cópias temporárias de trabalho durante análise e assinatura.",
                status = storageStatus,
            ),
        )

        // 9. Temp cache usage
        val cacheBytes = listOf(
            File(context.cacheDir, "apk_adv_work"),
            File(context.cacheDir, "apk_adv_exports"),
        ).sumOf { dir ->
            if (dir.exists()) dir.walkTopDown().filter { it.isFile }.sumOf { it.length() } else 0L
        }
        checks.add(
            DiagnosticCheck(
                id = "temp_cache",
                title = "Arquivos temporários em cache",
                value = ApkSignerEngine.formatBytes(cacheBytes),
                detail = "Nenhum arquivo privado ou senha é enviado a servidores externos.",
                status = DiagnosticStatus.OK,
            ),
        )

        // 10. Last processing error
        checks.add(
            DiagnosticCheck(
                id = "last_error",
                title = "Último erro de processamento",
                value = if (lastError.isNullOrBlank()) "Nenhum" else "Registrado",
                detail = lastError ?: "Nenhuma falha recente registrada no histórico local.",
                status = if (lastError.isNullOrBlank()) DiagnosticStatus.OK else DiagnosticStatus.WARNING,
            ),
        )

        return DiagnosticReport(checks = checks)
    }
}
