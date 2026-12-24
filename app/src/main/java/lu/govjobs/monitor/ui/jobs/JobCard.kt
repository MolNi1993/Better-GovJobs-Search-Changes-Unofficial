package lu.govjobs.monitor.ui.jobs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import lu.govjobs.monitor.R
import lu.govjobs.monitor.data.db.JobWithDetail
import lu.govjobs.monitor.data.export.Dates
import lu.govjobs.monitor.domain.ChangeState
import lu.govjobs.monitor.domain.JobQuery
import lu.govjobs.monitor.ui.common.FavoriteButton
import lu.govjobs.monitor.ui.common.Gap
import lu.govjobs.monitor.ui.theme.seenGreen

@Composable
fun JobCard(
    item: JobWithDetail,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier
) {
    val job = item.job
    val state = ChangeState.fromName(job.lastChangeState)
    val seenAt = job.seenAt

    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = when {
                seenAt != null -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.18f)
                state == ChangeState.NEW -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(Modifier.padding(14.dp)) {
            // The offset lines the star up with the card's padding despite its 48 dp touch target.
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    if (seenAt != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                painterResource(R.drawable.ic_check_circle),
                                contentDescription = null,
                                tint = seenGreen(),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                "  " + stringResource(R.string.seen_at, Dates.dateTime(seenAt)),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = seenGreen()
                            )
                        }
                        Gap(6)
                    }
                    Text(
                        job.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Gap(6)
                    Text(
                        JobQuery.organisationOf(item),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (job.ministry != null && job.administration != null && job.ministry != job.administration) {
                        Text(
                            job.ministry,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                FavoriteButton(
                    favorite = item.favorite != null,
                    onToggle = onToggleFavorite,
                    modifier = Modifier.offset(x = 10.dp, y = (-10).dp)
                )
            }
            Gap(8)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                job.normalizedCareerGroup?.let { Chip(it) }
                job.applicationDeadline?.let { Chip(stringResource(R.string.deadline_chip, it)) }
                job.status?.let { Chip(it) }
                job.contractType?.let { Chip(shortenContract(it)) }
                job.workload?.let { Chip(it) }
            }
            if (state == ChangeState.NEW) {
                Gap(8)
                Text(
                    stringResource(R.string.discovered_at, Dates.dateTime(job.firstSeenAt)),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            if (state == ChangeState.CHANGED) {
                Gap(8)
                Text(
                    stringResource(R.string.changed_at, Dates.dateTime(job.lastChangedAt)),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.tertiary
                )
            }
            if (state == ChangeState.REAPPEARED) {
                Gap(8)
                Text(
                    stringResource(R.string.reappeared_first_seen, Dates.date(job.firstSeenAt)),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.tertiary
                )
            }
            if (state == ChangeState.REMOVED) {
                Gap(8)
                Text(
                    stringResource(R.string.removed_at, Dates.dateTime(job.lastChangedAt)),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun Chip(label: String) {
    SuggestionChip(
        onClick = {},
        enabled = false,
        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
        colors = AssistChipDefaults.assistChipColors(
            disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant
        )
    )
}

/** Contract types on GovJobs can be very long; the card only needs the gist. */
private fun shortenContract(value: String): String {
    val parts = value.split(',').map { it.trim() }.filter { it.isNotEmpty() }
    if (parts.size <= 1) return value
    return "${parts.first()} +${parts.size - 1}"
}
