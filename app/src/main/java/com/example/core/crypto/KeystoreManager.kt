package com.example.core.crypto

import com.example.core.model.KeyAlgorithm
import com.example.core.model.KeystoreEntryInfo
import com.example.core.model.LoadedKeystoreInfo
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.cert.Certificate
import java.security.cert.X509Certificate
import java.util.Date

sealed class KeystoreResult<out T> {
    data class Success<T>(val data: T) : KeystoreResult<T>()
    data class Error(val kind: ErrorKind, val message: String) : KeystoreResult<Nothing>()

    enum class ErrorKind {
        WRONG_PASSWORD,
        CORRUPTED_OR_INVALID,
        UNSUPPORTED_FORMAT,
        NO_PRIVATE_KEY,
        ALIAS_NOT_FOUND,
        IO_ERROR,
    }
}

data class ResolvedSigningCredentials(
    val privateKey: PrivateKey,
    val certificateChain: List<X509Certificate>,
    val alias: String,
    val keystoreType: String,
)

object KeystoreManager {

    private val bcProvider: BouncyCastleProvider by lazy { BouncyCastleProvider() }

    fun getBouncyCastleProvider(): BouncyCastleProvider = bcProvider

    fun isKeystoreTypeSupported(type: String): Boolean =
        runCatching { KeyStore.getInstance(type) }.isSuccess

    fun isBouncyCastleAvailable(): Boolean = runCatching {
        bcProvider.name.isNotBlank() && bcProvider.info.isNotBlank()
    }.getOrDefault(false)

    @Suppress("DEPRECATION")
    fun bouncyCastleVersion(): String = runCatching {
        bcProvider.version.toString()
    }.getOrDefault("N/D")

    fun loadKeystoreInfo(
        file: File,
        displayName: String,
        password: CharArray,
        preferredType: String? = null,
    ): KeystoreResult<LoadedKeystoreInfo> {
        if (!file.exists() || file.length() == 0L) {
            return KeystoreResult.Error(
                KeystoreResult.ErrorKind.CORRUPTED_OR_INVALID,
                "O arquivo de keystore está vazio ou não foi encontrado.",
            )
        }

        val candidates = buildTypeCandidates(displayName, preferredType)
        var passwordErrorSeen = false
        var unsupportedJks = false
        var lastError: Throwable? = null

        for (type in candidates) {
            val ksResult = tryOpenKeyStore(file, type, password)
            if (ksResult.isSuccess) {
                val (ks, actualType) = ksResult.getOrThrow()
                val entries = mutableListOf<KeystoreEntryInfo>()
                val aliases = ks.aliases()
                while (aliases.hasMoreElements()) {
                    val alias = aliases.nextElement()
                    val isKey = runCatching { ks.isKeyEntry(alias) }.getOrDefault(false)
                    val cert = runCatching { ks.getCertificate(alias) as? X509Certificate }.getOrNull()
                    entries.add(
                        KeystoreEntryInfo(
                            alias = alias,
                            hasPrivateKey = isKey,
                            certificate = cert?.let { CertificateExtractor.fromX509(it) },
                        ),
                    )
                }
                if (entries.isEmpty()) {
                    return KeystoreResult.Error(
                        KeystoreResult.ErrorKind.CORRUPTED_OR_INVALID,
                        "O keystore foi aberto, mas não contém nenhuma entrada ou certificado.",
                    )
                }
                return KeystoreResult.Success(
                    LoadedKeystoreInfo(
                        displayName = displayName,
                        localPath = file.absolutePath,
                        detectedType = actualType,
                        entries = entries,
                    ),
                )
            } else {
                val err = ksResult.exceptionOrNull()
                lastError = err
                if (err != null && isPasswordException(err)) {
                    passwordErrorSeen = true
                }
                if (type.equals("JKS", ignoreCase = true) && err is java.security.KeyStoreException) {
                    unsupportedJks = true
                }
            }
        }

        return when {
            passwordErrorSeen -> KeystoreResult.Error(
                KeystoreResult.ErrorKind.WRONG_PASSWORD,
                "Senha do keystore incorreta ou arquivo adulterado.",
            )
            unsupportedJks && !isKeystoreTypeSupported("JKS") -> KeystoreResult.Error(
                KeystoreResult.ErrorKind.UNSUPPORTED_FORMAT,
                "Este ambiente Android não inclui o provedor nativo JKS. Converta o keystore autorizado para PKCS12 (.p12/.pfx) usando:\nkeytool -importkeystore -srckeystore app.jks -destkeystore app.p12 -deststoretype PKCS12",
            )
            else -> KeystoreResult.Error(
                KeystoreResult.ErrorKind.CORRUPTED_OR_INVALID,
                "Não foi possível ler o keystore (${lastError?.message ?: "formato inválido ou arquivo corrompido"}). Aceito: PKCS12 (.p12/.pfx) e JKS (.jks).",
            )
        }
    }

