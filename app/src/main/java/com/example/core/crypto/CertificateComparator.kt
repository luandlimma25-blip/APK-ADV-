package com.example.core.crypto

import com.example.core.model.CertificateInfo
import com.example.core.model.ComparisonResult
import com.example.core.model.ComparisonVerdict

object CertificateComparator {

    /**
     * Compares two certificates strictly by SHA-256 fingerprint AND raw DER bytes (when available).
     * Never declares two certificates equal based on CN, Subject DN, or Issuer DN alone.
     */
    fun compare(
        sourceALabel: String,
        certA: CertificateInfo?,
        sourceBLabel: String,
        certB: CertificateInfo?,
    ): ComparisonResult {
        if (certA == null || certB == null) {
            val missing = buildList {
                if (certA == null) add(sourceALabel)
                if (certB == null) add(sourceBLabel)
            }.joinToString(" e ")
            return ComparisonResult(
                verdict = ComparisonVerdict.UNVERIFIABLE,
                sourceALabel = sourceALabel,
                sourceBLabel = sourceBLabel,
                certA = certA,
                certB = certB,
                explanation = "Não há certificado válido extraído para: $missing. Não é possível confirmar a identidade da assinatura.",
                sameSubjectButDifferentKey = false,
            )
        }

        val fpA = CertificateExtractor.normalizeFingerprint(certA.sha256)
        val fpB = CertificateExtractor.normalizeFingerprint(certB.sha256)
        if (fpA.isBlank() || fpB.isBlank()) {
            return ComparisonResult(
                verdict = ComparisonVerdict.UNVERIFIABLE,
                sourceALabel = sourceALabel,
                sourceBLabel = sourceBLabel,
                certA = certA,
                certB = certB,
                explanation = "Um dos certificados não possui fingerprint SHA-256 legível.",
                sameSubjectButDifferentKey = false,
            )
        }

        val derBothPresent = certA.derBytes.isNotEmpty() && certB.derBytes.isNotEmpty()
        val derExactMatch = if (derBothPresent) certA.derBytes.contentEquals(certB.derBytes) else true
        val shaMatch = fpA == fpB

        return if (shaMatch && derExactMatch) {
            ComparisonResult(
                verdict = ComparisonVerdict.MATCH,
                sourceALabel = sourceALabel,
                sourceBLabel = sourceBLabel,
                certA = certA,
                certB = certB,
                explanation = if (derBothPresent) {
                    "Identidade criptográfica idêntica: o fingerprint SHA-256 e os bytes DER do certificado coincidem integralmente."
                } else {
                    "O fingerprint SHA-256 coincide exatamente entre as duas origens."
                },
                sameSubjectButDifferentKey = false,
            )
        } else {
            val sameIdentityStrings =
                certA.subjectDn.equals(certB.subjectDn, ignoreCase = true) ||
                    certA.issuerDn.equals(certB.issuerDn, ignoreCase = true)
            val explanation = if (sameIdentityStrings) {
                "ATENÇÃO: Os nomes de titular/emissor são semelhantes ou iguais, porém os certificados são CRIPTOGRAFICAMENTE DIFERENTES (SHA-256 divergente). O Android recusará atualização por cima do app existente."
            } else {
                "Os fingerprints SHA-256 divergem. As assinaturas pertencem a chaves privadas distintas; o Android impedirá atualização direta sem desinstalar o pacote anterior."
            }
            ComparisonResult(
                verdict = ComparisonVerdict.DIFFERENT,
                sourceALabel = sourceALabel,
                sourceBLabel = sourceBLabel,
                certA = certA,
                certB = certB,
                explanation = explanation,
                sameSubjectButDifferentKey = sameIdentityStrings,
            )
        }
    }
}
