package com.example.data

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.pm.PackageInfoCompat
import com.example.model.InstalledAppInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class InstalledAppsRepository(context: Context) {
    private val appContext = context.applicationContext
    private val packageManager: PackageManager = appContext.packageManager

    // Cache decoded app icons in memory for smooth scrolling
    private val iconCache = LruCache<String, ImageBitmap>(180)

    suspend fun getInstalledApps(): List<InstalledAppInfo> = withContext(Dispatchers.IO) {
        val packages: List<PackageInfo> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.getInstalledPackages(PackageManager.PackageInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            packageManager.getInstalledPackages(0)
        }

        packages.mapNotNull { pkgInfo ->
            val appInfo = pkgInfo.applicationInfo ?: return@mapNotNull null
            val sourceDir = appInfo.publicSourceDir?.takeIf { it.isNotBlank() }
                ?: appInfo.sourceDir?.takeIf { it.isNotBlank() }
                ?: return@mapNotNull null

            val sourceFile = File(sourceDir)
            if (!sourceFile.exists() || !sourceFile.canRead()) {
                return@mapNotNull null
            }

            val splitPaths = appInfo.splitPublicSourceDirs
                ?.filter { path ->
                    val f = File(path)
                    f.exists() && f.canRead()
                }
                ?: appInfo.splitSourceDirs
                    ?.filter { path ->
                        val f = File(path)
                        f.exists() && f.canRead()
                    }
                ?: emptyList()

            val baseSize = sourceFile.length()
            val splitsSize = splitPaths.sumOf { File(it).length() }
            val label = runCatching {
                appInfo.loadLabel(packageManager).toString().trim()
            }.getOrDefault(pkgInfo.packageName).ifBlank { pkgInfo.packageName }

            val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            val isUpdatedSystem = (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
            val hasLaunchIntent = packageManager.getLaunchIntentForPackage(pkgInfo.packageName) != null

            InstalledAppInfo(
                packageName = pkgInfo.packageName,
                appName = label,
                versionName = pkgInfo.versionName?.ifBlank { null } ?: "1.0",
                versionCode = PackageInfoCompat.getLongVersionCode(pkgInfo),
                sourceApkPath = sourceDir,
                splitApkPaths = splitPaths,
                baseApkSizeBytes = baseSize,
                totalSizeBytes = baseSize + splitsSize,
                isSystemApp = isSystem,
                isUpdatedSystemApp = isUpdatedSystem,
                firstInstallTime = pkgInfo.firstInstallTime,
                lastUpdateTime = pkgInfo.lastUpdateTime,
                minSdkVersion = appInfo.minSdkVersion,
                targetSdkVersion = appInfo.targetSdkVersion,
                hasLaunchIntent = hasLaunchIntent
            )
        }.sortedBy { it.appName.lowercase() }
    }

    suspend fun loadAppIcon(packageName: String): ImageBitmap? {
        iconCache.get(packageName)?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                val drawable = packageManager.getApplicationIcon(packageName)
                val bitmap = drawableToBitmap(drawable, targetSizePx = 128)
                val imageBitmap = bitmap.asImageBitmap()
                iconCache.put(packageName, imageBitmap)
                imageBitmap
            }.getOrNull()
        }
    }

    private fun drawableToBitmap(drawable: Drawable, targetSizePx: Int): Bitmap {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            val bmp = drawable.bitmap
            if (bmp.width <= targetSizePx && bmp.height <= targetSizePx) {
                return bmp
            }
            return Bitmap.createScaledBitmap(bmp, targetSizePx, targetSizePx, true)
        }
        val width = drawable.intrinsicWidth.takeIf { it > 0 }?.coerceAtMost(targetSizePx) ?: targetSizePx
        val height = drawable.intrinsicHeight.takeIf { it > 0 }?.coerceAtMost(targetSizePx) ?: targetSizePx
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bitmap
    }
}
