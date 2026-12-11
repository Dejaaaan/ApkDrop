package com.example

import com.example.model.AppFilter
import com.example.model.AppSortOption
import com.example.model.InstalledAppInfo
import com.example.ui.ApkDropViewModel
import com.example.util.Formatters
import org.junit.Assert.assertEquals
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun `filter and sort installed apps works accurately`() {
        val sampleApps = listOf(
            sampleApp("com.alpha.notes", "Alpha Notes", 5_000_000L, isSystem = false, updated = 100L),
            sampleApp("com.android.settings", "Settings", 12_000_000L, isSystem = true, updated = 300L),
            sampleApp("com.zeta.music", "Zeta Music", 25_000_000L, isSystem = false, updated = 200L)
        )

        val userOnly = ApkDropViewModel.applyFilterAndSort(
            apps = sampleApps,
            query = "",
            filter = AppFilter.USER,
            sort = AppSortOption.NAME_ASC
        )
        assertEquals(listOf("Alpha Notes", "Zeta Music"), userOnly.map { it.appName })

        val systemSearch = ApkDropViewModel.applyFilterAndSort(
            apps = sampleApps,
            query = "settings",
            filter = AppFilter.SYSTEM,
            sort = AppSortOption.NAME_ASC
        )
        assertEquals(listOf("com.android.settings"), systemSearch.map { it.packageName })

        val sortedBySize = ApkDropViewModel.applyFilterAndSort(
            apps = sampleApps,
            query = "",
            filter = AppFilter.ALL,
            sort = AppSortOption.SIZE_DESC
        )
        assertEquals(listOf("Zeta Music", "Settings", "Alpha Notes"), sortedBySize.map { it.appName })

        val sortedByUpdated = ApkDropViewModel.applyFilterAndSort(
            apps = sampleApps,
            query = "",
            filter = AppFilter.ALL,
            sort = AppSortOption.UPDATED_DESC
        )
        assertEquals(listOf("Settings", "Zeta Music", "Alpha Notes"), sortedByUpdated.map { it.appName })
    }

    @Test
    fun `suggested apk filename sanitizes special characters`() {
        val app = sampleApp("com.example.demo", "My App: Pro / 2026!", 1024L, isSystem = false, updated = 1L)
        assertEquals("My_App_Pro_2026_1.0.apk", app.suggestedApkFileName)
        assertEquals("My_App_Pro_2026_1.0_bundle.zip", app.suggestedBundleFileName)
    }

    @Test
    fun `formatters format bytes accurately`() {
        assertEquals("0 B", Formatters.formatFileSize(0L))
        assertEquals("512 B", Formatters.formatFileSize(512L))
        assertEquals("1.0 KB", Formatters.formatFileSize(1024L))
        assertEquals("2.5 MB", Formatters.formatFileSize((2.5 * 1024 * 1024).toLong()))
    }

    private fun sampleApp(
        pkg: String,
        name: String,
        size: Long,
        isSystem: Boolean,
        updated: Long
    ) = InstalledAppInfo(
        packageName = pkg,
        appName = name,
        versionName = "1.0",
        versionCode = 1L,
        sourceApkPath = "/data/app/$pkg/base.apk",
        splitApkPaths = emptyList(),
        baseApkSizeBytes = size,
        totalSizeBytes = size,
        isSystemApp = isSystem,
        isUpdatedSystemApp = false,
        firstInstallTime = 50L,
        lastUpdateTime = updated,
        minSdkVersion = 24,
        targetSdkVersion = 36,
        hasLaunchIntent = true
    )
}