    fun resolveCredentials(
        file: File,
        displayName: String,
        keystorePassword: CharArray,
        alias: String,
        keyPassword: CharArray,
        preferredType: String? = null,
    ): KeystoreResult<ResolvedSigningCredentials> {
        val candidates = buildTypeCandidates(displayName, preferredType)
        var passwordErrorSeen = false
        var unsupportedJks = false
        var lastError: Throwable? = null

        for (type in candidates) {
            val ksResult = tryOpenKeyStore(file, type, keystorePassword)
            if (ksResult.isSuccess) {
                val (ks, actualType) = ksResult.getOrThrow()
                if (!ks.containsAlias(alias)) {
                    return KeystoreResult.Error(
                        KeystoreResult.ErrorKind.ALIAS_NOT_FOUND,
                        "O alias \"$alias\" não foi encontrado no keystore.",
                    )
                }
                if (!ks.isKeyEntry(alias)) {
                    return KeystoreResult.Error(
                        KeystoreResult.ErrorKind.NO_PRIVATE_KEY,
                        "A entrada \"$alias\" contém apenas certificado público, sem chave privada. Não é possível assinar um APK apenas com o certificado público.",
                    )
                }
                val effectiveKeyPass = if (keyPassword.isEmpty()) keystorePassword else keyPassword
                val key = try {
                    ks.getKey(alias, effectiveKeyPass) as? PrivateKey
                } catch (e: Exception) {
                    return KeystoreResult.Error(
                        KeystoreResult.ErrorKind.WRONG_PASSWORD,
                        "Senha da chave privada incorreta para o alias \"$alias\".",
                    )
                } ?: return KeystoreResult.Error(
                    KeystoreResult.ErrorKind.NO_PRIVATE_KEY,
                    "O alias \"$alias\" não possui uma chave privada utilizável.",
                )

                val chain = ks.getCertificateChain(alias)
                    ?.mapNotNull { it as? X509Certificate }
                    .orEmpty()
                if (chain.isEmpty()) {
                    val single = ks.getCertificate(alias) as? X509Certificate
                    if (single == null) {
                        return KeystoreResult.Error(
                            KeystoreResult.ErrorKind.CORRUPTED_OR_INVALID,
                            "Nenhum certificado X.509 associado ao alias \"$alias\".",
                        )
                    }
                    return KeystoreResult.Success(
                        ResolvedSigningCredentials(key, listOf(single), alias, actualType),
                    )
                }
                return KeystoreResult.Success(
                    ResolvedSigningCredentials(key, chain, alias, actualType),
                )
            } else {
                val err = ksResult.exceptionOrNull()
                lastError = err
                if (err != null && isPasswordException(err)) {
                    passwordErrorSeen = true
                }
                if (type.equals("JKS", ignoreCase = true) && err is java.security.KeyStoreException) {
                    unsupportedJks = true
                }
            }
        }

        return when {
            passwordErrorSeen -> KeystoreResult.Error(
                KeystoreResult.ErrorKind.WRONG_PASSWORD,
                "Senha do keystore incorreta.",
            )
            unsupportedJks && !isKeystoreTypeSupported("JKS") -> KeystoreResult.Error(
                KeystoreResult.ErrorKind.UNSUPPORTED_FORMAT,
                "Provedor JKS indisponível neste dispositivo. Converta para PKCS12 (.p12) para assinar localmente.",
            )
            else -> KeystoreResult.Error(
                KeystoreResult.ErrorKind.CORRUPTED_OR_INVALID,
                "Falha ao abrir o keystore: ${lastError?.message ?: "arquivo inválido"}.",
            )
        }
    }

