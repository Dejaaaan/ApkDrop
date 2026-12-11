package com.example.model

data class InstalledAppInfo(
    val packageName: String,
    val appName: String,
    val versionName: String,
    val versionCode: Long,
    val sourceApkPath: String,
    val splitApkPaths: List<String>,
    val baseApkSizeBytes: Long,
    val totalSizeBytes: Long,
    val isSystemApp: Boolean,
    val isUpdatedSystemApp: Boolean,
    val firstInstallTime: Long,
    val lastUpdateTime: Long,
    val minSdkVersion: Int,
    val targetSdkVersion: Int,
    val hasLaunchIntent: Boolean
) {
    val isSplitApk: Boolean
        get() = splitApkPaths.isNotEmpty()

    val splitCount: Int
        get() = splitApkPaths.size

    val suggestedApkFileName: String
        get() = "${sanitizeFileName(appName.ifBlank { packageName })}_${sanitizeFileName(versionName)}.apk"

    val suggestedBundleFileName: String
        get() = "${sanitizeFileName(appName.ifBlank { packageName })}_${sanitizeFileName(versionName)}_bundle.zip"

    companion object {
        fun sanitizeFileName(raw: String): String {
            val cleaned = raw
                .trim()
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .replace(Regex("_+"), "_")
                .trim('_')
            return cleaned.ifBlank { "app" }
        }
    }
}

enum class AppFilter {
    ALL,
    USER,
    SYSTEM
}

enum class AppSortOption {
    NAME_ASC,
    SIZE_DESC,
    UPDATED_DESC
}
