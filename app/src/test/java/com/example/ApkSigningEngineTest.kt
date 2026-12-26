package com.example

import com.example.core.crypto.ApkAnalyzer
import com.example.core.crypto.ApkSignerEngine
import com.example.core.crypto.KeystoreManager
import com.example.core.crypto.KeystoreResult
import com.example.core.crypto.ResolvedSigningCredentials
import com.example.core.crypto.SigningRequest
import com.example.core.model.KeyAlgorithm
import com.example.core.model.SigningMode
import com.example.core.model.SplitRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ApkSigningEngineTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun createMinimalApk(name: String, includeAbi: String? = null, includeDex: Boolean = true): File {
        val file = File(tempFolder.root, name)
        ZipOutputStream(FileOutputStream(file)).use { zos ->
            zos.putNextEntry(ZipEntry("AndroidManifest.xml"))
            // Minimal non-empty binary payload for ZIP/apksig structural tests
            zos.write(ByteArray(32) { it.toByte() })
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("resources.arsc"))
            zos.write(ByteArray(16) { 0x02 })
            zos.closeEntry()

            if (includeDex) {
                zos.putNextEntry(ZipEntry("classes.dex"))
                zos.write("dex\n035\u0000payload".toByteArray())
                zos.closeEntry()
            }
            if (includeAbi != null) {
                zos.putNextEntry(ZipEntry("lib/$includeAbi/libnative.so"))
                zos.write(ByteArray(16) { 0x7F })
                zos.closeEntry()
            }
        }
        return file
    }

    private fun createCreds(fileName: String, alias: String, cn: String): ResolvedSigningCredentials {
        val ksFile = tempFolder.newFile(fileName)
        val created = KeystoreManager.createKeystore(
            outputFile = ksFile,
            displayName = fileName,
            alias = alias,
            storePassword = "TestPassword123".toCharArray(),
            keyPassword = CharArray(0),
            commonName = cn,
            organization = "APK ADV QA",
            algorithm = KeyAlgorithm.RSA_2048,
        ) as KeystoreResult.Success
        return (KeystoreManager.resolveCredentials(
            ksFile, fileName, "TestPassword123".toCharArray(), alias, CharArray(0),
        ) as KeystoreResult.Success).data
    }

    @Test
    fun `Mode B custom signing signs APK with v1 v2 v3 v4 and passes verification`() {
        val input = createMinimalApk("unsigned_app.apk", includeAbi = "arm64-v8a")
        val output = File(tempFolder.root, "signed_app.apk")
        val idsig = File(tempFolder.root, "signed_app.apk.idsig")
        val creds = createCreds("custom.p12", "dev", "Dev Cert")

        val res = ApkSignerEngine.signAndVerify(
            context = null,
            request = SigningRequest(
                inputApkFile = input,
                inputDisplayName = input.name,
                outputApkFile = output,
                idsigOutputFile = idsig,
                credentials = creds,
                mode = SigningMode.CUSTOM_KEY,
                enableV1 = true,
                enableV2 = true,
                enableV3 = true,
                enableV4 = true,
            ),
        )
        assertTrue("Signing must succeed: ${res.exceptionOrNull()}", res.isSuccess)
        val report = res.getOrThrow()
        assertTrue("Post-sign report must pass: ${report.errors}", report.overallPassed)
        assertTrue(report.detectedSchemes.v1)
        assertTrue(report.detectedSchemes.v2)
        assertTrue(report.detectedSchemes.v3)
        assertTrue(report.detectedSchemes.v4)
        assertTrue(idsig.exists() && idsig.length() > 0L)

        // Independent analysis confirms verified state and ABI
        val analyzed = ApkAnalyzer.analyzeApkFile(null, output, output.name, idsig)
        assertTrue(analyzed.isCryptographicallyVerified)
        assertEquals(listOf("arm64-v8a"), analyzed.abis)
        assertEquals(1, analyzed.certificates.size)

        // Simulated export copy integrity check
        val exported = File(tempFolder.root, "exported_copy.apk")
        output.copyTo(exported, overwrite = true)
        assertEquals(output.length(), exported.length())
        assertTrue(ApkAnalyzer.analyzeApkFile(null, exported, exported.name, idsig).isCryptographicallyVerified)
    }

    @Test
    fun `Mode A succeeds when private key matches expected SHA-256 and rejects mismatch`() {
        val input = createMinimalApk("orig.apk")
        val originalCreds = createCreds("original.p12", "orig", "Original Dev")
        val wrongCreds = createCreds("other.p12", "other", "Other Dev")

        val signedOrig = File(tempFolder.root, "signed_orig.apk")
        val firstSign = ApkSignerEngine.signAndVerify(
            null,
            SigningRequest(input, input.name, signedOrig, null, originalCreds, SigningMode.CUSTOM_KEY),
        ).getOrThrow()
        assertTrue(firstSign.overallPassed)

        val expectedSha = firstSign.actualCertSha256!!

        // Wrong key MUST fail Mode A
        val rejectedOut = File(tempFolder.root, "rejected.apk")
        val rejected = ApkSignerEngine.signAndVerify(
            null,
            SigningRequest(
                inputApkFile = signedOrig,
                inputDisplayName = signedOrig.name,
                outputApkFile = rejectedOut,
                credentials = wrongCreds,
                mode = SigningMode.ORIGINAL_KEY,
                expectedOriginalCertSha256 = expectedSha,
            ),
        )
        assertTrue("Mode A must reject mismatched key", rejected.isFailure)
        assertFalse(rejectedOut.exists())

        // Matching key MUST pass Mode A
        val acceptedOut = File(tempFolder.root, "accepted.apk")
        val accepted = ApkSignerEngine.signAndVerify(
            null,
            SigningRequest(
                inputApkFile = signedOrig,
                inputDisplayName = signedOrig.name,
                outputApkFile = acceptedOut,
                credentials = originalCreds,
                mode = SigningMode.ORIGINAL_KEY,
                expectedOriginalCertSha256 = expectedSha,
            ),
        )
        assertTrue("Mode A must accept matching original key: ${accepted.exceptionOrNull()}", accepted.isSuccess)
        assertTrue(accepted.getOrThrow().overallPassed)
    }

    @Test
    fun `corrupted APK and unsigned non-APK archive are rejected clearly`() {
        val corrupted = tempFolder.newFile("broken.apk").apply {
            writeBytes("not a valid zip file at all".toByteArray())
        }
        val analyzedCorrupt = ApkAnalyzer.analyzeApkFile(null, corrupted, "broken.apk")
        assertTrue(analyzedCorrupt.isCorrupted)
        assertFalse(analyzedCorrupt.isCryptographicallyVerified)

        val creds = createCreds("err.p12", "e", "Err")
        val signCorrupt = ApkSignerEngine.signAndVerify(
            null,
            SigningRequest(corrupted, "broken.apk", File(tempFolder.root, "out_broken.apk"), null, creds, SigningMode.CUSTOM_KEY),
        )
        assertTrue(signCorrupt.isFailure)

        // Unsigned valid ZIP without AndroidManifest.xml
        val noManifest = File(tempFolder.root, "incompat.apk")
        ZipOutputStream(FileOutputStream(noManifest)).use { zos ->
            zos.putNextEntry(ZipEntry("readme.txt"))
            zos.write("hello".toByteArray())
            zos.closeEntry()
        }
        val analyzedNoManifest = ApkAnalyzer.analyzeApkFile(null, noManifest, "incompat.apk")
        assertFalse(analyzedNoManifest.hasAndroidManifest)
        assertFalse(analyzedNoManifest.isStructurallyValid)
    }

    @Test
    fun `split APKs are detected by role and signed consistently with same certificate`() {
        val base = createMinimalApk("base.apk", includeAbi = null, includeDex = true)
        val splitAbi = createMinimalApk("split_config.arm64_v8a.apk", includeAbi = "arm64-v8a", includeDex = false)
        val creds = createCreds("split_key.p12", "split", "Split Signer")

        assertEquals(SplitRole.BASE, ApkAnalyzer.detectSplitRole("base.apk", dexCount = 1, hasResources = true))
        assertEquals(SplitRole.ABI, ApkAnalyzer.detectSplitRole("split_config.arm64_v8a.apk", dexCount = 0, hasResources = false, abis = setOf("arm64-v8a")))
        assertEquals(SplitRole.DENSITY, ApkAnalyzer.detectSplitRole("split_config.xxhdpi.apk", dexCount = 0, hasResources = true))

        val outBase = File(tempFolder.root, "base_signed.apk")
        val outSplit = File(tempFolder.root, "split_signed.apk")

        val repBase = ApkSignerEngine.signAndVerify(
            null,
            SigningRequest(base, "base.apk", outBase, null, creds, SigningMode.CUSTOM_KEY),
        ).getOrThrow()
        val repSplit = ApkSignerEngine.signAndVerify(
            null,
            SigningRequest(splitAbi, "split_config.arm64_v8a.apk", outSplit, null, creds, SigningMode.CUSTOM_KEY),
        ).getOrThrow()

        assertTrue(repBase.overallPassed)
        assertTrue(repSplit.overallPassed)
        assertEquals(repBase.actualCertSha256, repSplit.actualCertSha256)
    }
}