    fun createKeystore(
        outputFile: File,
        displayName: String,
        alias: String,
        storePassword: CharArray,
        keyPassword: CharArray,
        commonName: String,
        organization: String,
        organizationalUnit: String = "",
        locality: String = "",
        state: String = "",
        country: String = "BR",
        validityDays: Int = 9125, // ~25 years standard Android release validity
        algorithm: KeyAlgorithm = KeyAlgorithm.RSA_2048,
        keystoreType: String = "PKCS12",
    ): KeystoreResult<LoadedKeystoreInfo> {
        if (alias.isBlank()) {
            return KeystoreResult.Error(KeystoreResult.ErrorKind.IO_ERROR, "O alias da chave é obrigatório.")
        }
        if (storePassword.size < 6) {
            return KeystoreResult.Error(KeystoreResult.ErrorKind.WRONG_PASSWORD, "Use uma senha com pelo menos 6 caracteres.")
        }
        if (commonName.isBlank()) {
            return KeystoreResult.Error(KeystoreResult.ErrorKind.IO_ERROR, "O nome comum (CN) do certificado é obrigatório.")
        }
        if (validityDays < 1) {
            return KeystoreResult.Error(KeystoreResult.ErrorKind.IO_ERROR, "A validade deve ser de pelo menos 1 dia.")
        }

        return try {
            val keyPairGen = KeyPairGenerator.getInstance(algorithm.jcaName, bcProvider)
            keyPairGen.initialize(algorithm.keySize, SecureRandom())
            val keyPair = keyPairGen.generateKeyPair()

            val dnParts = buildList {
                add("CN=${escapeRdn(commonName.trim())}")
                if (organizationalUnit.isNotBlank()) add("OU=${escapeRdn(organizationalUnit.trim())}")
                if (organization.isNotBlank()) add("O=${escapeRdn(organization.trim())}")
                if (locality.isNotBlank()) add("L=${escapeRdn(locality.trim())}")
                if (state.isNotBlank()) add("ST=${escapeRdn(state.trim())}")
                if (country.isNotBlank()) add("C=${escapeRdn(country.trim().take(2).uppercase())}")
            }
            val x500Name = X500Name(dnParts.joinToString(", "))
            val now = System.currentTimeMillis()
            val notBefore = Date(now - 60_000L) // small clock-skew buffer
            val notAfter = Date(now + validityDays.toLong() * 86_400_000L)
            val serial = BigInteger(128, SecureRandom()).abs().max(BigInteger.ONE)

            val certBuilder = JcaX509v3CertificateBuilder(
                x500Name,
                serial,
                notBefore,
                notAfter,
                x500Name,
                keyPair.public,
            )
            val signer = JcaContentSignerBuilder(algorithm.sigAlg)
                .setProvider(bcProvider)
                .build(keyPair.private)
            val x509Cert = JcaX509CertificateConverter()
                .setProvider(bcProvider)
                .getCertificate(certBuilder.build(signer))

            val resolvedType = keystoreType.uppercase()
            val ks = try {
                if (resolvedType == "PKCS12") {
                    KeyStore.getInstance("PKCS12")
                } else {
                    KeyStore.getInstance(resolvedType)
                }
            } catch (e: Exception) {
                return KeystoreResult.Error(
                    KeystoreResult.ErrorKind.UNSUPPORTED_FORMAT,
                    "Formato $resolvedType não suportado neste ambiente Android. Use PKCS12 (.p12).",
                )
            }

            ks.load(null, storePassword)
            val effectiveKeyPass = if (keyPassword.isEmpty()) storePassword else keyPassword
            ks.setKeyEntry(alias.trim(), keyPair.private, effectiveKeyPass, arrayOf<Certificate>(x509Cert))

            outputFile.parentFile?.mkdirs()
            FileOutputStream(outputFile).use { fos ->
                ks.store(fos, storePassword)
            }

            val certInfo = CertificateExtractor.fromX509(x509Cert)
            KeystoreResult.Success(
                LoadedKeystoreInfo(
                    displayName = displayName,
                    localPath = outputFile.absolutePath,
                    detectedType = resolvedType,
                    entries = listOf(
                        KeystoreEntryInfo(
                            alias = alias.trim(),
                            hasPrivateKey = true,
                            certificate = certInfo,
                        ),
                    ),
                ),
            )
        } catch (e: Exception) {
            KeystoreResult.Error(
                KeystoreResult.ErrorKind.IO_ERROR,
                "Erro ao gerar keystore: ${e.message ?: e::class.simpleName}",
            )
        }
    }

    private fun tryOpenKeyStore(
        file: File,
        type: String,
        password: CharArray,
    ): Result<Pair<KeyStore, String>> = runCatching {
        val ks = KeyStore.getInstance(type)
        FileInputStream(file).use { fis ->
            ks.load(fis, password)
        }
        ks to type
    }

    private fun buildTypeCandidates(displayName: String, preferredType: String?): List<String> {
        val lower = displayName.lowercase()
        val list = mutableListOf<String>()
        if (!preferredType.isNullOrBlank()) list.add(preferredType.uppercase())
        when {
            lower.endsWith(".jks") || lower.endsWith(".keystore") -> {
                list.add("JKS")
                list.add("PKCS12")
            }
            lower.endsWith(".p12") || lower.endsWith(".pfx") -> {
                list.add("PKCS12")
                list.add("JKS")
            }
            lower.endsWith(".bks") -> {
                list.add("BKS")
                list.add("PKCS12")
            }
            else -> {
                list.add("PKCS12")
                list.add("JKS")
            }
        }
        return list.distinct()
    }

    private fun isPasswordException(error: Throwable): Boolean {
        val msg = (error.message.orEmpty() + " " + (error.cause?.message.orEmpty())).lowercase()
        return error is java.security.UnrecoverableKeyException ||
            error is java.security.UnrecoverableEntryException ||
            msg.contains("password") ||
            msg.contains("mac") ||
            msg.contains("tampered") ||
            msg.contains("integrity check failed") ||
            msg.contains("bad decrypt") ||
            msg.contains("wrong key") ||
            msg.contains("incorrect")
    }

    private fun escapeRdn(value: String): String =
        value.replace("\\", "\\\\").replace(",", "\\,").replace("+", "\\+").replace("=", "\\=")
}
