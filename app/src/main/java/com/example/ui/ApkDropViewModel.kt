package com.example.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.ApkShareManager
import com.example.data.InstalledAppsRepository
import com.example.model.AppFilter
import com.example.model.AppSortOption
import com.example.model.InstalledAppInfo
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ApkDropUiState(
    val isLoading: Boolean = true,
    val allApps: List<InstalledAppInfo> = emptyList(),
    val filteredApps: List<InstalledAppInfo> = emptyList(),
    val searchQuery: String = "",
    val selectedFilter: AppFilter = AppFilter.ALL,
    val selectedSort: AppSortOption = AppSortOption.NAME_ASC,
    val selectedPackages: Set<String> = emptySet(),
    val inspectedApp: InstalledAppInfo? = null,
    val preparingMessage: String? = null,
    val userAppsCount: Int = 0,
    val systemAppsCount: Int = 0,
    val totalVisibleSizeBytes: Long = 0L,
    val pendingExportApp: InstalledAppInfo? = null
) {
    val isSelectionMode: Boolean
        get() = selectedPackages.isNotEmpty()
}

sealed interface ApkDropEvent {
    data class LaunchChooser(val intent: Intent) : ApkDropEvent
    data class LaunchActivity(val intent: Intent) : ApkDropEvent
    data class ShowMessage(val message: String) : ApkDropEvent
    data class RequestSaveApk(val suggestedFileName: String) : ApkDropEvent
}

class ApkDropViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = InstalledAppsRepository(application)
    private val shareManager = ApkShareManager(application)

    private val _uiState = MutableStateFlow(ApkDropUiState())
    val uiState: StateFlow<ApkDropUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<ApkDropEvent>()
    val events: SharedFlow<ApkDropEvent> = _events.asSharedFlow()

    init {
        viewModelScope.launch {
            shareManager.cleanupStaleCache()
        }
        refreshApps()
    }

    fun refreshApps() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            val apps = repository.getInstalledApps()
            val userCount = apps.count { !it.isSystemApp }
            val systemCount = apps.count { it.isSystemApp }
            _uiState.update { current ->
                val updatedInspect = current.inspectedApp?.let { inspected ->
                    apps.find { it.packageName == inspected.packageName }
                }
                val filtered = applyFilterAndSort(
                    apps = apps,
                    query = current.searchQuery,
                    filter = current.selectedFilter,
                    sort = current.selectedSort
                )
                current.copy(
                    isLoading = false,
                    allApps = apps,
                    filteredApps = filtered,
                    inspectedApp = updatedInspect,
                    userAppsCount = userCount,
                    systemAppsCount = systemCount,
                    totalVisibleSizeBytes = filtered.sumOf { it.baseApkSizeBytes }
                )
            }
        }
    }

    suspend fun loadAppIcon(packageName: String): ImageBitmap? {
        return repository.loadAppIcon(packageName)
    }

    fun onSearchQueryChange(query: String) {
        _uiState.update { current ->
            val filtered = applyFilterAndSort(
                apps = current.allApps,
                query = query,
                filter = current.selectedFilter,
                sort = current.selectedSort
            )
            current.copy(
                searchQuery = query,
                filteredApps = filtered,
                totalVisibleSizeBytes = filtered.sumOf { it.baseApkSizeBytes }
            )
        }
    }

    fun onFilterChange(filter: AppFilter) {
        _uiState.update { current ->
            val filtered = applyFilterAndSort(
                apps = current.allApps,
                query = current.searchQuery,
                filter = filter,
                sort = current.selectedSort
            )
            current.copy(
                selectedFilter = filter,
                filteredApps = filtered,
                totalVisibleSizeBytes = filtered.sumOf { it.baseApkSizeBytes }
            )
        }
    }

    fun onSortChange(sort: AppSortOption) {
        _uiState.update { current ->
            val filtered = applyFilterAndSort(
                apps = current.allApps,
                query = current.searchQuery,
                filter = current.selectedFilter,
                sort = sort
            )
            current.copy(
                selectedSort = sort,
                filteredApps = filtered
            )
        }
    }

    fun resetFilters() {
        _uiState.update { current ->
            val filtered = applyFilterAndSort(
                apps = current.allApps,
                query = "",
                filter = AppFilter.ALL,
                sort = current.selectedSort
            )
            current.copy(
                searchQuery = "",
                selectedFilter = AppFilter.ALL,
                filteredApps = filtered,
                totalVisibleSizeBytes = filtered.sumOf { it.baseApkSizeBytes }
            )
        }
    }

    fun inspectApp(app: InstalledAppInfo?) {
        _uiState.update { it.copy(inspectedApp = app) }
    }

    fun toggleSelection(packageName: String) {
        _uiState.update { current ->
            val next = if (packageName in current.selectedPackages) {
                current.selectedPackages - packageName
            } else {
                current.selectedPackages + packageName
            }
            current.copy(selectedPackages = next)
        }
    }

    fun selectAllVisible() {
        _uiState.update { current ->
            val visiblePkgs = current.filteredApps.map { it.packageName }.toSet()
            val next = if (current.selectedPackages.containsAll(visiblePkgs) && visiblePkgs.isNotEmpty()) {
                emptySet()
            } else {
                visiblePkgs
            }
            current.copy(selectedPackages = next)
        }
    }

    fun clearSelection() {
        _uiState.update { it.copy(selectedPackages = emptySet()) }
    }

    fun shareSingleApk(app: InstalledAppInfo) {
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            _uiState.update {
                it.copy(preparingMessage = ctx.getString(R.string.preparing_apk, app.appName))
            }
            val result = shareManager.prepareSingleApkUri(app)
            _uiState.update { it.copy(preparingMessage = null) }
            result.onSuccess { uri ->
                val title = ctx.getString(R.string.chooser_share_apk, app.appName)
                val intent = shareManager.createShareSingleApkIntent(app, uri, title)
                _events.emit(ApkDropEvent.LaunchChooser(intent))
            }.onFailure { err ->
                val msg = ctx.getString(R.string.msg_share_error, err.localizedMessage ?: "Unknown error")
                _events.emit(ApkDropEvent.ShowMessage(msg))
            }
        }
    }

    fun shareSplitBundleZip(app: InstalledAppInfo) {
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            _uiState.update {
                it.copy(preparingMessage = ctx.getString(R.string.preparing_apk, app.appName))
            }
            val result = shareManager.prepareSplitBundleZipUri(app)
            _uiState.update { it.copy(preparingMessage = null) }
            result.onSuccess { uri ->
                val title = ctx.getString(R.string.chooser_share_bundle, app.appName)
                val intent = shareManager.createShareBundleZipIntent(app, uri, title)
                _events.emit(ApkDropEvent.LaunchChooser(intent))
            }.onFailure { err ->
                val msg = ctx.getString(R.string.msg_share_error, err.localizedMessage ?: "Unknown error")
                _events.emit(ApkDropEvent.ShowMessage(msg))
            }
        }
    }

    fun shareSelectedApks() {
        val selectedPkgs = _uiState.value.selectedPackages
        if (selectedPkgs.isEmpty()) return
        val selectedApps = _uiState.value.allApps.filter { it.packageName in selectedPkgs }
        if (selectedApps.size == 1) {
            clearSelection()
            shareSingleApk(selectedApps.first())
            return
        }

        val ctx = getApplication<Application>()
        viewModelScope.launch {
            _uiState.update {
                it.copy(preparingMessage = ctx.getString(R.string.preparing_multiple_apks, selectedApps.size))
            }
            val result = shareManager.prepareMultipleApkUris(selectedApps)
            _uiState.update { it.copy(preparingMessage = null, selectedPackages = emptySet()) }
            result.onSuccess { uris ->
                val title = ctx.getString(R.string.chooser_share_multiple, uris.size)
                val intent = shareManager.createShareMultipleApksIntent(uris, title)
                _events.emit(ApkDropEvent.LaunchChooser(intent))
            }.onFailure { err ->
                val msg = ctx.getString(R.string.msg_share_error, err.localizedMessage ?: "Unknown error")
                _events.emit(ApkDropEvent.ShowMessage(msg))
            }
        }
    }

    fun requestSaveApk(app: InstalledAppInfo) {
        viewModelScope.launch {
            _uiState.update { it.copy(pendingExportApp = app) }
            _events.emit(ApkDropEvent.RequestSaveApk(app.suggestedApkFileName))
        }
    }

    fun exportPendingApkTo(destinationUri: Uri?) {
        val app = _uiState.value.pendingExportApp ?: return
        _uiState.update { it.copy(pendingExportApp = null) }
        if (destinationUri == null) return

        val ctx = getApplication<Application>()
        viewModelScope.launch {
            _uiState.update {
                it.copy(preparingMessage = ctx.getString(R.string.preparing_apk, app.appName))
            }
            val result = shareManager.exportApkToUri(app, destinationUri)
            _uiState.update { it.copy(preparingMessage = null) }
            result.onSuccess {
                _events.emit(ApkDropEvent.ShowMessage(ctx.getString(R.string.msg_apk_saved)))
            }.onFailure { err ->
                _events.emit(
                    ApkDropEvent.ShowMessage(
                        ctx.getString(R.string.msg_save_error, err.localizedMessage ?: "Unknown error")
                    )
                )
            }
        }
    }

    fun openApp(app: InstalledAppInfo) {
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            val intent = shareManager.createOpenAppIntent(app.packageName)
            if (intent != null) {
                _events.emit(ApkDropEvent.LaunchActivity(intent))
            } else {
                _events.emit(ApkDropEvent.ShowMessage(ctx.getString(R.string.msg_open_failed)))
            }
        }
    }

    fun openAppSettings(app: InstalledAppInfo) {
        viewModelScope.launch {
            _events.emit(ApkDropEvent.LaunchActivity(shareManager.createAppDetailsSettingsIntent(app.packageName)))
        }
    }

    companion object {
        fun applyFilterAndSort(
            apps: List<InstalledAppInfo>,
            query: String,
            filter: AppFilter,
            sort: AppSortOption
        ): List<InstalledAppInfo> {
            val trimmed = query.trim().lowercase()
            val filtered = apps.filter { app ->
                val matchesFilter = when (filter) {
                    AppFilter.ALL -> true
                    AppFilter.USER -> !app.isSystemApp
                    AppFilter.SYSTEM -> app.isSystemApp
                }
                val matchesQuery = trimmed.isEmpty() ||
                    app.appName.lowercase().contains(trimmed) ||
                    app.packageName.lowercase().contains(trimmed)
                matchesFilter && matchesQuery
            }

            return when (sort) {
                AppSortOption.NAME_ASC -> filtered.sortedBy { it.appName.lowercase() }
                AppSortOption.SIZE_DESC -> filtered.sortedByDescending { it.baseApkSizeBytes }
                AppSortOption.UPDATED_DESC -> filtered.sortedByDescending { it.lastUpdateTime }
            }
        }
    }
}
