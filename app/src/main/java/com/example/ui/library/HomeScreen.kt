package com.example.ui.library

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.SortOption
import com.example.data.model.VideoRecord
import com.example.data.model.WatchedFolder
import com.example.ui.components.VideoListItem
import kotlinx.coroutines.launch

private enum class HomeTab {
    ALL_VIDEOS,
    FOLDERS
}

@Composable
fun HomeScreen(
    viewModel: LibraryViewModel,
    onPlayVideo: (video: VideoRecord, queue: List<VideoRecord>) -> Unit,
    onOpenFolder: (WatchedFolder) -> Unit,
    onOpenSettings: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val pagerState = rememberPagerState(pageCount = { HomeTab.entries.size })
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var addMenuExpanded by remember { mutableStateOf(false) }
    var permissionDeniedOnce by remember { mutableStateOf(false) }

    val requiredPermissions = remember {
        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            )
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
                Manifest.permission.READ_MEDIA_VIDEO
            )
            else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }

    val hasAnyVideoPermission = {
        requiredPermissions.any { perm ->
            ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
        }
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            viewModel.addSafFolder(uri)
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.openDirectVideo(uri) { video ->
                onPlayVideo(video, listOf(video))
            }
        }
    }

    val scanPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = results.values.any { it } || hasAnyVideoPermission()
        if (granted) {
            permissionDeniedOnce = false
            viewModel.scanDeviceVideos()
        } else {
            permissionDeniedOnce = true
        }
    }

    // Automatically request permission on install / first launch and auto-scan device videos
    LaunchedEffect(Unit) {
        if (!viewModel.hasAttemptedStartupScan) {
            viewModel.markStartupScanAttempted()
            if (hasAnyVideoPermission()) {
                viewModel.scanDeviceVideos()
            } else {
                scanPermissionLauncher.launch(requiredPermissions)
            }
        }
    }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearStatus()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                    )
            ) {
                HomeTopBar(
                    isSearchActive = state.isSearchActive,
                    searchQuery = state.searchQuery,
                    onSearchToggle = { viewModel.setSearchActive(!state.isSearchActive) },
                    onSearchQueryChange = viewModel::updateSearchQuery,
                    addMenuExpanded = addMenuExpanded,
                    onAddMenuToggle = { addMenuExpanded = it },
                    onSelectFolder = {
                        addMenuExpanded = false
                        folderPickerLauncher.launch(null)
                    },
                    onOpenSingleFile = {
                        addMenuExpanded = false
                        filePickerLauncher.launch(arrayOf("video/*"))
                    },
                    onRefresh = {
                        addMenuExpanded = false
                        viewModel.refreshLibrary()
                        if (hasAnyVideoPermission()) {
                            viewModel.scanDeviceVideos()
                        }
                    },
                    onOpenSettings = onOpenSettings
                )
                if (state.isScanning) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.outline
                    )
                } else {
                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline)
                }
            }
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val useNavigationRail = maxWidth >= 840.dp
            val gridColumns = if (maxWidth >= 580.dp) 2 else 1
            val contentWidth = if (useNavigationRail) maxWidth - 80.dp else maxWidth
            val colWidth = contentWidth / gridColumns
            val thumbnailWidth = (colWidth * 0.30f).coerceIn(96.dp, 132.dp)

            Row(modifier = Modifier.fillMaxSize()) {
                if (useNavigationRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.background,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Spacer(modifier = Modifier.height(12.dp))
                        NavigationRailItem(
                            selected = pagerState.currentPage == HomeTab.ALL_VIDEOS.ordinal,
                            onClick = {
                                coroutineScope.launch {
                                    pagerState.animateScrollToPage(HomeTab.ALL_VIDEOS.ordinal)
                                }
                            },
                            icon = {
                                Icon(Icons.Outlined.VideoLibrary, contentDescription = null)
                            },
                            label = {
                                Text(
                                    text = stringResource(R.string.all_videos),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.onBackground,
                                selectedTextColor = MaterialTheme.colorScheme.onBackground,
                                indicatorColor = MaterialTheme.colorScheme.surfaceVariant,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            modifier = Modifier.testTag("tab_all_videos")
                        )
                        NavigationRailItem(
                            selected = pagerState.currentPage == HomeTab.FOLDERS.ordinal,
                            onClick = {
                                coroutineScope.launch {
                                    pagerState.animateScrollToPage(HomeTab.FOLDERS.ordinal)
                                }
                            },
                            icon = {
                                Icon(Icons.Outlined.Folder, contentDescription = null)
                            },
                            label = {
                                Text(
                                    text = stringResource(R.string.folders),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.onBackground,
                                selectedTextColor = MaterialTheme.colorScheme.onBackground,
                                indicatorColor = MaterialTheme.colorScheme.surfaceVariant,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            modifier = Modifier.testTag("tab_folders")
                        )
                    }
                    VerticalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline)
                }

                Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    if (!useNavigationRail) {
                        val selectedIndex = pagerState.currentPage
                        TabRow(
                            selectedTabIndex = selectedIndex,
                            containerColor = MaterialTheme.colorScheme.background,
                            contentColor = MaterialTheme.colorScheme.onBackground,
                            indicator = { tabPositions ->
                                if (selectedIndex < tabPositions.size) {
                                    TabRowDefaults.SecondaryIndicator(
                                        modifier = Modifier.tabIndicatorOffset(tabPositions[selectedIndex]),
                                        height = 2.dp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            },
                            divider = {
                                HorizontalDivider(
                                    thickness = 0.5.dp,
                                    color = MaterialTheme.colorScheme.outline
                                )
                            }
                        ) {
                            Tab(
                                selected = selectedIndex == HomeTab.ALL_VIDEOS.ordinal,
                                onClick = {
                                    coroutineScope.launch {
                                        pagerState.animateScrollToPage(HomeTab.ALL_VIDEOS.ordinal)
                                    }
                                },
                                text = {
                                    Text(
                                        text = stringResource(R.string.all_videos),
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                },
                                selectedContentColor = MaterialTheme.colorScheme.onBackground,
                                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("tab_all_videos")
                            )
                            Tab(
                                selected = selectedIndex == HomeTab.FOLDERS.ordinal,
                                onClick = {
                                    coroutineScope.launch {
                                        pagerState.animateScrollToPage(HomeTab.FOLDERS.ordinal)
                                    }
                                },
                                text = {
                                    Text(
                                        text = stringResource(R.string.folders),
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                },
                                selectedContentColor = MaterialTheme.colorScheme.onBackground,
                                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("tab_folders")
                            )
                        }
                    }

                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize()
                    ) { page ->
                        when (HomeTab.entries[page]) {
                            HomeTab.ALL_VIDEOS -> AllVideosTabContent(
                                state = state,
                                gridColumns = gridColumns,
                                thumbnailWidth = thumbnailWidth,
                                permissionDeniedOnce = permissionDeniedOnce,
                                sortMenuExpanded = sortMenuExpanded,
                                onSortMenuExpandedChange = { sortMenuExpanded = it },
                                onSelectSort = viewModel::setSortOption,
                                onRefresh = {
                                    viewModel.refreshLibrary()
                                    if (hasAnyVideoPermission()) {
                                        viewModel.scanDeviceVideos()
                                    }
                                },
                                onRequestPermission = {
                                    scanPermissionLauncher.launch(requiredPermissions)
                                },
                                onPlayVideo = onPlayVideo,
                                onResetProgress = viewModel::resetProgress
                            )

                            HomeTab.FOLDERS -> FoldersTabContent(
                                folders = state.folders,
                                folderVideoCounts = state.folderVideoCounts,
                                gridColumns = gridColumns,
                                searchQuery = state.searchQuery,
                                onSelectFolder = { folderPickerLauncher.launch(null) },
                                onOpenFolder = onOpenFolder,
                                onRemoveFolder = viewModel::removeFolder
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AllVideosTabContent(
    state: LibraryUiState,
    gridColumns: Int,
    thumbnailWidth: Dp,
    permissionDeniedOnce: Boolean,
    sortMenuExpanded: Boolean,
    onSortMenuExpandedChange: (Boolean) -> Unit,
    onSelectSort: (SortOption) -> Unit,
    onRefresh: () -> Unit,
    onRequestPermission: () -> Unit,
    onPlayVideo: (VideoRecord, List<VideoRecord>) -> Unit,
    onResetProgress: (String) -> Unit
) {
    if (state.allVideos.isEmpty() && !state.isScanning) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier.widthIn(max = 360.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val message = when {
                    state.searchQuery.isNotBlank() ->
                        stringResource(R.string.no_search_results, state.searchQuery)
                    permissionDeniedOnce ->
                        stringResource(R.string.permission_denied_scan)
                    else ->
                        "No videos found on device storage."
                }
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                if (permissionDeniedOnce && state.searchQuery.isBlank()) {
                    Button(
                        onClick = onRequestPermission,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("Allow Storage Access")
                    }
                }
            }
        }
        return
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(gridColumns),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 32.dp)
    ) {
        if (state.allVideos.isNotEmpty()) {
            item(key = "header_all", span = { GridItemSpan(gridColumns) }) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${state.allVideos.size} video${if (state.allVideos.size == 1) "" else "s"}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onRefresh,
                            modifier = Modifier.testTag("refresh_library_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = stringResource(R.string.cd_refresh_library),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Box {
                            IconButton(
                                onClick = { onSortMenuExpandedChange(true) },
                                modifier = Modifier.testTag("sort_videos_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.Sort,
                                    contentDescription = stringResource(R.string.cd_sort),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = sortMenuExpanded,
                                onDismissRequest = { onSortMenuExpandedChange(false) },
                                containerColor = MaterialTheme.colorScheme.surface
                            ) {
                                SortOption.entries.forEach { option ->
                                    val label = when (option) {
                                        SortOption.NAME -> stringResource(R.string.sort_name)
                                        SortOption.DATE -> stringResource(R.string.sort_date)
                                        SortOption.SIZE -> stringResource(R.string.sort_size)
                                    }
                                    val selected = state.sortOption == option
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = if (selected) "✓  $label" else "    $label",
                                                style = MaterialTheme.typography.bodyMedium
                                            )
                                        },
                                        onClick = {
                                            onSortMenuExpandedChange(false)
                                            onSelectSort(option)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            items(
                items = state.allVideos,
                key = { "all_${it.uriString}" }
            ) { video ->
                Column {
                    VideoListItem(
                        video = video,
                        thumbnailWidth = thumbnailWidth,
                        onClick = { onPlayVideo(video, state.allVideos) },
                        onStartFromBeginning = {
                            onResetProgress(video.uriString)
                            onPlayVideo(
                                video.copy(lastPositionMs = 0L, isCompleted = false),
                                state.allVideos
                            )
                        }
                    )
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun FoldersTabContent(
    folders: List<WatchedFolder>,
    folderVideoCounts: Map<String, Int>,
    gridColumns: Int,
    searchQuery: String,
    onSelectFolder: () -> Unit,
    onOpenFolder: (WatchedFolder) -> Unit,
    onRemoveFolder: (String) -> Unit
) {
    val filteredFolders = remember(folders, searchQuery) {
        if (searchQuery.isBlank()) folders
        else folders.filter { it.displayName.contains(searchQuery.trim(), ignoreCase = true) }
    }

    if (filteredFolders.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier.widthIn(max = 360.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (searchQuery.isBlank()) {
                        stringResource(R.string.no_folders_title)
                    } else {
                        stringResource(R.string.no_search_results, searchQuery)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                if (searchQuery.isBlank()) {
                    Button(
                        onClick = onSelectFolder,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text(stringResource(R.string.action_select_folder))
                    }
                }
            }
        }
        return
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(gridColumns),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp)
    ) {
        items(
            items = filteredFolders,
            key = { "folder_tab_${it.treeUri}" }
        ) { folder ->
            val count = folderVideoCounts[folder.treeUri] ?: 0
            Column {
                FolderRowItem(
                    folder = folder,
                    videoCount = count,
                    onClick = { onOpenFolder(folder) },
                    onRemoveFolder = { onRemoveFolder(folder.treeUri) }
                )
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
        }
    }
}

@Composable
private fun HomeTopBar(
    isSearchActive: Boolean,
    searchQuery: String,
    onSearchToggle: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    addMenuExpanded: Boolean,
    onAddMenuToggle: (Boolean) -> Unit,
    onSelectFolder: () -> Unit,
    onOpenSingleFile: () -> Unit,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isSearchActive) {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Box(modifier = Modifier.weight(1f)) {
                if (searchQuery.isEmpty()) {
                    Text(
                        text = stringResource(R.string.search_videos_hint),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                BasicTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onBackground
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("search_videos_input")
                )
            }
            IconButton(
                onClick = onSearchToggle,
                modifier = Modifier.testTag("close_search_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.cd_close_search),
                    tint = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.size(22.dp)
                )
            }
        } else {
            MinimalAppLogo(modifier = Modifier.size(24.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            IconButton(
                onClick = onSearchToggle,
                modifier = Modifier.testTag("search_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = stringResource(R.string.cd_search),
                    tint = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.size(22.dp)
                )
            }

            Box {
                IconButton(
                    onClick = { onAddMenuToggle(true) },
                    modifier = Modifier.testTag("add_media_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CreateNewFolder,
                        contentDescription = stringResource(R.string.cd_add_folder),
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(22.dp)
                    )
                }
                DropdownMenu(
                    expanded = addMenuExpanded,
                    onDismissRequest = { onAddMenuToggle(false) },
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    DropdownMenuItem(
                        leadingIcon = {
                            Icon(Icons.Outlined.CreateNewFolder, contentDescription = null)
                        },
                        text = { Text(stringResource(R.string.action_select_folder)) },
                        onClick = onSelectFolder
                    )
                    DropdownMenuItem(
                        leadingIcon = {
                            Icon(Icons.Outlined.VideoFile, contentDescription = null)
                        },
                        text = { Text(stringResource(R.string.action_open_file)) },
                        onClick = onOpenSingleFile
                    )
                    DropdownMenuItem(
                        leadingIcon = {
                            Icon(Icons.Outlined.Refresh, contentDescription = null)
                        },
                        text = { Text(stringResource(R.string.cd_refresh_library)) },
                        onClick = onRefresh
                    )
                }
            }

            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier.testTag("settings_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = stringResource(R.string.cd_settings),
                    tint = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun MinimalAppLogo(modifier: Modifier = Modifier) {
    val strokeColor = MaterialTheme.colorScheme.onBackground
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val radius = minOf(w, h) * 0.43f
        drawCircle(
            color = strokeColor,
            radius = radius,
            style = Stroke(width = w * 0.085f)
        )
        val playPath = Path().apply {
            moveTo(w * 0.41f, h * 0.34f)
            lineTo(w * 0.67f, h * 0.50f)
            lineTo(w * 0.41f, h * 0.66f)
            close()
        }
        drawPath(path = playPath, color = strokeColor, style = Fill)
        drawPath(
            path = playPath,
            color = strokeColor,
            style = Stroke(width = w * 0.075f, join = StrokeJoin.Round)
        )
    }
}

@Composable
private fun FolderRowItem(
    folder: WatchedFolder,
    videoCount: Int,
    onClick: () -> Unit,
    onRemoveFolder: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .border(0.8.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.Folder,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = folder.displayName,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "$videoCount video${if (videoCount == 1) "" else "s"}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        IconButton(
            onClick = onRemoveFolder,
            modifier = Modifier.testTag("remove_folder_${folder.treeUri.hashCode()}")
        ) {
            Icon(
                imageVector = Icons.Outlined.DeleteOutline,
                contentDescription = stringResource(R.string.remove_folder),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
