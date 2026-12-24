package lu.govjobs.monitor.ui.detail

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import kotlinx.coroutines.launch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import lu.govjobs.monitor.AppContainer
import lu.govjobs.monitor.R
import lu.govjobs.monitor.data.MapJson
import lu.govjobs.monitor.data.export.Dates
import lu.govjobs.monitor.domain.ChangeState
import lu.govjobs.monitor.domain.FieldOfStudyLabels
import lu.govjobs.monitor.domain.JobQuery
import lu.govjobs.monitor.ui.common.rememberTexts
import lu.govjobs.monitor.ui.common.EmptyState
import lu.govjobs.monitor.ui.common.FavoriteButton
import lu.govjobs.monitor.ui.common.Gap
import lu.govjobs.monitor.ui.common.LabeledValue
import lu.govjobs.monitor.ui.common.SectionCard
import lu.govjobs.monitor.debug.DebugLog
import lu.govjobs.monitor.ui.theme.favoriteGold
import lu.govjobs.monitor.ui.theme.seenGreen

@Composable
fun JobDetailScreen(
    container: AppContainer,
    identityKey: String,
    onBack: () -> Unit
) {
    val flow = remember(identityKey) { container.repository.observeJob(identityKey) }
    val item by flow.collectAsState(initial = null)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val texts = rememberTexts()

    // Opening an offer marks it as seen (only the first time; the original timestamp is kept).
    LaunchedEffect(identityKey) { container.repository.markSeen(identityKey) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
    ) {
        Gap(8)
        val current = item
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            IconButton(onClick = onBack) {
                Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.back))
            }
            if (current != null) {
                val marked = current.favorite != null
                FavoriteButton(
                    favorite = marked,
                    onToggle = {
                        scope.launch {
                            if (marked) container.repository.removeFavorite(identityKey)
                            else container.repository.addFavorite(identityKey)
                            DebugLog.i("UI", "Favourite ${if (marked) "removed" else "added"}: $identityKey")
                        }
                    }
                )
            }
        }
        if (current == null) {
            EmptyState(stringResource(R.string.detail_missing))
            return@Column
        }

        val job = current.job
        val detail = current.detail
        val state = ChangeState.fromName(job.lastChangeState)

        Text(job.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Gap(6)
        Text(
            when (state) {
                ChangeState.NEW -> stringResource(R.string.discovered_at, Dates.dateTime(job.firstSeenAt))
                ChangeState.CHANGED -> stringResource(R.string.state_changed, Dates.dateTime(job.lastChangedAt))
                ChangeState.REAPPEARED -> stringResource(R.string.state_reappeared, Dates.dateTime(job.lastChangedAt))
                ChangeState.REMOVED -> stringResource(R.string.state_removed, Dates.dateTime(job.lastChangedAt))
                else -> stringResource(R.string.state_first_seen, Dates.dateTime(job.firstSeenAt))
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary
        )
        current.favorite?.let { mark ->
            Gap(6)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painterResource(R.drawable.ic_star),
                    contentDescription = null,
                    tint = favoriteGold(),
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    "  " + stringResource(R.string.favorite_since, Dates.dateTime(mark.addedAt)),
                    style = MaterialTheme.typography.labelMedium,
                    color = favoriteGold()
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            val seenAt = job.seenAt
            if (seenAt != null) {
                Icon(
                    painterResource(R.drawable.ic_check_circle),
                    contentDescription = null,
                    tint = seenGreen(),
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    "  " + stringResource(R.string.seen_at, Dates.dateTime(seenAt)),
                    style = MaterialTheme.typography.labelMedium,
                    color = seenGreen(),
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { scope.launch { container.repository.markUnseen(identityKey) } }) {
                    Text(stringResource(R.string.mark_unseen))
                }
            } else {
                Text(
                    stringResource(R.string.not_seen),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { scope.launch { container.repository.markSeen(identityKey) } }) {
                    Text(stringResource(R.string.mark_seen))
                }
            }
        }

        Gap(14)
        Button(
            onClick = {
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(job.canonicalUrl)))
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(painterResource(R.drawable.ic_open_external), contentDescription = null)
            Text("  " + stringResource(R.string.open_govjobs))
        }

        Gap(16)
        SectionCard(stringResource(R.string.section_master_data)) {
            LabeledValue(stringResource(R.string.label_references), job.references.replace(",", ", ").ifBlank { null })
            LabeledValue("Ministère", job.ministry)
            LabeledValue("Administration/Organisme", job.administration)
            LabeledValue("Commune/Syndicat de communes", job.municipality)
            LabeledValue("Région", job.region)
            LabeledValue("Lieu", job.place)
            LabeledValue("Statut", job.status)
            LabeledValue("Tâche", job.workload)
            LabeledValue("Type de contrat", job.contractType)
            LabeledValue("Catégorie de métiers", job.jobCategory)
            LabeledValue("Niveau d'études", job.studyLevel)
            LabeledValue(
                stringResource(R.string.label_field_derived),
                JobQuery.fieldsOfStudyOf(current).joinToString(" · ") { FieldOfStudyLabels.display(it, texts) }
            )
            LabeledValue("Nationalité", job.nationality)
            LabeledValue("Nombre de postes vacants", job.vacancies)
            LabeledValue("Date limite de candidature", job.applicationDeadline)
        }

        Gap(12)
        SectionCard(stringResource(R.string.sort_group)) {
            LabeledValue(
                job.remunerationType ?: stringResource(R.string.label_original),
                job.remunerationRaw ?: "—"
            )
            LabeledValue(stringResource(R.string.label_normalized), job.normalizedCareerGroup)
        }

        val extras = MapJson.decode(job.extraFieldsJson)
        if (extras.isNotEmpty()) {
            Gap(12)
            SectionCard(stringResource(R.string.section_extra_list)) {
                extras.forEach { (k, v) -> LabeledValue(k, v) }
            }
        }

        if (detail != null) {
            Gap(12)
            SectionCard(stringResource(R.string.section_detail_loaded, Dates.dateTime(detail.fetchedAt))) {
                LabeledValue("Informations générales", detail.informationsGenerales)
                LabeledValue("Qui recrute ?", detail.quiRecrute)
                LabeledValue("Missions", detail.missions)
                LabeledValue("Profil", detail.profil)
                LabeledValue("Compétences techniques", detail.competencesTechniques)
                LabeledValue("Compétences comportementales", detail.competencesComportementales)
                LabeledValue("Atouts", detail.atouts)
                LabeledValue("Conditions d'admission", detail.conditionsAdmission)
                LabeledValue("Niveau d'études", detail.niveauEtudes)
                LabeledValue("Langues", detail.langues)
                LabeledValue("Nationalité", detail.nationalite)
                LabeledValue("Documents à fournir", detail.documentsAFournir)
            }
            if (detail.contactName != null || detail.contactEmail != null || detail.contactPhone != null) {
                Gap(12)
                SectionCard(stringResource(R.string.section_contact)) {
                    LabeledValue(stringResource(R.string.label_contact_person), detail.contactName)
                    LabeledValue(stringResource(R.string.label_email), detail.contactEmail)
                    LabeledValue(stringResource(R.string.label_phone), detail.contactPhone)
                }
            }
            val detailExtras = MapJson.decode(detail.extraFieldsJson)
            if (detailExtras.isNotEmpty()) {
                Gap(12)
                SectionCard(stringResource(R.string.section_extra_detail)) {
                    detailExtras.forEach { (k, v) -> LabeledValue(k, v) }
                }
            }
        } else {
            Gap(12)
            SectionCard(stringResource(R.string.section_detail)) {
                Text(
                    stringResource(R.string.detail_not_loaded),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Gap(12)
        SectionCard(stringResource(R.string.section_technical)) {
            LabeledValue("Identity-Key", job.identityKey)
            LabeledValue(stringResource(R.string.label_canonical_url), job.canonicalUrl)
            LabeledValue("Content-Hash (SHA-256)", job.contentHash)
            LabeledValue(
                stringResource(R.string.label_url_date),
                job.urlDateHint?.let { stringResource(R.string.url_date_value, it) }
            )
            LabeledValue(stringResource(R.string.label_last_found), Dates.dateTime(job.lastSeenAt))
            LabeledValue(stringResource(R.string.label_last_state), state.name)
        }
        Gap(28)
    }
}
