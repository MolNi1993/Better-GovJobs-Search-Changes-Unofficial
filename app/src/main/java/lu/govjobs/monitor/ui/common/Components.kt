package lu.govjobs.monitor.ui.common

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.delay
import lu.govjobs.monitor.R
import lu.govjobs.monitor.domain.ProgressMath
import lu.govjobs.monitor.i18n.TextSource
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import lu.govjobs.monitor.domain.ScanProgress
import lu.govjobs.monitor.ui.theme.favoriteGold

@Composable
fun SectionCard(
    title: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            if (title != null) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
            }
            content()
        }
    }
}

@Composable
fun LabeledValue(label: String, value: String?, modifier: Modifier = Modifier) {
    if (value.isNullOrBlank()) return
    Column(modifier.padding(vertical = 4.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun StatTile(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    emphasise: Boolean = false
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = if (emphasise) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
    ) {
        Column(
            Modifier.padding(vertical = 12.dp, horizontal = 8.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (emphasise) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurface
            )
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                textAlign = TextAlign.Center,
                color = if (emphasise) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** Star that marks an offer as a favourite: filled = marked, outline = not marked. */
@Composable
fun FavoriteButton(favorite: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(onClick = onToggle, modifier = modifier) {
        Icon(
            painterResource(if (favorite) R.drawable.ic_star else R.drawable.ic_star_outline),
            contentDescription = stringResource(if (favorite) R.string.favorite_remove else R.string.favorite_add),
            tint = if (favorite) favoriteGold() else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun EmptyState(text: String, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun ScanProgressView(
    progress: ScanProgress,
    modifier: Modifier = Modifier,
    onCancel: (() -> Unit)? = null
) {
    // Ticks every second, so elapsed and remaining time move even between two progress events.
    val now by produceState(System.currentTimeMillis(), progress.startedAt) {
        while (true) {
            value = System.currentTimeMillis()
            delay(1_000)
        }
    }
    val elapsed = (now - progress.startedAt).coerceAtLeast(0L)
    val remaining = ProgressMath.remainingMs(progress.fraction, elapsed)
    val animated by animateFloatAsState(progress.fraction, label = "scanProgress")
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    SectionCard(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(progress.headline, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text(
                stringResource(R.string.progress_percent, ProgressMath.percent(progress.fraction)),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
        }
        if (!progress.detail.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(progress.detail, style = MaterialTheme.typography.bodySmall, color = muted, maxLines = 2)
        }
        Spacer(Modifier.height(12.dp))
        LinearProgressIndicator(progress = { animated }, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                stringResource(R.string.progress_elapsed, ProgressMath.formatDuration(elapsed)),
                style = MaterialTheme.typography.labelMedium,
                color = muted
            )
            Text(
                remaining?.let { stringResource(R.string.progress_remaining, ProgressMath.formatDuration(it)) }
                    ?: stringResource(R.string.progress_remaining_unknown),
                style = MaterialTheme.typography.labelMedium,
                color = muted
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(stringResource(R.string.progress_pages_short, progress.pagesLoaded), style = MaterialTheme.typography.labelSmall, color = muted)
            Text(stringResource(R.string.progress_jobs_found, progress.jobsFound), style = MaterialTheme.typography.labelSmall, color = muted)
            if (progress.detailsTotal > 0) {
                Text(
                    stringResource(R.string.progress_details_short, progress.detailsDone, progress.detailsTotal),
                    style = MaterialTheme.typography.labelSmall,
                    color = muted
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.progress_background_hint), style = MaterialTheme.typography.bodySmall, color = muted)
        if (onCancel != null) {
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onCancel) { Text(stringResource(R.string.progress_cancel)) }
        }
    }
}

/** [TextSource] backed by the current (language-wrapped) Compose context. */
@Composable
fun rememberTexts(): TextSource {
    val resources = LocalResources.current
    return remember(resources) {
        TextSource { id, args -> if (args.isEmpty()) resources.getString(id) else resources.getString(id, *args) }
    }
}

/** Finds the hosting activity behind wrapped contexts. */
fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}

@Composable
fun Gap(height: Int = 12) = Spacer(Modifier.height(height.dp))

@Composable
fun HGap(width: Int = 8) = Spacer(Modifier.width(width.dp))
