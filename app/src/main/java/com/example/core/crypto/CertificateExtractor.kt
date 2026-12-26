package com.example.core.crypto

import com.example.core.model.CertificateInfo
import java.io.ByteArrayInputStream
import java.security.MessageDigest
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.interfaces.DSAPublicKey
import java.security.interfaces.ECPublicKey
import java.security.interfaces.RSAPublicKey
import javax.security.auth.x500.X500Principal

object CertificateExtractor {

    fun fromX509(cert: X509Certificate, nowMillis: Long = System.currentTimeMillis()): CertificateInfo {
        val der = cert.encoded
        val sha256 = fingerprint(der, "SHA-256")
        val sha1 = fingerprint(der, "SHA-1")
        val md5 = fingerprint(der, "MD5")
        val subjectDn = cert.subjectX500Principal.getName(X500Principal.RFC2253)
        val issuerDn = cert.issuerX500Principal.getName(X500Principal.RFC2253)
        val pubKey = cert.publicKey
        val pubKeySize = when (pubKey) {
            is RSAPublicKey -> pubKey.modulus.bitLength()
            is ECPublicKey -> pubKey.params.order.bitLength()
            is DSAPublicKey -> pubKey.params.p.bitLength()
            else -> pubKey.encoded?.size?.times(8) ?: 0
        }
        val pubKeyFp = pubKey.encoded?.let { fingerprint(it, "SHA-256") } ?: "N/D"
        val validFrom = cert.notBefore.time
        val validUntil = cert.notAfter.time
        val isSelfSigned = cert.subjectX500Principal == cert.issuerX500Principal && runCatching {
            cert.verify(cert.publicKey)
            true
        }.getOrDefault(false)

        return CertificateInfo(
            sha256 = sha256,
            sha1 = sha1,
            md5 = md5,
            subjectDn = subjectDn,
            subjectCommonName = extractCommonName(subjectDn),
            issuerDn = issuerDn,
            issuerCommonName = extractCommonName(issuerDn),
            serialNumberHex = cert.serialNumber.toString(16).uppercase(),
            signatureAlgorithm = cert.sigAlgName ?: "Desconhecido",
            publicKeyAlgorithm = pubKey.algorithm ?: "Desconhecido",
            publicKeySizeBits = pubKeySize,
            publicKeyFingerprintSha256 = pubKeyFp,
            validFromMillis = validFrom,
            validUntilMillis = validUntil,
            version = cert.version,
            isSelfSigned = isSelfSigned,
            isExpired = nowMillis > validUntil,
            isNotYetValid = nowMillis < validFrom,
            derBytes = der,
        )
    }

    fun fromEncodedBytes(bytes: ByteArray, nowMillis: Long = System.currentTimeMillis()): Result<CertificateInfo> =
        runCatching {
            val factory = CertificateFactory.getInstance("X.509")
            val cert = factory.generateCertificate(ByteArrayInputStream(bytes)) as X509Certificate
            fromX509(cert, nowMillis)
        }

    fun fingerprint(bytes: ByteArray, algorithm: String): String {
        val digest = MessageDigest.getInstance(algorithm).digest(bytes)
        return digest.joinToString(":") { "%02X".format(it) }
    }

    fun normalizeFingerprint(fp: String): String =
        fp.trim().uppercase().replace(":", "").replace(" ", "").replace("-", "")

    fun extractCommonName(dn: String): String {
        val parts = dn.split(",").map { it.trim() }
        val cn = parts.firstOrNull { it.startsWith("CN=", ignoreCase = true) }
        return cn?.substringAfter("=")?.ifBlank { dn } ?: dn.ifBlank { "Sem CN" }
    }
}
