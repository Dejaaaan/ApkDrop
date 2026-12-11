package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.data.ApkShareManager
import com.example.model.AppFilter
import com.example.model.AppSortOption
import com.example.model.InstalledAppInfo
import com.example.ui.components.AdBannerBar
import com.example.ui.components.AppDetailsContent
import com.example.ui.components.AppItemCard
import com.example.util.Formatters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApkDropScreen(
    isAdsReady: Boolean = false,
    viewModel: ApkDropViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    val saveApkLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(ApkShareManager.APK_MIME_TYPE)
    ) { uri ->
        viewModel.exportPendingApkTo(uri)
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is ApkDropEvent.LaunchChooser -> context.startActivity(event.intent)
                is ApkDropEvent.LaunchActivity -> context.startActivity(event.intent)
                is ApkDropEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
                is ApkDropEvent.RequestSaveApk -> saveApkLauncher.launch(event.suggestedFileName)
            }
        }
    }

    if (uiState.isSelectionMode) {
        BackHandler {
            viewModel.clearSelection()
        }
    }

    val copyPackageToClipboard: (String) -> Unit = { packageName ->
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Package Name", packageName))
        // Show confirmation in snackbar via coroutine not needed if using simple event, or reuse snackbar
    }

    var copiedMessage by remember { mutableStateOf<String?>(null) }
    val copiedText = stringResource(R.string.msg_package_copied)
    LaunchedEffect(copiedMessage) {
        val msg = copiedMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        copiedMessage = null
    }

    val primaryGlow = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
    val tertiaryGlow = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.08f)

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .drawBehind {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(primaryGlow, tertiaryGlow, androidx.compose.ui.graphics.Color.Transparent),
                        center = Offset(size.width * 0.85f, 0f),
                        radius = size.width * 0.9f
                    )
                )
            },
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = { AdBannerBar(isAdsReady = isAdsReady) }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val isExpandedWidth = maxWidth >= 840.dp
            val isMediumWidth = maxWidth >= 600.dp && maxWidth < 840.dp

            Row(modifier = Modifier.fillMaxSize()) {
                // Main list pane
                Box(
                    modifier = Modifier
                        .weight(if (isExpandedWidth) 0.58f else 1f)
                        .fillMaxHeight()
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize()
                    ) {
                        HeaderSection(
                            uiState = uiState,
                            onRefresh = viewModel::refreshApps,
                            onSortChange = viewModel::onSortChange,
                            onClearSelection = viewModel::clearSelection,
                            onSelectAll = viewModel::selectAllVisible
                        )

                        SearchAndFilterBar(
                            searchQuery = uiState.searchQuery,
                            selectedFilter = uiState.selectedFilter,
                            totalCount = uiState.allApps.size,
                            userCount = uiState.userAppsCount,
                            systemCount = uiState.systemAppsCount,
                            onSearchQueryChange = viewModel::onSearchQueryChange,
                            onFilterChange = viewModel::onFilterChange
                        )

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            when {
                                uiState.isLoading && uiState.allApps.isEmpty() -> {
                                    LoadingAppsState()
                                }
                                uiState.filteredApps.isEmpty() -> {
                                    EmptyAppsState(onResetFilters = viewModel::resetFilters)
                                }
                                isMediumWidth -> {
                                    LazyVerticalGrid(
                                        columns = GridCells.Fixed(2),
                                        contentPadding = PaddingValues(
                                            start = 16.dp,
                                            end = 16.dp,
                                            top = 4.dp,
                                            bottom = if (uiState.isSelectionMode) 96.dp else 24.dp
                                        ),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.fillMaxSize()
                                    ) {
                                        items(
                                            items = uiState.filteredApps,
                                            key = { it.packageName }
                                        ) { app ->
                                            AppItemCard(
                                                app = app,
                                                isSelected = app.packageName in uiState.selectedPackages,
                                                isSelectionMode = uiState.isSelectionMode,
                                                isInspected = isExpandedWidth && uiState.inspectedApp?.packageName == app.packageName,
                                                loadIcon = viewModel::loadAppIcon,
                                                onClick = {
                                                    if (uiState.isSelectionMode) {
                                                        viewModel.toggleSelection(app.packageName)
                                                    } else {
                                                        viewModel.inspectApp(app)
                                                    }
                                                },
                                                onLongClick = { viewModel.toggleSelection(app.packageName) },
                                                onShareClick = { viewModel.shareSingleApk(app) }
                                            )
                                        }
                                    }
                                }
                                else -> {
                                    LazyColumn(
                                        contentPadding = PaddingValues(
                                            start = 16.dp,
                                            end = 16.dp,
                                            top = 4.dp,
                                            bottom = if (uiState.isSelectionMode) 96.dp else 24.dp
                                        ),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .testTag("installed_apps_list")
                                    ) {
                                        items(
                                            items = uiState.filteredApps,
                                            key = { it.packageName }
                                        ) { app ->
                                            AppItemCard(
                                                app = app,
                                                isSelected = app.packageName in uiState.selectedPackages,
                                                isSelectionMode = uiState.isSelectionMode,
                                                isInspected = isExpandedWidth && uiState.inspectedApp?.packageName == app.packageName,
                                                loadIcon = viewModel::loadAppIcon,
                                                onClick = {
                                                    if (uiState.isSelectionMode) {
                                                        viewModel.toggleSelection(app.packageName)
                                                    } else {
                                                        viewModel.inspectApp(app)
                                                    }
                                                },
                                                onLongClick = { viewModel.toggleSelection(app.packageName) },
                                                onShareClick = { viewModel.shareSingleApk(app) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Multi-select floating action bar
                    androidx.compose.animation.AnimatedVisibility(
                        visible = uiState.isSelectionMode,
                        enter = slideInVertically(
                            initialOffsetY = { it },
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                        ) + fadeIn(),
                        exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            tonalElevation = 6.dp,
                            shadowElevation = 8.dp,
                            shape = MaterialTheme.shapes.large,
                            modifier = Modifier.widthIn(max = 520.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = stringResource(R.string.selected_count, uiState.selectedPackages.size),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Button(
                                    onClick = viewModel::shareSelectedApks,
                                    modifier = Modifier.testTag("share_selected_button"),
                                    shape = MaterialTheme.shapes.medium
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Share,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(
                                            R.string.action_share_selected,
                                            uiState.selectedPackages.size
                                        )
                                    )
                                }
                            }
                        }
                    }
                }

                // Expanded tablet/desktop side-by-side detail pane
                if (isExpandedWidth) {
                    VerticalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )
                    Box(
                        modifier = Modifier
                            .weight(0.42f)
                            .fillMaxHeight()
                            .padding(top = 16.dp)
                    ) {
                        val inspected = uiState.inspectedApp
                        if (inspected != null) {
                            AppDetailsContent(
                                app = inspected,
                                loadIcon = viewModel::loadAppIcon,
                                onShareApk = viewModel::shareSingleApk,
                                onShareBundle = viewModel::shareSplitBundleZip,
                                onSaveApk = viewModel::requestSaveApk,
                                onCopyPackage = { pkg ->
                                    copyPackageToClipboard(pkg)
                                    copiedMessage = copiedText
                                },
                                onOpenApp = viewModel::openApp,
                                onOpenSettings = viewModel::openAppSettings
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                                        modifier = Modifier.size(64.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Outlined.Inventory2,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(30.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = "Select an app to inspect or export its APK",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Preparing APK modal overlay
            val preparingMsg = uiState.preparingMessage
            if (preparingMsg != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 6.dp,
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(28.dp),
                                strokeWidth = 3.dp
                            )
                            Text(
                                text = preparingMsg,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            // Compact / Medium Bottom Sheet for App Details
            val inspectedApp = uiState.inspectedApp
            if (!isExpandedWidth && inspectedApp != null) {
                val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                ModalBottomSheet(
                    onDismissRequest = { viewModel.inspectApp(null) },
                    sheetState = sheetState,
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    AppDetailsContent(
                        app = inspectedApp,
                        loadIcon = viewModel::loadAppIcon,
                        onShareApk = {
                            viewModel.inspectApp(null)
                            viewModel.shareSingleApk(it)
                        },
                        onShareBundle = {
                            viewModel.inspectApp(null)
                            viewModel.shareSplitBundleZip(it)
                        },
                        onSaveApk = {
                            viewModel.inspectApp(null)
                            viewModel.requestSaveApk(it)
                        },
                        onCopyPackage = { pkg ->
                            copyPackageToClipboard(pkg)
                            copiedMessage = copiedText
                        },
                        onOpenApp = viewModel::openApp,
                        onOpenSettings = viewModel::openAppSettings
                    )
                }
            }
        }
    }
}

@Composable
private fun HeaderSection(
    uiState: ApkDropUiState,
    onRefresh: () -> Unit,
    onSortChange: (AppSortOption) -> Unit,
    onClearSelection: () -> Unit,
    onSelectAll: () -> Unit
) {
    var sortMenuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 18.dp, end = 10.dp, top = 12.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        if (uiState.isSelectionMode) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = onClearSelection,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.cd_close_selection)
                    )
                }
                Text(
                    text = stringResource(R.string.selected_count, uiState.selectedPackages.size),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            IconButton(
                onClick = onSelectAll,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(
                    imageVector = Icons.Filled.SelectAll,
                    contentDescription = stringResource(R.string.cd_select_all)
                )
            }
        } else {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = if (uiState.isLoading && uiState.allApps.isEmpty()) {
                        stringResource(R.string.loading_apps)
                    } else {
                        stringResource(
                            R.string.summary_apps_count,
                            uiState.filteredApps.size,
                            Formatters.formatFileSize(uiState.totalVisibleSizeBytes)
                        )
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Box {
                    IconButton(
                        onClick = { sortMenuExpanded = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("sort_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Sort,
                            contentDescription = stringResource(R.string.cd_sort_apps),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    DropdownMenu(
                        expanded = sortMenuExpanded,
                        onDismissRequest = { sortMenuExpanded = false }
                    ) {
                        SortMenuItem(
                            title = stringResource(R.string.sort_name),
                            selected = uiState.selectedSort == AppSortOption.NAME_ASC,
                            onClick = {
                                sortMenuExpanded = false
                                onSortChange(AppSortOption.NAME_ASC)
                            }
                        )
                        SortMenuItem(
                            title = stringResource(R.string.sort_size),
                            selected = uiState.selectedSort == AppSortOption.SIZE_DESC,
                            onClick = {
                                sortMenuExpanded = false
                                onSortChange(AppSortOption.SIZE_DESC)
                            }
                        )
                        SortMenuItem(
                            title = stringResource(R.string.sort_updated),
                            selected = uiState.selectedSort == AppSortOption.UPDATED_DESC,
                            onClick = {
                                sortMenuExpanded = false
                                onSortChange(AppSortOption.UPDATED_DESC)
                            }
                        )
                    }
                }

                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("refresh_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = stringResource(R.string.cd_refresh_apps),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun SortMenuItem(
    title: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    DropdownMenuItem(
        text = { Text(title) },
        trailingIcon = {
            if (selected) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        },
        onClick = onClick
    )
}

@Composable
private fun SearchAndFilterBar(
    searchQuery: String,
    selectedFilter: AppFilter,
    totalCount: Int,
    userCount: Int,
    systemCount: Int,
    onSearchQueryChange: (String) -> Unit,
    onFilterChange: (AppFilter) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            placeholder = {
                Text(
                    text = stringResource(R.string.search_placeholder),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(
                        onClick = { onSearchQueryChange("") },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("clear_search_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.cd_clear_search)
                        )
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .testTag("search_input")
        )

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                FilterChip(
                    selected = selectedFilter == AppFilter.ALL,
                    onClick = { onFilterChange(AppFilter.ALL) },
                    label = {
                        Text("${stringResource(R.string.filter_all)} ($totalCount)")
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    modifier = Modifier.testTag("filter_all")
                )
            }
            item {
                FilterChip(
                    selected = selectedFilter == AppFilter.USER,
                    onClick = { onFilterChange(AppFilter.USER) },
                    label = {
                        Text("${stringResource(R.string.filter_user)} ($userCount)")
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    modifier = Modifier.testTag("filter_user")
                )
            }
            item {
                FilterChip(
                    selected = selectedFilter == AppFilter.SYSTEM,
                    onClick = { onFilterChange(AppFilter.SYSTEM) },
                    label = {
                        Text("${stringResource(R.string.filter_system)} ($systemCount)")
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    modifier = Modifier.testTag("filter_system")
                )
            }
        }
    }
}

@Composable
private fun LoadingAppsState() {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            CircularProgressIndicator(strokeWidth = 3.dp)
            Text(
                text = stringResource(R.string.loading_apps),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun EmptyAppsState(
    onResetFilters: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.widthIn(max = 360.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_empty_apps),
                contentDescription = stringResource(R.string.empty_title),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth(0.75f)
                    .height(160.dp)
                    .clip(MaterialTheme.shapes.large)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.empty_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = stringResource(R.string.empty_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = onResetFilters,
                modifier = Modifier.testTag("reset_filters_button")
            ) {
                Text(stringResource(R.string.empty_action_reset))
            }
        }
    }
}
