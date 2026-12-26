package com.example

import com.example.core.crypto.CertificateComparator
import com.example.core.crypto.CertificateExtractor
import com.example.core.crypto.KeystoreManager
import com.example.core.crypto.KeystoreResult
import com.example.core.model.ComparisonVerdict
import com.example.core.model.KeyAlgorithm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.KeyStore
import java.security.cert.X509Certificate

class CryptoAndCertificateTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `create PKCS12 keystore and extract valid SHA-256 SHA-1 MD5 fingerprints`() {
        val file = tempFolder.newFile("test_release.p12")
        val createRes = KeystoreManager.createKeystore(
            outputFile = file,
            displayName = "test_release.p12",
            alias = "apkadv",
            storePassword = "StrongPassword123".toCharArray(),
            keyPassword = "StrongPassword123".toCharArray(),
            commonName = "APK ADV Test",
            organization = "Test Org",
            validityDays = 3650,
            algorithm = KeyAlgorithm.RSA_2048,
            keystoreType = "PKCS12",
        )
        assertTrue("Keystore creation must succeed: $createRes", createRes is KeystoreResult.Success)
        val info = (createRes as KeystoreResult.Success).data
        assertEquals("PKCS12", info.detectedType)
        assertEquals(1, info.privateKeyEntries.size)

        val cert = info.privateKeyEntries.first().certificate!!
        assertTrue(cert.sha256.matches(Regex("([0-9A-F]{2}:){31}[0-9A-F]{2}")))
        assertTrue(cert.sha1.matches(Regex("([0-9A-F]{2}:){19}[0-9A-F]{2}")))
        assertTrue(cert.md5.matches(Regex("([0-9A-F]{2}:){15}[0-9A-F]{2}")))
        assertEquals("APK ADV Test", cert.subjectCommonName)
        assertEquals(2048, cert.publicKeySizeBits)
        assertTrue(cert.isSelfSigned)
        assertFalse(cert.isExpired)
    }

    @Test
    fun `load keystore fails explicitly with WRONG_PASSWORD`() {
        val file = tempFolder.newFile("pwd_test.p12")
        val res = KeystoreManager.createKeystore(
            outputFile = file,
            displayName = "pwd_test.p12",
            alias = "key1",
            storePassword = "CorrectPassword!".toCharArray(),
            keyPassword = CharArray(0),
            commonName = "Pwd Check",
            organization = "Org",
            algorithm = KeyAlgorithm.EC_P256,
        )
        assertTrue(res is KeystoreResult.Success)

        val wrong = KeystoreManager.loadKeystoreInfo(file, "pwd_test.p12", "WrongPassword!".toCharArray())
        assertTrue("Expected Error result for wrong password", wrong is KeystoreResult.Error)
        assertEquals(KeystoreResult.ErrorKind.WRONG_PASSWORD, (wrong as KeystoreResult.Error).kind)
    }

    @Test
    fun `create and load JKS keystore on JVM`() {
        if (!KeystoreManager.isKeystoreTypeSupported("JKS")) return
        val file = tempFolder.newFile("test_legacy.jks")
        val createRes = KeystoreManager.createKeystore(
            outputFile = file,
            displayName = "test_legacy.jks",
            alias = "jks_alias",
            storePassword = "JksPassword123".toCharArray(),
            keyPassword = CharArray(0),
            commonName = "JKS Test",
            organization = "Org",
            keystoreType = "JKS",
        )
        assertTrue("Expected JKS creation success: $createRes", createRes is KeystoreResult.Success)
        val loaded = KeystoreManager.loadKeystoreInfo(file, "test_legacy.jks", "JksPassword123".toCharArray())
        assertTrue(loaded is KeystoreResult.Success)
        assertEquals("JKS", (loaded as KeystoreResult.Success).data.detectedType)
    }

    @Test
    fun `reject certificate-only entry when resolving signing credentials`() {
        val srcFile = tempFolder.newFile("src.p12")
        val createRes = KeystoreManager.createKeystore(
            outputFile = srcFile,
            displayName = "src.p12",
            alias = "fullkey",
            storePassword = "Password123".toCharArray(),
            keyPassword = CharArray(0),
            commonName = "PublicOnly",
            organization = "Org",
        )
        assertTrue(createRes is KeystoreResult.Success)

        val srcCreds = KeystoreManager.resolveCredentials(
            srcFile, "src.p12", "Password123".toCharArray(), "fullkey", CharArray(0),
        ) as KeystoreResult.Success

        // Build a truststore containing ONLY the public certificate
        val pubOnlyFile = tempFolder.newFile("pub_only.p12")
        val ks = KeyStore.getInstance("PKCS12")
        ks.load(null, "Password123".toCharArray())
        ks.setCertificateEntry("pub_alias", srcCreds.data.certificateChain.first())
        pubOnlyFile.outputStream().use { ks.store(it, "Password123".toCharArray()) }

        val credRes = KeystoreManager.resolveCredentials(
            pubOnlyFile, "pub_only.p12", "Password123".toCharArray(), "pub_alias", CharArray(0),
        )
        assertTrue(credRes is KeystoreResult.Error)
        assertEquals(KeystoreResult.ErrorKind.NO_PRIVATE_KEY, (credRes as KeystoreResult.Error).kind)
    }

    @Test
    fun `comparator detects MATCH, DIFFERENT with identical CN, and UNVERIFIABLE`() {
        val fileA = tempFolder.newFile("cert_a.p12")
        val fileB = tempFolder.newFile("cert_b.p12")
        val resA = KeystoreManager.createKeystore(
            fileA, "cert_a.p12", "a", "Pass1234".toCharArray(), CharArray(0), "Mesmo Nome", "Mesma Org",
        ) as KeystoreResult.Success
        val resB = KeystoreManager.createKeystore(
            fileB, "cert_b.p12", "b", "Pass1234".toCharArray(), CharArray(0), "Mesmo Nome", "Mesma Org",
        ) as KeystoreResult.Success

        val certA = resA.data.privateKeyEntries.first().certificate!!
        val certB = resB.data.privateKeyEntries.first().certificate!!

        assertNotEquals(certA.sha256, certB.sha256)

        val match = CertificateComparator.compare("A", certA, "A2", certA)
        assertEquals(ComparisonVerdict.MATCH, match.verdict)

        val diffSameCn = CertificateComparator.compare("App", certA, "Mod", certB)
        assertEquals(ComparisonVerdict.DIFFERENT, diffSameCn.verdict)
        assertTrue("Must flag same subject/issuer with different key", diffSameCn.sameSubjectButDifferentKey)

        val unverifiable = CertificateComparator.compare("App", certA, "Corrompido", null)
        assertEquals(ComparisonVerdict.UNVERIFIABLE, unverifiable.verdict)
    }

    @Test
    fun `normalizeFingerprint handles colons spaces and lowercase`() {
        assertEquals("AABBCC11", CertificateExtractor.normalizeFingerprint("aa:bb cc-11"))
    }
}
