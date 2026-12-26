package com.example.core.crypto

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import com.android.apksig.ApkVerifier
import com.example.core.model.ApkAnalysisResult
import com.example.core.model.CertificateInfo
import com.example.core.model.InstalledAppInfo
import com.example.core.model.SignatureSchemes
import com.example.core.model.SplitRole
import java.io.File
import java.security.cert.X509Certificate
import java.util.zip.ZipFile

object ApkAnalyzer {

    @Suppress("DEPRECATION")
    fun listInstalledApps(
        context: Context,
        includeSystemApps: Boolean = false,
    ): List<InstalledAppInfo> {
        val pm = context.packageManager
        val flags = signingQueryFlags()
        val seenPackages = LinkedHashSet<String>()
        val results = mutableListOf<InstalledAppInfo>()

        // Targeted package visibility query (respects <queries> in AndroidManifest.xml)
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolvedLauncher = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(launcherIntent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            pm.queryIntentActivities(launcherIntent, 0)
        }
        resolvedLauncher.forEach { ri -> ri.activityInfo?.packageName?.let { seenPackages.add(it) } }

        // Always include APK ADV itself so user can always inspect a real signed package
        seenPackages.add(context.packageName)

        // Also include packages returned by getInstalledPackages under current OS visibility rules
        val installedList = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(flags.toLong()))
            } else {
                pm.getInstalledPackages(flags)
            }
        }.getOrDefault(emptyList())

        val pkgMap = installedList.associateBy { it.packageName }.toMutableMap()
        for (pkgName in seenPackages) {
            if (!pkgMap.containsKey(pkgName)) {
                val pi = runCatching { getPackageInfoCompat(pm, pkgName, flags) }.getOrNull()
                if (pi != null) pkgMap[pkgName] = pi
            }
        }

        for (pi in pkgMap.values) {
            val appInfo = pi.applicationInfo ?: continue
            val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            if (isSystem && !includeSystemApps && pi.packageName != context.packageName) continue

            val appName = runCatching { pm.getApplicationLabel(appInfo).toString() }
                .getOrDefault(pi.packageName)
            val icon = runCatching { pm.getApplicationIcon(appInfo) }.getOrNull()
            val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pi.longVersionCode
            } else {
                pi.versionCode.toLong()
            }
            val sourceDir = appInfo.sourceDir.orEmpty()
            val sourceFile = if (sourceDir.isNotBlank()) File(sourceDir) else null
            val apkSize = sourceFile?.takeIf { it.exists() }?.length() ?: 0L
            val splitDirs = appInfo.splitSourceDirs?.toList().orEmpty()
            val abis = detectInstalledAbis(appInfo, sourceFile, splitDirs)
            val (certs, hasMulti) = extractCertsFromPackageInfo(pi)

            // Fast scheme detection via ApkVerifier only if APK is readable (avoid expensive full hash on list load)
            val schemes = if (sourceFile != null && sourceFile.exists() && sourceFile.canRead()) {
                detectSchemesFast(sourceFile)
            } else {
                SignatureSchemes()
            }

            results.add(
                InstalledAppInfo(
                    appName = appName,
                    packageName = pi.packageName,
                    versionName = pi.versionName ?: "N/D",
                    versionCode = versionCode,
                    firstInstallTimeMillis = pi.firstInstallTime,
                    lastUpdateTimeMillis = pi.lastUpdateTime,
                    sourceDir = sourceDir,
                    splitSourceDirs = splitDirs,
                    nativeLibraryDir = appInfo.nativeLibraryDir,
                    detectedAbis = abis,
                    apkSizeBytes = apkSize,
                    isSystemApp = isSystem,
                    minSdk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) appInfo.minSdkVersion else 0,
                    targetSdk = appInfo.targetSdkVersion,
                    certificates = certs,
                    schemes = schemes,
                    icon = icon,
                    hasMultipleSigners = hasMulti,
                ),
            )
        }

        return results.sortedBy { it.appName.lowercase() }
    }

    @Suppress("DEPRECATION")
    fun inspectInstalledAppDetail(context: Context, packageName: String): InstalledAppInfo? {
        val pm = context.packageManager
        val flags = signingQueryFlags()
        val pi = runCatching { getPackageInfoCompat(pm, packageName, flags) }.getOrNull() ?: return null
        val appInfo = pi.applicationInfo ?: return null
        val sourceFile = appInfo.sourceDir?.let { File(it) }?.takeIf { it.exists() }
        val splitDirs = appInfo.splitSourceDirs?.toList().orEmpty()
        val (certs, hasMulti) = extractCertsFromPackageInfo(pi)

        // Deep verification with ApkVerifier when APK file is readable
        val verifiedSchemes = if (sourceFile != null && sourceFile.canRead()) {
            verifySchemesWithApksig(sourceFile, null).first
        } else {
            SignatureSchemes()
        }

        return InstalledAppInfo(
            appName = runCatching { pm.getApplicationLabel(appInfo).toString() }.getOrDefault(packageName),
            packageName = packageName,
            versionName = pi.versionName ?: "N/D",
            versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) pi.longVersionCode else pi.versionCode.toLong(),
            firstInstallTimeMillis = pi.firstInstallTime,
            lastUpdateTimeMillis = pi.lastUpdateTime,
            sourceDir = appInfo.sourceDir.orEmpty(),
            splitSourceDirs = splitDirs,
            nativeLibraryDir = appInfo.nativeLibraryDir,
            detectedAbis = detectInstalledAbis(appInfo, sourceFile, splitDirs),
            apkSizeBytes = sourceFile?.length() ?: 0L,
            isSystemApp = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
            minSdk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) appInfo.minSdkVersion else 0,
            targetSdk = appInfo.targetSdkVersion,
            certificates = certs,
            schemes = verifiedSchemes,
            icon = runCatching { pm.getApplicationIcon(appInfo) }.getOrNull(),
            hasMultipleSigners = hasMulti,
        )
    }

    @Suppress("DEPRECATION")
    fun analyzeApkFile(
        context: Context?,
        apkFile: File,
        displayName: String = apkFile.name,
        idsigFile: File? = null,
    ): ApkAnalysisResult {
        val compatibilityNotes = mutableListOf<String>()
        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        if (!apkFile.exists() || apkFile.length() == 0L) {
            return ApkAnalysisResult(
                displayName = displayName,
                localPath = apkFile.absolutePath,
                fileSizeBytes = 0L,
                packageName = null,
                appLabel = null,
                versionName = null,
                versionCode = null,
                minSdk = null,
                targetSdk = null,
                abis = emptyList(),
                dexCount = 0,
                entryCount = 0,
                hasAndroidManifest = false,
                hasResourcesArsc = false,
                hasV1MetaInfFiles = false,
                isSplit = false,
                splitRole = detectSplitRole(displayName),
                certificates = emptyList(),
                schemes = SignatureSchemes(),
                isCryptographicallyVerified = false,
                isStructurallyValid = false,
                isCorrupted = true,
                isAndroidParseable = false,
                hasIdsigCompanion = idsigFile != null && idsigFile.exists(),
                compatibilityNotes = listOf("Arquivo inexistente ou com 0 bytes."),
                verificationErrors = listOf("O arquivo selecionado está vazio ou não pôde ser copiado."),
                verificationWarnings = emptyList(),
            )
        }

        // Step 1: ZIP structural inspection
        var hasManifest = false
        var hasResources = false
        var hasV1MetaInf = false
        var dexCount = 0
        var entryCount = 0
        val abisSet = sortedSetOf<String>()
        var isCorrupted = false

        try {
            ZipFile(apkFile).use { zip ->
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    entryCount++
                    val name = entry.name
                    when {
                        name == "AndroidManifest.xml" -> hasManifest = true
                        name == "resources.arsc" -> hasResources = true
                        name.endsWith(".dex") && !name.contains("/") -> dexCount++
                        name.startsWith("lib/") && name.endsWith(".so") -> {
                            val parts = name.split("/")
                            if (parts.size >= 3) abisSet.add(parts[1])
                        }
                        name.startsWith("META-INF/") && (
                            name.endsWith(".SF", true) ||
                                name.endsWith(".RSA", true) ||
                                name.endsWith(".DSA", true) ||
                                name.endsWith(".EC", true)
                            ) -> hasV1MetaInf = true
                    }
                }
            }
        } catch (e: Exception) {
            isCorrupted = true
            errors.add("Estrutura ZIP/APK corrompida: ${e.message ?: e::class.simpleName}")
        }

        if (!isCorrupted && !hasManifest) {
            errors.add("AndroidManifest.xml não encontrado na raiz do arquivo. Este arquivo não parece ser um APK válido.")
        }

        // Step 2: Android PackageManager archive info
        var pkgName: String? = null
        var appLabel: String? = null
        var versionName: String? = null
        var versionCode: Long? = null
        var minSdk: Int? = null
        var targetSdk: Int? = null
        var isAndroidParseable = false
        var pmCerts: List<CertificateInfo> = emptyList()

        if (context != null && !isCorrupted && hasManifest) {
            val pm = context.packageManager
            val flags = signingQueryFlags()
            val pi = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.PackageInfoFlags.of(flags.toLong()))
                } else {
                    pm.getPackageArchiveInfo(apkFile.absolutePath, flags)
                }
            }.getOrNull()

            if (pi != null) {
                isAndroidParseable = true
                pkgName = pi.packageName
                versionName = pi.versionName
                versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    pi.longVersionCode
                } else {
                    pi.versionCode.toLong()
                }
                pi.applicationInfo?.let { ai ->
                    ai.sourceDir = apkFile.absolutePath
                    ai.publicSourceDir = apkFile.absolutePath
                    appLabel = runCatching { pm.getApplicationLabel(ai).toString() }.getOrNull()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                        minSdk = ai.minSdkVersion
                    }
                    targetSdk = ai.targetSdkVersion
                }
                pmCerts = extractCertsFromPackageInfo(pi).first
            } else {
                warnings.add("PackageManager não conseguiu interpretar os metadados do APK (comum em splits de recurso/ABI ou manifesto binário inválido).")
            }
        }

        // Step 3: Cryptographic verification via Android apksig
        var verified = false
        var schemes = SignatureSchemes()
        var apksigCerts: List<CertificateInfo> = emptyList()

        if (!isCorrupted && hasManifest) {
            val builder = ApkVerifier.Builder(apkFile)
            val effectiveMinSdk = minSdk?.takeIf { it > 0 } ?: 21
            builder.setMinCheckedPlatformVersion(minOf(effectiveMinSdk, 21))
            if (idsigFile != null && idsigFile.exists()) {
                builder.setV4SignatureFile(idsigFile)
            }
            try {
                val result = builder.build().verify()
                verified = result.isVerified
                schemes = SignatureSchemes(
                    v1 = result.isVerifiedUsingV1Scheme,
                    v2 = result.isVerifiedUsingV2Scheme,
                    v3 = result.isVerifiedUsingV3Scheme,
                    v31 = result.isVerifiedUsingV31Scheme,
                    v4 = result.isVerifiedUsingV4Scheme,
                )
                apksigCerts = result.signerCertificates.map { CertificateExtractor.fromX509(it) }
                result.errors.forEach { err ->
                    errors.add(err.toString())
                }
                result.warnings.forEach { warn ->
                    warnings.add(warn.toString())
                }
            } catch (e: Exception) {
                errors.add("Falha na verificação criptográfica apksig: ${e.message ?: e::class.simpleName}")
            }
        }

        val finalCerts = if (apksigCerts.isNotEmpty()) apksigCerts else pmCerts
        val splitRole = detectSplitRole(displayName, dexCount, hasResources, abisSet)
        val isSplit = splitRole != SplitRole.STANDALONE

        // Step 4: Compatibility notes
        if (isSplit && splitRole != SplitRole.BASE) {
            compatibilityNotes.add("Este arquivo é um APK dividido (${splitRole.label}). Ele NÃO deve ser instalado isoladamente sem o base.apk correspondente.")
        }
        if (splitRole == SplitRole.BASE && dexCount > 0 && abisSet.isEmpty()) {
            compatibilityNotes.add("base.apk sem bibliotecas nativas em lib/. Se o app exigir código nativo, inclua também os splits de ABI (ex.: split_config.arm64_v8a.apk).")
        }
        if (!verified && hasManifest) {
            compatibilityNotes.add("APK sem assinatura criptográfica válida. O Android impedirá a instalação até que seja assinado com uma chave válida.")
        }
        if (verified && !schemes.v2 && !schemes.v3) {
            compatibilityNotes.add("Apenas esquema v1 detectado. Apps destinados ao Android 11+ (targetSdk 30+) exigem assinatura v2 ou superior.")
        }
        if (minSdk != null && minSdk > Build.VERSION.SDK_INT && Build.VERSION.SDK_INT > 0) {
            compatibilityNotes.add("Incompatível com este dispositivo: minSdk $minSdk é superior à API atual (${Build.VERSION.SDK_INT}).")
        }
        if (verified && finalCerts.any { it.isExpired }) {
            compatibilityNotes.add("O certificado de assinatura está expirado.")
        }
        if (idsigFile != null && idsigFile.exists() && schemes.v4) {
            compatibilityNotes.add("Esquema v4 verificado em conjunto com o arquivo .idsig fornecido.")
        } else if (verified && !schemes.v4) {
            compatibilityNotes.add("Esquema v4 requer o arquivo complementar .idsig para verificação.")
        }
        if (compatibilityNotes.isEmpty() && verified && isAndroidParseable && !isSplit) {
            compatibilityNotes.add("Pacote íntegro, assinado e estruturalmente compatível com instalação no Android (sujeito à correspondência de assinatura se já estiver instalado).")
        }

        val structurallyValid = !isCorrupted && hasManifest && entryCount > 0

        return ApkAnalysisResult(
            displayName = displayName,
            localPath = apkFile.absolutePath,
            fileSizeBytes = apkFile.length(),
            packageName = pkgName,
            appLabel = appLabel,
            versionName = versionName,
            versionCode = versionCode,
            minSdk = minSdk,
            targetSdk = targetSdk,
            abis = abisSet.toList(),
            dexCount = dexCount,
            entryCount = entryCount,
            hasAndroidManifest = hasManifest,
            hasResourcesArsc = hasResources,
            hasV1MetaInfFiles = hasV1MetaInf,
            isSplit = isSplit,
            splitRole = splitRole,
            certificates = finalCerts,
            schemes = schemes,
            isCryptographicallyVerified = verified,
            isStructurallyValid = structurallyValid,
            isCorrupted = isCorrupted,
            isAndroidParseable = isAndroidParseable,
            hasIdsigCompanion = idsigFile != null && idsigFile.exists(),
            compatibilityNotes = compatibilityNotes,
            verificationErrors = errors,
            verificationWarnings = warnings,
        )
    }

    fun detectSplitRole(
        fileName: String,
        dexCount: Int = 0,
        hasResources: Boolean = false,
        abis: Set<String> = emptySet(),
    ): SplitRole {
        val lower = fileName.lowercase()
        return when {
            lower == "base.apk" || lower.endsWith("_base.apk") -> SplitRole.BASE
            lower.contains("split_config.") && (
                lower.contains("arm64") || lower.contains("armeabi") ||
                    lower.contains("x86") || lower.contains("riscv")
                ) -> SplitRole.ABI
            lower.contains("split_config.") && (
                lower.contains("mdpi") || lower.contains("hdpi") ||
                    lower.contains("xhdpi") || lower.contains("xxhdpi") ||
                    lower.contains("xxxhdpi") || lower.contains("tvdpi")
                ) -> SplitRole.DENSITY
            lower.contains("split_config.") && lower.matches(Regex(".*split_config\\.[a-z]{2}(_[a-z]{2})?\\.apk")) -> SplitRole.LANGUAGE
            lower.contains("split_") -> SplitRole.FEATURE
            dexCount == 0 && (abis.isNotEmpty() || !hasResources) -> SplitRole.UNKNOWN_SPLIT
            else -> SplitRole.STANDALONE
        }
    }

    fun verifySchemesWithApksig(apkFile: File, idsigFile: File?): Pair<SignatureSchemes, List<CertificateInfo>> {
        return runCatching {
            val builder = ApkVerifier.Builder(apkFile)
                .setMinCheckedPlatformVersion(21)
            if (idsigFile != null && idsigFile.exists()) {
                builder.setV4SignatureFile(idsigFile)
            }
            val res = builder.build().verify()
            val schemes = SignatureSchemes(
                v1 = res.isVerifiedUsingV1Scheme,
                v2 = res.isVerifiedUsingV2Scheme,
                v3 = res.isVerifiedUsingV3Scheme,
                v31 = res.isVerifiedUsingV31Scheme,
                v4 = res.isVerifiedUsingV4Scheme,
            )
            val certs = res.signerCertificates.map { CertificateExtractor.fromX509(it) }
            schemes to certs
        }.getOrDefault(SignatureSchemes() to emptyList())
    }

    private fun detectSchemesFast(apkFile: File): SignatureSchemes {
        // Lightweight header check for list display (full cryptographic verify happens on detail view)
        var hasV1 = false
        var hasV2 = false
        var hasV3 = false
        runCatching {
            ZipFile(apkFile).use { zip ->
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val name = entries.nextElement().name
                    if (name.startsWith("META-INF/") && (
                            name.endsWith(".RSA", true) ||
                                name.endsWith(".DSA", true) ||
                                name.endsWith(".EC", true)
                            )
                    ) {
                        hasV1 = true
                        break
                    }
                }
            }
            java.io.RandomAccessFile(apkFile, "r").use { raf ->
                val len = raf.length()
                val readSize = minOf(len, 65557L).toInt()
                val buf = ByteArray(readSize)
                raf.seek(len - readSize)
                raf.readFully(buf)
                var eocdIdx = -1
                for (i in readSize - 22 downTo 0) {
                    if (buf[i] == 0x50.toByte() && buf[i + 1] == 0x4b.toByte() &&
                        buf[i + 2] == 0x05.toByte() && buf[i + 3] == 0x06.toByte()
                    ) {
                        eocdIdx = i
                        break
                    }
                }
                if (eocdIdx >= 0 && eocdIdx + 20 <= readSize) {
                    val cdOffset = (buf[eocdIdx + 16].toLong() and 0xFF) or
                        ((buf[eocdIdx + 17].toLong() and 0xFF) shl 8) or
                        ((buf[eocdIdx + 18].toLong() and 0xFF) shl 16) or
                        ((buf[eocdIdx + 19].toLong() and 0xFF) shl 24)
                    if (cdOffset >= 24) {
                        val footer = ByteArray(24)
                        raf.seek(cdOffset - 24)
                        raf.readFully(footer)
                        val magic = String(footer, 8, 16, Charsets.US_ASCII)
                        if (magic == "APK Sig Block 42") {
                            val blockSize = readLittleEndianLong(footer, 0)
                            val blockStart = cdOffset - blockSize - 8
                            if (blockSize in 24L..(16L * 1024 * 1024) && blockStart >= 0) {
                                val pairsLen = (blockSize - 24).toInt()
                                val pairsBuf = ByteArray(pairsLen)
                                raf.seek(blockStart + 8)
                                raf.readFully(pairsBuf)
                                var pos = 0
                                while (pos + 12 <= pairsLen) {
                                    val entryLen = readLittleEndianLong(pairsBuf, pos)
                                    if (entryLen < 4 || pos + 8 + entryLen > pairsLen) break
                                    val id = readLittleEndianInt(pairsBuf, pos + 8)
                                    when (id) {
                                        0x7109871a -> hasV2 = true // APK Signature Scheme v2
                                        0xf05368c0.toInt() -> hasV3 = true // APK Signature Scheme v3
                                        0x1b93ad61 -> hasV3 = true // APK Signature Scheme v3.1
                                    }
                                    pos += 8 + entryLen.toInt()
                                }
                            }
                        }
                    }
                }
            }
        }
        return SignatureSchemes(v1 = hasV1, v2 = hasV2, v3 = hasV3, v4 = false)
    }

    private fun readLittleEndianInt(b: ByteArray, off: Int): Int =
        (b[off].toInt() and 0xFF) or
            ((b[off + 1].toInt() and 0xFF) shl 8) or
            ((b[off + 2].toInt() and 0xFF) shl 16) or
            ((b[off + 3].toInt() and 0xFF) shl 24)

    private fun readLittleEndianLong(b: ByteArray, off: Int): Long =
        (readLittleEndianInt(b, off).toLong() and 0xFFFFFFFFL) or
            ((readLittleEndianInt(b, off + 4).toLong() and 0xFFFFFFFFL) shl 32)

    private fun detectInstalledAbis(
        appInfo: ApplicationInfo,
        sourceFile: File?,
        splitDirs: List<String>,
    ): List<String> {
        val abis = sortedSetOf<String>()
        appInfo.nativeLibraryDir?.let { dirPath ->
            val dirName = File(dirPath).name
            val mapped = when (dirName) {
                "arm64" -> "arm64-v8a"
                "arm" -> "armeabi-v7a"
                "x86_64" -> "x86_64"
                "x86" -> "x86"
                else -> null
            }
            if (mapped != null) abis.add(mapped)
        }
        val filesToScan = buildList {
            if (sourceFile != null && sourceFile.exists() && sourceFile.canRead()) add(sourceFile)
            splitDirs.forEach { path ->
                val f = File(path)
                if (f.exists() && f.canRead()) add(f)
            }
        }
        filesToScan.forEach { file ->
            runCatching {
                ZipFile(file).use { zip ->
                    val entries = zip.entries()
                    while (entries.hasMoreElements()) {
                        val name = entries.nextElement().name
                        if (name.startsWith("lib/") && name.endsWith(".so")) {
                            val parts = name.split("/")
                            if (parts.size >= 3) abis.add(parts[1])
                        }
                    }
                }
            }
        }
        return abis.toList()
    }

    @Suppress("DEPRECATION")
    private fun signingQueryFlags(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }

    @Suppress("DEPRECATION")
    private fun getPackageInfoCompat(pm: PackageManager, pkgName: String, flags: Int): PackageInfo =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(pkgName, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            pm.getPackageInfo(pkgName, flags)
        }

    @Suppress("DEPRECATION")
    private fun extractCertsFromPackageInfo(pi: PackageInfo): Pair<List<CertificateInfo>, Boolean> {
        val rawCerts = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = pi.signingInfo
            if (signingInfo != null) {
                val hasMulti = signingInfo.hasMultipleSigners()
                val sigs = if (hasMulti) signingInfo.apkContentsSigners else signingInfo.signingCertificateHistory
                sigs.orEmpty().mapNotNull { sig ->
                    CertificateExtractor.fromEncodedBytes(sig.toByteArray()).getOrNull()
                } to hasMulti
            } else {
                emptyList<CertificateInfo>() to false
            }
        } else {
            val sigs = pi.signatures.orEmpty()
            sigs.mapNotNull { sig ->
                CertificateExtractor.fromEncodedBytes(sig.toByteArray()).getOrNull()
            } to (sigs.size > 1)
        }
        return rawCerts
    }

    fun isApksigAvailable(): Boolean = runCatching {
        ApkVerifier::class.java.name.isNotBlank()
    }.getOrDefault(false)
}
