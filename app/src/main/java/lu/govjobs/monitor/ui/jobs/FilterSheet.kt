package lu.govjobs.monitor.ui.jobs

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import lu.govjobs.monitor.R
import lu.govjobs.monitor.domain.FilterOptions
import lu.govjobs.monitor.domain.JobFilter
import lu.govjobs.monitor.domain.FieldOfStudyLabels
import lu.govjobs.monitor.domain.WorkloadKind
import lu.govjobs.monitor.domain.careerGroupLabel
import lu.govjobs.monitor.ui.common.rememberTexts
import lu.govjobs.monitor.ui.common.Gap

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilterSheet(
    filter: JobFilter,
    options: FilterOptions,
    onChange: (JobFilter) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val texts = rememberTexts()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 640.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(R.string.filter), style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = onClear, enabled = !filter.isEmpty()) { Text(stringResource(R.string.filter_reset_all)) }
            }
            Text(
                stringResource(R.string.filter_intro),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Gap(10)

            // Only the first group starts expanded; all others are collapsed until tapped.
            ChipGroup(
                title = stringResource(R.string.sort_group),
                values = options.careerGroups,
                selected = filter.careerGroups,
                display = { careerGroupLabel(it, texts) },
                initiallyExpanded = true,
                onToggle = { onChange(filter.copy(careerGroups = filter.careerGroups.toggle(it))) }
            )
            ChipGroup(
                title = stringResource(R.string.filter_workload),
                values = WorkloadKind.entries.map { it.name },
                selected = filter.workloadKinds.map { it.name }.toSet(),
                display = { name -> texts.get(WorkloadKind.valueOf(name).labelRes) },
                onToggle = { name ->
                    val kind = WorkloadKind.valueOf(name)
                    onChange(filter.copy(workloadKinds = filter.workloadKinds.toggle(kind)))
                }
            )
            ChipGroup(
                title = stringResource(R.string.filter_study_level),
                values = options.studyLevels,
                selected = filter.studyLevels,
                onToggle = { onChange(filter.copy(studyLevels = filter.studyLevels.toggle(it))) }
            )
            ChipGroup(
                title = stringResource(R.string.filter_field),
                hint = stringResource(R.string.filter_field_hint),
                values = options.fieldsOfStudy,
                selected = filter.fieldsOfStudy,
                display = { FieldOfStudyLabels.display(it, texts) },
                onToggle = { onChange(filter.copy(fieldsOfStudy = filter.fieldsOfStudy.toggle(it))) }
            )
            ChipGroup(
                title = "Ministère",
                values = options.ministries,
                selected = filter.ministries,
                onToggle = { onChange(filter.copy(ministries = filter.ministries.toggle(it))) }
            )
            ChipGroup(
                title = "Administration / Commune",
                values = options.administrations,
                selected = filter.administrations,
                onToggle = { onChange(filter.copy(administrations = filter.administrations.toggle(it))) }
            )
            ChipGroup(
                title = "Catégorie de métiers",
                values = options.categories,
                selected = filter.categories,
                onToggle = { onChange(filter.copy(categories = filter.categories.toggle(it))) }
            )
            ChipGroup(
                title = "Statut",
                values = options.statuses,
                selected = filter.statuses,
                onToggle = { onChange(filter.copy(statuses = filter.statuses.toggle(it))) }
            )
            ChipGroup(
                title = "Type de contrat",
                values = options.contractTypes,
                selected = filter.contractTypes,
                onToggle = { onChange(filter.copy(contractTypes = filter.contractTypes.toggle(it))) }
            )
            ChipGroup(
                title = "Nationalité",
                values = options.nationalities,
                selected = filter.nationalities,
                onToggle = { onChange(filter.copy(nationalities = filter.nationalities.toggle(it))) }
            )
            ChipGroup(
                title = "Région",
                values = options.regions,
                selected = filter.regions,
                onToggle = { onChange(filter.copy(regions = filter.regions.toggle(it))) }
            )
        }
    }
}

@Composable
private fun ChipGroup(
    title: String,
    values: List<String>,
    selected: Set<String>,
    onToggle: (String) -> Unit,
    initiallyExpanded: Boolean = false,
    hint: String? = null,
    display: (String) -> String = { it }
) {
    // A remembered selection whose value is no longer offered by GovJobs must stay visible,
    // otherwise it could silently filter everything out without a way to switch it off.
    val all = values + selected.filter { it !in values }.sorted()
    if (all.isEmpty()) return
    var expanded by rememberSaveable(title) { mutableStateOf(initiallyExpanded) }

    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded }
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                if (selected.isEmpty()) title else "$title (${selected.size})",
                style = MaterialTheme.typography.titleSmall,
                color = if (selected.isEmpty()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary
            )
            if (!expanded && selected.isNotEmpty()) {
                Text(
                    selected.map(display).sorted().joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Icon(
            painterResource(if (expanded) R.drawable.ic_expand_less else R.drawable.ic_expand_more),
            contentDescription = stringResource(if (expanded) R.string.collapse_group else R.string.expand_group, title),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    if (expanded) {
        if (hint != null) {
            Text(
                hint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Gap(6)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            all.forEach { value ->
                FilterChip(
                    selected = value in selected,
                    onClick = { onToggle(value) },
                    label = { Text(display(value), style = MaterialTheme.typography.labelSmall) }
                )
            }
        }
        Gap(12)
    }
}

private fun <T> Set<T>.toggle(value: T): Set<T> =
    if (value in this) this - value else this + value
