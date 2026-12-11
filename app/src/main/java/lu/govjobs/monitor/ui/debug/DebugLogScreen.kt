package lu.govjobs.monitor.ui.debug

import android.content.Intent
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import lu.govjobs.monitor.AppContainer
import lu.govjobs.monitor.R
import lu.govjobs.monitor.data.export.Dates
import lu.govjobs.monitor.data.export.ExportResult
import lu.govjobs.monitor.debug.DebugLog
import lu.govjobs.monitor.ui.common.ConfirmDialog
import lu.govjobs.monitor.ui.common.EmptyState
import lu.govjobs.monitor.ui.common.Gap
import lu.govjobs.monitor.ui.common.SectionCard
import java.io.File
import java.io.RandomAccessFile

private const val VIEW_LIMIT_BYTES = 256 * 1024

/** Menu ⋮ → Debug log: list of the session files; view, share, save or delete them. */
@Composable
fun DebugLogScreen(
    container: AppContainer,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var refresh by remember { mutableIntStateOf(0) }
    var openFile by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    var files by remember { mutableStateOf<List<File>>(emptyList()) }
    var current by remember { mutableStateOf<File?>(null) }
    val deletedText = stringResource(R.string.debug_deleted)
    val shareTitle = stringResource(R.string.debug_share_title)

    LaunchedEffect(refresh) {
        files = withContext(Dispatchers.IO) {
            DebugLog.flush()
            current = DebugLog.currentFile()
            DebugLog.files(context)
        }
    }

    fun share(file: File) {
        DebugLog.flush()
        val uri = container.exportManager.uriFor(file)
        val intent = container.exportManager.shareIntent(uri, "text/plain", file.name)
        runCatching { context.startActivity(Intent.createChooser(intent, shareTitle)) }
    }

    fun save(file: File) {
        scope.launch {
            DebugLog.flush()
            val result = container.exportManager.writeFile(file.name, "text/plain", file)
            val message = when (result) {
                is ExportResult.Success -> container.texts.get(R.string.export_saved, result.displayName, result.location)
                is ExportResult.Failure -> result.message
            }
            snackbarHostState.showSnackbar(message)
        }
    }

    val selected = openFile?.let { name -> files.firstOrNull { it.name == name } }

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { if (openFile != null) openFile = null else onBack() }) {
                Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.back))
            }
            Text(
                selected?.name ?: stringResource(R.string.debug_screen_title),
                style = MaterialTheme.typography.titleMedium
            )
        }

        if (selected != null) {
            FileView(selected, onShare = { share(selected) }, onSave = { save(selected) })
            return@Column
        }

        SectionCard {
            Text(debugStatusText(), style = MaterialTheme.typography.bodyMedium)
            Gap(4)
            Text(
                stringResource(R.string.debug_screen_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (files.isNotEmpty()) {
                Gap(6)
                TextButton(onClick = { confirmDelete = true }) { Text(stringResource(R.string.debug_delete_all)) }
            }
        }
        Gap(8)
        if (files.isEmpty()) {
            EmptyState(stringResource(R.string.debug_empty))
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(files, key = { it.name }) { file ->
                    Card(
                        onClick = { openFile = file.name },
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                        )
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Text(file.name, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${Dates.dateTime(file.lastModified())} · ${sizeText(file.length())}" +
                                    if (file == current) " · " + stringResource(R.string.debug_current_session) else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                TextButton(onClick = { openFile = file.name }) { Text(stringResource(R.string.debug_view)) }
                                TextButton(onClick = { share(file) }) { Text(stringResource(R.string.share)) }
                                TextButton(onClick = { save(file) }) { Text(stringResource(R.string.debug_save)) }
                            }
                        }
                    }
                }
                item { Gap(20) }
            }
        }
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = stringResource(R.string.debug_delete_dialog),
            text = stringResource(R.string.debug_delete_text),
            confirmLabel = stringResource(R.string.debug_delete_all),
            onConfirm = {
                confirmDelete = false
                scope.launch {
                    withContext(Dispatchers.IO) { DebugLog.deleteAll(context) }
                    refresh++
                    snackbarHostState.showSnackbar(deletedText)
                }
            },
            onDismiss = { confirmDelete = false }
        )
    }
}

@Composable
private fun FileView(file: File, onShare: () -> Unit, onSave: () -> Unit) {
    var content by remember(file) { mutableStateOf<Pair<String, Boolean>?>(null) }
    LaunchedEffect(file) { content = withContext(Dispatchers.IO) { readTail(file) } }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = onShare) { Text(stringResource(R.string.share)) }
        OutlinedButton(onClick = onSave) { Text(stringResource(R.string.debug_save)) }
    }
    Gap(6)
    val loaded = content ?: return
    if (loaded.second) {
        Text(
            stringResource(R.string.debug_truncated, VIEW_LIMIT_BYTES / 1024),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Gap(4)
    }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .horizontalScroll(rememberScrollState())
    ) {
        Text(loaded.first, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
        Gap(24)
    }
}

@Composable
fun debugStatusText(): String {
    val until = DebugLog.activeUntil()
    return when {
        !DebugLog.isActive() -> stringResource(R.string.debug_status_inactive)
        until != null -> stringResource(R.string.debug_status_active_until, Dates.dateTime(until))
        else -> stringResource(R.string.debug_status_active)
    }
}

/** Last part of a (possibly large) log file; second = true when it was cut. */
private fun readTail(file: File): Pair<String, Boolean> = runCatching {
    RandomAccessFile(file, "r").use { raf ->
        val length = raf.length()
        val start = (length - VIEW_LIMIT_BYTES).coerceAtLeast(0L)
        raf.seek(start)
        val bytes = ByteArray((length - start).toInt())
        raf.readFully(bytes)
        String(bytes, Charsets.UTF_8) to (start > 0)
    }
}.getOrElse { (it.message ?: "") to false }

private fun sizeText(bytes: Long): String = when {
    bytes >= 1024 * 1024 -> String.format(java.util.Locale.ROOT, "%.1f MB", bytes / 1048576.0)
    bytes >= 1024 -> "${bytes / 1024} KB"
    else -> "$bytes B"
}
