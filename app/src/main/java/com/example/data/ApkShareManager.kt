package com.example.data

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.model.InstalledAppInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ApkShareManager(context: Context) {
    private val appContext = context.applicationContext
    private val authority = "${appContext.packageName}.fileprovider"

    private val sharedCacheDir: File
        get() = File(appContext.cacheDir, "shared_apks").apply {
            if (!exists()) mkdirs()
        }

    suspend fun cleanupStaleCache(maxAgeMillis: Long = 2 * 60 * 60 * 1000L) = withContext(Dispatchers.IO) {
        val cutoff = System.currentTimeMillis() - maxAgeMillis
        sharedCacheDir.listFiles()?.forEach { file ->
            if (file.lastModified() < cutoff) {
                file.delete()
            }
        }
    }

    suspend fun prepareSingleApkUri(app: InstalledAppInfo): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val sourceFile = File(app.sourceApkPath)
            require(sourceFile.exists() && sourceFile.canRead()) {
                "Source APK is not accessible"
            }
            val destFile = File(sharedCacheDir, app.suggestedApkFileName)
            copyFile(sourceFile, destFile)
            FileProvider.getUriForFile(appContext, authority, destFile)
        }
    }

    suspend fun prepareMultipleApkUris(apps: List<InstalledAppInfo>): Result<ArrayList<Uri>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val uris = ArrayList<Uri>(apps.size)
                val usedNames = mutableSetOf<String>()
                for (app in apps) {
                    val sourceFile = File(app.sourceApkPath)
                    require(sourceFile.exists() && sourceFile.canRead()) {
                        "Source APK for ${app.appName} is not accessible"
                    }
                    var targetName = app.suggestedApkFileName
                    if (!usedNames.add(targetName)) {
                        targetName = "${InstalledAppInfo.sanitizeFileName(app.packageName)}_${app.versionCode}.apk"
                        usedNames.add(targetName)
                    }
                    val destFile = File(sharedCacheDir, targetName)
                    copyFile(sourceFile, destFile)
                    uris.add(FileProvider.getUriForFile(appContext, authority, destFile))
                }
                uris
            }
        }

    suspend fun prepareSplitBundleZipUri(app: InstalledAppInfo): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val destFile = File(sharedCacheDir, app.suggestedBundleFileName)
            ZipOutputStream(BufferedOutputStream(FileOutputStream(destFile))).use { zipOut ->
                val filesToPack = buildList {
                    add("base.apk" to File(app.sourceApkPath))
                    app.splitApkPaths.forEachIndexed { index, path ->
                        val f = File(path)
                        val entryName = f.name.ifBlank { "split_$index.apk" }
                        add(entryName to f)
                    }
                }
                val usedEntries = mutableSetOf<String>()
                for ((rawName, file) in filesToPack) {
                    if (!file.exists() || !file.canRead()) continue
                    var entryName = rawName
                    if (!usedEntries.add(entryName)) {
                        entryName = "${usedEntries.size}_$rawName"
                        usedEntries.add(entryName)
                    }
                    zipOut.putNextEntry(ZipEntry(entryName))
                    FileInputStream(file).use { input ->
                        input.copyTo(zipOut, bufferSize = 64 * 1024)
                    }
                    zipOut.closeEntry()
                }
            }
            FileProvider.getUriForFile(appContext, authority, destFile)
        }
    }

    suspend fun exportApkToUri(app: InstalledAppInfo, destinationUri: Uri): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val sourceFile = File(app.sourceApkPath)
                require(sourceFile.exists() && sourceFile.canRead()) {
                    "Source APK is not accessible"
                }
                appContext.contentResolver.openOutputStream(destinationUri)?.use { output ->
                    FileInputStream(sourceFile).use { input ->
                        input.copyTo(output, bufferSize = 64 * 1024)
                    }
                } ?: error("Unable to open destination output stream")
                Unit
            }
        }

    fun createShareSingleApkIntent(app: InstalledAppInfo, uri: Uri, chooserTitle: String): Intent {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = APK_MIME_TYPE
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "${app.appName} v${app.versionName}")
            clipData = ClipData.newRawUri(app.suggestedApkFileName, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(sendIntent, chooserTitle).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun createShareBundleZipIntent(app: InstalledAppInfo, uri: Uri, chooserTitle: String): Intent {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = ZIP_MIME_TYPE
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "${app.appName} v${app.versionName} Bundle")
            clipData = ClipData.newRawUri(app.suggestedBundleFileName, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(sendIntent, chooserTitle).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun createShareMultipleApksIntent(uris: ArrayList<Uri>, chooserTitle: String): Intent {
        val sendIntent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = APK_MIME_TYPE
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            if (uris.isNotEmpty()) {
                val clip = ClipData.newRawUri("APKs", uris.first())
                for (i in 1 until uris.size) {
                    clip.addItem(ClipData.Item(uris[i]))
                }
                clipData = clip
            }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(sendIntent, chooserTitle).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun createOpenAppIntent(packageName: String): Intent? {
        return appContext.packageManager.getLaunchIntentForPackage(packageName)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun createAppDetailsSettingsIntent(packageName: String): Intent {
        return Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private fun copyFile(source: File, dest: File) {
        if (dest.exists() && dest.length() == source.length() && dest.lastModified() >= source.lastModified()) {
            return
        }
        FileInputStream(source).use { input ->
            FileOutputStream(dest).use { output ->
                input.copyTo(output, bufferSize = 64 * 1024)
            }
        }
    }

    companion object {
        const val APK_MIME_TYPE = "application/vnd.android.package-archive"
        const val ZIP_MIME_TYPE = "application/zip"
    }
}
