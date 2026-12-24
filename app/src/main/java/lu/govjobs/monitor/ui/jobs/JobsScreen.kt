package lu.govjobs.monitor.ui.jobs

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import lu.govjobs.monitor.R
import lu.govjobs.monitor.data.db.JobWithDetail
import lu.govjobs.monitor.domain.JobFilter
import lu.govjobs.monitor.domain.JobSort
import lu.govjobs.monitor.domain.JobTab
import lu.govjobs.monitor.ui.common.EmptyState
import lu.govjobs.monitor.ui.common.Gap

/** The job list with its tabs or, with a favourites [viewModel], the list of marked offers. */
@Composable
fun JobsScreen(
    viewModel: JobsViewModel,
    snackbarHostState: SnackbarHostState,
    onOpenJob: (String) -> Unit
) {
    val state by viewModel.state.collectAsState()
    val exporting by viewModel.exporting.collectAsState()
    val feedback by viewModel.exportFeedback.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // One list state per tab, created from the position saved in the ViewModel. The list leaves the
    // composition while the detail view (and the browser after it) is open; without this the
    // freshly created list would always start at the top again.
    val listState = remember(state.tab) {
        val saved = viewModel.scrollPositionOf(state.tab)
        LazyListState(saved.index, saved.offset)
    }
    LaunchedEffect(listState, state.tab) {
        val tab = state.tab
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
            .collect { (index, offset) -> viewModel.saveScrollPosition(tab, ScrollPosition(index, offset)) }
    }
    // A new search, sort or filter gives a different list, which should start at the top.
    // The first value after (re)entering the screen is only recorded, so a restored position stays.
    val inputs = Triple(state.query, state.sort, state.filter)
    var previousInputs by remember { mutableStateOf<Triple<String, JobSort, JobFilter>?>(null) }
    LaunchedEffect(inputs, state.loaded) {
        if (!state.loaded) return@LaunchedEffect
        val before = previousInputs
        previousInputs = inputs
        if (before != null && before != inputs) listState.scrollToItem(0)
    }

    val removedText = stringResource(R.string.favorite_removed)
    val undoLabel = stringResource(R.string.undo)
    fun toggleFavorite(item: JobWithDetail) {
        val key = item.job.identityKey
        val mark = item.favorite
        if (mark == null) {
            viewModel.addFavorite(key)
            return
        }
        viewModel.removeFavorite(key)
        // In the favourites list the offer vanishes at once, so an accidental tap can be undone.
        if (viewModel.favorites) scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                removedText, actionLabel = undoLabel, duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) viewModel.addFavorite(key, mark.addedAt)
        }
    }

    val shareLabel = stringResource(R.string.share)
    val shareTitle = stringResource(R.string.export_share_title)
    var showFilters by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showExportMenu by remember { mutableStateOf(false) }

    LaunchedEffect(feedback) {
        val current = feedback ?: return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(
            message = current.message,
            actionLabel = if (current.uri != null) shareLabel else null,
            withDismissAction = true
        )
        if (result == SnackbarResult.ActionPerformed) {
            viewModel.shareIntentFor(current)?.let { intent ->
                runCatching { context.startActivity(Intent.createChooser(intent, shareTitle)) }
            }
        }
        viewModel.dismissExportFeedback()
    }

    Column(Modifier.fillMaxSize()) {
        if (viewModel.favorites) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                Gap(16)
                Text(stringResource(R.string.nav_favorites), style = MaterialTheme.typography.headlineSmall)
                Text(
                    stringResource(R.string.favorites_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Gap(4)
            }
        } else PrimaryScrollableTabRow(
            selectedTabIndex = JobTab.listTabs.indexOf(state.tab),
            edgePadding = 8.dp
        ) {
            JobTab.listTabs.forEach { tab ->
                val count = state.counts[tab] ?: 0
                val tabLabel = stringResource(tab.labelRes)
                Tab(
                    selected = state.tab == tab,
                    onClick = { viewModel.selectTab(tab) },
                    text = {
                        if (count > 0 && tab != JobTab.ALL) {
                            BadgedBox(badge = { Badge { Text(count.toString()) } }) { Text(tabLabel) }
                        } else {
                            Text(if (tab == JobTab.ALL) "$tabLabel ($count)" else tabLabel)
                        }
                    }
                )
            }
        }

        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = state.query,
                onValueChange = viewModel::updateQuery,
                modifier = Modifier.weight(1f),
                singleLine = true,
                label = { Text(stringResource(R.string.search_local)) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
                trailingIcon = {
                    if (state.query.isNotEmpty()) {
                        IconButton(onClick = { viewModel.updateQuery("") }) {
                            Icon(painterResource(R.drawable.ic_clear), contentDescription = stringResource(R.string.search_clear))
                        }
                    }
                }
            )
            IconButton(onClick = { showFilters = true }) {
                if (state.filter.activeCount > 0) {
                    BadgedBox(badge = { Badge { Text(state.filter.activeCount.toString()) } }) {
                        Icon(painterResource(R.drawable.ic_filter), contentDescription = stringResource(R.string.filter))
                    }
                } else {
                    Icon(painterResource(R.drawable.ic_filter), contentDescription = stringResource(R.string.filter))
                }
            }
            Box2 {
                IconButton(onClick = { showSortMenu = true }) {
                    Icon(painterResource(R.drawable.ic_sort), contentDescription = stringResource(R.string.sort))
                }
                DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                    Text(
                        "  " + stringResource(R.string.sort_by),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(8.dp)
                    )
                    JobSort.optionsFor(viewModel.favorites).forEach { option ->
                        DropdownMenuItem(
                            text = { Text(stringResource(option.labelRes) + if (state.sort == option) "  ✓" else "") },
                            onClick = {
                                viewModel.selectSort(option)
                                showSortMenu = false
                            }
                        )
                    }
                }
            }
            Box2 {
                IconButton(onClick = { showExportMenu = true }, enabled = !exporting) {
                    Icon(painterResource(R.drawable.ic_share), contentDescription = stringResource(R.string.export))
                }
                DropdownMenu(expanded = showExportMenu, onDismissRequest = { showExportMenu = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.export_txt_compact)) },
                        onClick = { showExportMenu = false; viewModel.exportTxt(detailed = false) }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.export_txt_full)) },
                        onClick = { showExportMenu = false; viewModel.exportTxt(detailed = true) }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.export_pdf_compact)) },
                        onClick = { showExportMenu = false; viewModel.exportPdf(detailed = false) }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.export_pdf_full)) },
                        onClick = { showExportMenu = false; viewModel.exportPdf(detailed = true) }
                    )
                }
            }
        }

        if (exporting) LinearProgressIndicator(Modifier.fillMaxWidth())

        if (!state.loaded) {
            // Database not emitted yet: show nothing rather than a misleading "empty" message.
        } else if (state.jobs.isEmpty()) {
            EmptyState(
                stringResource(
                    when {
                        state.query.isNotEmpty() || state.filter.activeCount > 0 -> R.string.empty_filtered
                        state.tab == JobTab.FAVORITES -> R.string.empty_favorites
                        state.tab == JobTab.ALL -> R.string.empty_all
                        else -> R.string.empty_tab
                    }
                )
            )
        } else {
            LazyColumn(
                Modifier.fillMaxSize(),
                state = listState,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    start = 12.dp, end = 12.dp, top = 4.dp, bottom = 24.dp
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    Text(
                        stringResource(R.string.list_count, state.jobs.size, stringResource(state.sort.labelRes)),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                items(state.jobs, key = { it.job.identityKey }) { item ->
                    JobCard(
                        item = item,
                        onClick = { onOpenJob(item.job.identityKey) },
                        onToggleFavorite = { toggleFavorite(item) }
                    )
                }
                item { Gap(8) }
            }
        }
    }

    if (showFilters) {
        FilterSheet(
            filter = state.filter,
            options = state.options,
            onChange = viewModel::updateFilter,
            onClear = viewModel::clearFilter,
            onDismiss = { showFilters = false }
        )
    }
}

/** Tiny wrapper so a DropdownMenu can be anchored to its IconButton. */
@Composable
private fun Box2(content: @Composable () -> Unit) {
    androidx.compose.foundation.layout.Box { content() }
}
