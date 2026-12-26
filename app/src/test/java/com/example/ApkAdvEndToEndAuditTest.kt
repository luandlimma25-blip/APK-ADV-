package com.example

import com.example.core.crypto.ApkAnalyzer
import com.example.core.crypto.ApkSignerEngine
import com.example.core.crypto.CertificateComparator
import com.example.core.crypto.KeystoreManager
import com.example.core.crypto.KeystoreResult
import com.example.core.crypto.SigningRequest
import com.example.core.export.ApkExportHelper
import com.example.core.model.ComparisonVerdict
import com.example.core.model.KeyAlgorithm
import com.example.core.model.SigningMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class ApkAdvEndToEndAuditTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun buildTestApk(file: File, extraEntries: Map<String, ByteArray> = emptyMap()) {
        ZipOutputStream(FileOutputStream(file)).use { zos ->
            zos.putNextEntry(ZipEntry("AndroidManifest.xml"))
            zos.write(ByteArray(40) { (it + 1).toByte() })
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("resources.arsc"))
            zos.write(ByteArray(24) { 0x0A })
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("classes.dex"))
            zos.write("dex\n035\u0000audit".toByteArray())
            zos.closeEntry()

            extraEntries.forEach { (name, bytes) ->
                zos.putNextEntry(ZipEntry(name))
                zos.write(bytes)
                zos.closeEntry()
            }
        }
    }

    private fun copyApkWithModification(sourceApk: File, targetApk: File, addedEntry: Pair<String, ByteArray>) {
        ZipOutputStream(FileOutputStream(targetApk)).use { zos ->
            ZipInputStream(FileInputStream(sourceApk)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    // Copy raw app entries, excluding META-INF signatures to simulate modified APK
                    if (!entry.name.startsWith("META-INF/")) {
                        zos.putNextEntry(ZipEntry(entry.name))
                        zis.copyTo(zos)
                        zos.closeEntry()
                    }
                    entry = zis.nextEntry
                }
            }
            zos.putNextEntry(ZipEntry(addedEntry.first))
            zos.write(addedEntry.second)
            zos.closeEntry()
        }
    }

    @Test
    fun `complete 11-step end-to-end audit flow`() {
        val secretPwd = "AuditSecret#2026"

        // 1. Create keystore (PKCS12)
        val origKsFile = tempFolder.newFile("audit_orig.p12")
        val origCreated = KeystoreManager.createKeystore(
            outputFile = origKsFile,
            displayName = origKsFile.name,
            alias = "release_orig",
            storePassword = secretPwd.toCharArray(),
            keyPassword = CharArray(0),
            commonName = "Audit Owner",
            organization = "APK ADV Security",
            algorithm = KeyAlgorithm.RSA_2048,
        )
        assertTrue("Step 1 failed: $origCreated", origCreated is KeystoreResult.Success)
        val origCreds = (KeystoreManager.resolveCredentials(
            origKsFile, origKsFile.name, secretPwd.toCharArray(), "release_orig", CharArray(0),
        ) as KeystoreResult.Success).data

        // 2. Sign a test APK (v1 + v2 + v3 + v4 .idsig)
        val rawApk = File(tempFolder.root, "step2_raw.apk")
        buildTestApk(rawApk, mapOf("lib/arm64-v8a/libaudit.so" to ByteArray(32) { 0x7F }))
        val signedApk = File(tempFolder.root, "step2_signed.apk")
        val signedIdsig = File(tempFolder.root, "step2_signed.apk.idsig")
        val firstSign = ApkSignerEngine.signAndVerify(
            context = null,
            request = SigningRequest(
                inputApkFile = rawApk,
                inputDisplayName = rawApk.name,
                outputApkFile = signedApk,
                idsigOutputFile = signedIdsig,
                credentials = origCreds,
                mode = SigningMode.CUSTOM_KEY,
                enableV1 = true,
                enableV2 = true,
                enableV3 = true,
                enableV4 = true,
            ),
        ).getOrThrow()

        // 3. Verify signature (all 6 steps + v1/v2/v3/v4)
        assertTrue("Step 3 failed: ${firstSign.errors}", firstSign.overallPassed)
        assertEquals(6, firstSign.steps.size)
        assertTrue(firstSign.steps.all { it.passed })
        assertTrue(firstSign.detectedSchemes.v1 && firstSign.detectedSchemes.v2 && firstSign.detectedSchemes.v3 && firstSign.detectedSchemes.v4)
        // Security check: password must NEVER appear in technical report
        assertFalse("Password leaked in report!", firstSign.technicalReportText.contains(secretPwd))

        // 4. Extract certificate
        val origAnalysis = ApkAnalyzer.analyzeApkFile(null, signedApk, signedApk.name, signedIdsig)
        assertTrue(origAnalysis.isCryptographicallyVerified)
        assertTrue(origAnalysis.schemes.v4)
        assertTrue(origAnalysis.hasIdsigCompanion)
        val extractedOrigCert = origAnalysis.certificates.first()
        assertEquals(firstSign.actualCertSha256, extractedOrigCert.sha256)

        // 5. Modify a copy of the APK (invalidating signature)
        val modifiedUnsignedApk = File(tempFolder.root, "step5_modified.apk")
        copyApkWithModification(signedApk, modifiedUnsignedApk, "assets/patch.txt" to "modified".toByteArray())
        val modAnalysisBefore = ApkAnalyzer.analyzeApkFile(null, modifiedUnsignedApk, modifiedUnsignedApk.name)
        assertFalse("Modified APK must NOT be verified before re-signing", modAnalysisBefore.isCryptographicallyVerified)

        // 6. Re-sign modified APK with matching original key (Mode A)
        val resignedOrigApk = File(tempFolder.root, "step6_resigned_mode_a.apk")
        val resignedOrigIdsig = File(tempFolder.root, "step6_resigned_mode_a.apk.idsig")
        val modeAMatch = ApkSignerEngine.signAndVerify(
            context = null,
            request = SigningRequest(
                inputApkFile = modifiedUnsignedApk,
                inputDisplayName = modifiedUnsignedApk.name,
                outputApkFile = resignedOrigApk,
                idsigOutputFile = resignedOrigIdsig,
                credentials = origCreds,
                mode = SigningMode.ORIGINAL_KEY,
                expectedOriginalCertSha256 = extractedOrigCert.sha256,
                enableV1 = true,
                enableV2 = true,
                enableV3 = true,
                enableV4 = true,
            ),
        ).getOrThrow()

        // 7. Verify certificate identity & integrity
        assertTrue("Step 7 failed: ${modeAMatch.errors}", modeAMatch.overallPassed)
        val resignedAnalysis = ApkAnalyzer.analyzeApkFile(null, resignedOrigApk, resignedOrigApk.name, resignedOrigIdsig)
        assertTrue(resignedAnalysis.isCryptographicallyVerified)
        val matchComp = CertificateComparator.compare(
            "Original", extractedOrigCert, "Reassinado", resignedAnalysis.certificates.first(),
        )
        assertEquals(ComparisonVerdict.MATCH, matchComp.verdict)

        // 8. Repeat with a DIFFERENT key sharing IDENTICAL CN/O (spoofing test)
        val otherKsFile = tempFolder.newFile("audit_other.p12")
        val otherCreated = KeystoreManager.createKeystore(
            outputFile = otherKsFile,
            displayName = otherKsFile.name,
            alias = "release_other",
            storePassword = secretPwd.toCharArray(),
            keyPassword = CharArray(0),
            commonName = "Audit Owner", // Identical CN!
            organization = "APK ADV Security", // Identical O!
            algorithm = KeyAlgorithm.EC_P256,
        )
        assertTrue(otherCreated is KeystoreResult.Success)
        val otherCreds = (KeystoreManager.resolveCredentials(
            otherKsFile, otherKsFile.name, secretPwd.toCharArray(), "release_other", CharArray(0),
        ) as KeystoreResult.Success).data

        // 9. Confirm Mode A strictly REJECTS incompatible key and leaves NO output file
        val rejectedOut = File(tempFolder.root, "step9_rejected.apk")
        val modeARejected = ApkSignerEngine.signAndVerify(
            context = null,
            request = SigningRequest(
                inputApkFile = modifiedUnsignedApk,
                inputDisplayName = modifiedUnsignedApk.name,
                outputApkFile = rejectedOut,
                credentials = otherCreds,
                mode = SigningMode.ORIGINAL_KEY,
                expectedOriginalCertSha256 = extractedOrigCert.sha256,
            ),
        )
        assertTrue("Step 9: Mode A MUST reject different key even with identical CN", modeARejected.isFailure)
        assertFalse("Step 9: Rejected output must NOT exist on disk", rejectedOut.exists())

        // 10. Confirm Mode B ACCEPTS custom key and Comparator detects DIFFERENT + sameSubjectButDifferentKey
        val customOut = File(tempFolder.root, "step10_custom_mode_b.apk")
        val modeBRes = ApkSignerEngine.signAndVerify(
            context = null,
            request = SigningRequest(
                inputApkFile = modifiedUnsignedApk,
                inputDisplayName = modifiedUnsignedApk.name,
                outputApkFile = customOut,
                credentials = otherCreds,
                mode = SigningMode.CUSTOM_KEY,
                enableV1 = true,
                enableV2 = true,
                enableV3 = true,
                enableV4 = false,
            ),
        ).getOrThrow()
        assertTrue("Step 10 failed: ${modeBRes.errors}", modeBRes.overallPassed)
        val customCert = ApkAnalyzer.analyzeApkFile(null, customOut, customOut.name).certificates.first()
        assertNotEquals(extractedOrigCert.sha256, customCert.sha256)
        val diffComp = CertificateComparator.compare("Original", extractedOrigCert, "Custom", customCert)
        assertEquals(ComparisonVerdict.DIFFERENT, diffComp.verdict)
        assertTrue(diffComp.sameSubjectButDifferentKey)

        // 11. Export copy integrity + verify tampered .idsig fails v4 verification
        val exportedApk = File(tempFolder.root, "step11_exported.apk")
        val exportedIdsig = File(tempFolder.root, "step11_exported.apk.idsig")
        resignedOrigApk.copyTo(exportedApk, overwrite = true)
        resignedOrigIdsig.copyTo(exportedIdsig, overwrite = true)
        val exportCheck = ApkAnalyzer.analyzeApkFile(null, exportedApk, exportedApk.name, exportedIdsig)
        assertTrue(exportCheck.isCryptographicallyVerified && exportCheck.schemes.v4)

        // Tamper .idsig bytes -> v4 verification MUST fail!
        val corruptIdsig = File(tempFolder.root, "step11_corrupt.idsig")
        val bytes = exportedIdsig.readBytes()
        bytes[bytes.size / 2] = (bytes[bytes.size / 2].toInt() xor 0xFF).toByte()
        corruptIdsig.writeBytes(bytes)
        val tamperCheck = ApkAnalyzer.analyzeApkFile(null, exportedApk, exportedApk.name, corruptIdsig)
        assertFalse("Tampered .idsig must fail cryptographic v4 verification", tamperCheck.schemes.v4)
    }

    @Test
    fun `security audit - path sanitization blocks traversal attempts`() {
        val sanitized = ApkExportHelper.sanitizeFileName("../../etc/passwd.apk")
        assertFalse(sanitized.contains(".."))
        assertFalse(sanitized.contains("/"))
        assertFalse(sanitized.contains("\\"))
    }
}
