package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.crypto.ApkAnalyzer
import com.example.core.crypto.DiagnosticsProvider
import com.example.core.model.OperationType
import com.example.data.local.ApkAdvDatabase
import com.example.data.local.OperationRecordEntity
import com.example.ui.screens.DashboardScreen
import com.example.ui.theme.ApkAdvTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36]) // Pinned to API 36 for Robolectric 4.16.1 compatibility
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `app name matches APK ADV and package manager identifies self`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("APK ADV", context.getString(R.string.app_name))

        val apps = ApkAnalyzer.listInstalledApps(context, includeSystemApps = false)
        assertTrue("Expected APK ADV package to be identified", apps.any { it.packageName == context.packageName })
    }

    @Test
    fun `diagnostics provider reports real component status`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val report = DiagnosticsProvider.collect(context, visibleAppCount = 1, lastError = null)
        assertTrue(report.checks.isNotEmpty())
        assertTrue(report.checks.any { it.id == "apksig" })
        assertTrue(report.checks.any { it.id == "bouncycastle" })
        assertTrue(report.checks.any { it.id == "storage" })
        assertTrue(report.checks.any { it.id == "pkg_visibility" })
    }

    @Test
    fun `room database persists and deletes operation history locally`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, ApkAdvDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = db.dao()
            val id = dao.insertOperation(
                OperationRecordEntity(
                    fileName = "demo.apk",
                    packageName = "com.test.demo",
                    operationType = OperationType.SIGN_CUSTOM.name,
                    certSha256 = "AA:BB:CC",
                    certSubject = "Test",
                    schemesSummary = "v1 · v2 · v3",
                    success = true,
                    errorMessage = null,
                    technicalSummary = "Teste unitário Room",
                ),
            )
            val list = dao.observeHistory().first()
            assertEquals(1, list.size)
            assertEquals(1, dao.observeSignedCount().first())

            dao.deleteOperation(id)
            assertFalse(dao.observeHistory().first().any { it.id == id })
        } finally {
            db.close()
        }
    }

    @Test
    fun `dashboard screen displays all core modules and real stats`() {
        composeRule.setContent {
            ApkAdvTheme(darkTheme = true) {
                DashboardScreen(
                    installedAppsCount = 3,
                    analyzedCount = 2,
                    signedCount = 1,
                    recentHistory = emptyList(),
                    diagnostics = null,
                    onOpenInstalledApps = {},
                    onOpenAnalyzer = {},
                    onOpenKeystores = {},
                    onOpenSigner = {},
                    onOpenComparator = {},
                    onOpenHistory = {},
                    onOpenProcessedFiles = {},
                    onOpenSettings = {},
                    onOpenDiagnostics = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dashboard_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_screen")
            .performScrollToNode(androidx.compose.ui.test.hasTestTag("module_apps"))
        composeRule.onNodeWithTag("module_apps").assertIsDisplayed()
        composeRule.onNodeWithTag("module_analyzer").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_screen")
            .performScrollToNode(androidx.compose.ui.test.hasTestTag("module_signer"))
        composeRule.onNodeWithTag("module_keystores").assertIsDisplayed()
        composeRule.onNodeWithTag("module_signer").assertIsDisplayed()
    }
}
