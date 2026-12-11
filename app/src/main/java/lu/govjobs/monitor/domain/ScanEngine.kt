package lu.govjobs.monitor.domain

import androidx.room.withTransaction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import lu.govjobs.monitor.R
import lu.govjobs.monitor.data.MapJson
import lu.govjobs.monitor.data.db.AppDatabase
import lu.govjobs.monitor.data.db.JobDetailEntity
import lu.govjobs.monitor.data.db.JobEntity
import lu.govjobs.monitor.data.db.ScanEntity
import lu.govjobs.monitor.data.db.SnapshotEntryEntity
import lu.govjobs.monitor.data.parser.GovJobsDetailParser
import lu.govjobs.monitor.data.parser.GovJobsListParser
import lu.govjobs.monitor.data.parser.GovJobsSelectors
import lu.govjobs.monitor.data.parser.ParsedJob
import lu.govjobs.monitor.data.parser.ParsedJobDetail
import lu.govjobs.monitor.data.parser.UrlNormalizer
import lu.govjobs.monitor.data.remote.GovJobsFetcher
import lu.govjobs.monitor.data.remote.PageFetchException
import lu.govjobs.monitor.data.repo.SettingsRepository
import lu.govjobs.monitor.i18n.TextSource

/**
 * Runs one complete scan: crawl every result page, verify completeness, diff against the last
 * *fully successful* snapshot, then load the detail pages of the offers that actually changed.
 *
 * The central invariant: a failed, incomplete or cancelled scan writes **nothing** except its own
 * scan row. The previous snapshot and the whole local dataset stay exactly as they were.
 *
 * Texts shown to the user come from [texts] (current interface language); the scan log itself is
 * written in English.
 */
class ScanEngine(
    private val db: AppDatabase,
    private val fetcher: GovJobsFetcher,
    private val settings: SettingsRepository,
    private val texts: TextSource,
    private val listParser: GovJobsListParser = GovJobsListParser(),
    private val detailParser: GovJobsDetailParser = GovJobsDetailParser(),
    private val now: () -> Long = System::currentTimeMillis
) {

    private class AbortScan(val reason: String, val logReason: String, val incomplete: Boolean = false) : Exception(logReason)

    suspend fun runScan(
        trigger: ScanTrigger,
        cancelReason: () -> CancelReason? = { null },
        onProgress: (ScanProgress) -> Unit
    ): ScanSummary {
        val jobDao = db.jobDao()
        val scanDao = db.scanDao()
        val logDao = db.logDao()

        val startedAt = now()
        val scanId = scanDao.insert(
            ScanEntity(startedAt = startedAt, finishedAt = null, status = ScanStatus.RUNNING.name, trigger = trigger.name)
        )
        val log = ScanLogger(logDao, scanId, now)
        val tracker = ProgressTracker()

        var pagesLoaded = 0
        var totalReported: Int? = null
        var jobsParsed = 0

        fun progress(
            headline: String,
            detail: String? = null,
            jobsFound: Int = jobsParsed,
            detailsDone: Int = 0,
            detailsTotal: Int = 0,
            finishing: Boolean = false
        ) = onProgress(
            ScanProgress(
                headline = headline,
                detail = detail,
                pagesLoaded = pagesLoaded,
                jobsFound = jobsFound,
                detailsDone = detailsDone,
                detailsTotal = detailsTotal,
                fraction = tracker.fraction(pagesLoaded, detailsDone, finishing),
                startedAt = startedAt
            )
        )

        try {
            log.info("Scan #$scanId started (trigger: ${trigger.name}).")

            // What is already known decides how many detail pages to expect (progress estimate).
            val lastSuccessful = scanDao.lastSuccessful()
            val existingJobs = jobDao.allJobs().associateBy { it.identityKey }
            val isBaseline = lastSuccessful == null
            val expectedBackfill = existingJobs.values.count { it.active && it.detailFetchedAt == null }
                .coerceAtMost(MAX_BACKFILL_PER_SCAN)

            // ---------------------------------------------------------- 1. crawl
            val collected = LinkedHashMap<String, ParsedJob>()
            val visited = HashSet<String>()
            var nextUrl: String? = GovJobsSelectors.START_URL
            val politeDelay = settings.current.politeDelayMs.toLong().coerceIn(200L, 5_000L)

            while (nextUrl != null) {
                currentCoroutineContext().ensureActive()
                val canonical = UrlNormalizer.canonicalize(nextUrl) ?: nextUrl
                if (!visited.add(canonical)) {
                    log.warn("Pagination loop detected at $nextUrl – crawling stopped.")
                    break
                }
                if (pagesLoaded >= MAX_PAGES) {
                    throw AbortScan(
                        texts.get(R.string.err_too_many_pages, MAX_PAGES),
                        "More than $MAX_PAGES result pages – crawling aborted to avoid following broken pagination forever.",
                        incomplete = true
                    )
                }

                progress(
                    headline = totalReported?.let {
                        texts.get(R.string.progress_page_of, pagesLoaded + 1, ProgressTracker.estimatedPages(it))
                    } ?: texts.get(R.string.progress_page, pagesLoaded + 1),
                    detail = texts.get(R.string.progress_jobs_found, collected.size),
                    jobsFound = collected.size
                )

                val page = try {
                    fetcher.fetch(nextUrl) { attempt, backoff, reason ->
                        log.warn("Result page ${pagesLoaded + 1}: attempt $attempt failed ($reason). Retrying in $backoff ms.")
                    }
                } catch (e: PageFetchException) {
                    log.error("Result page ${pagesLoaded + 1} could not be loaded after ${e.attempts} attempts: ${e.message}", e)
                    throw AbortScan(describeFetchError(e), "Fetch failed: ${e.kind} ${e.message}")
                }

                pagesLoaded++
                val result = listParser.parse(page.document)
                log.info("Page $pagesLoaded: HTTP ${page.httpStatus} – ${result.jobs.size} jobs – ${page.finalUrl}")
                result.warnings.forEach { log.warn("Page $pagesLoaded: $it") }

                if (result.structureProblem != null) {
                    log.error("Possible parser/website structure error: ${result.structureProblem}")
                    throw AbortScan(
                        texts.get(R.string.err_structure, result.structureProblem),
                        "Parser/website structure error: ${result.structureProblem}"
                    )
                }

                if (pagesLoaded == 1) {
                    totalReported = result.totalResults
                    log.info(
                        totalReported?.let { "GovJobs reports $it results." }
                            ?: "GovJobs did not report a total – completeness check limited."
                    )
                    val total = totalReported ?: result.jobs.size
                    tracker.pagesTotal = if (result.nextPageUrl == null) 1 else ProgressTracker.estimatedPages(total)
                    tracker.detailsTotal = when {
                        isBaseline && settings.current.fetchDetailsOnBaseline -> total
                        isBaseline -> 0
                        else -> expectedBackfill
                    }
                }

                result.jobs.forEach { job ->
                    val previous = collected.put(job.identityKey, job)
                    if (previous != null) {
                        log.warn("Duplicate offer across pages: ${job.title} (${job.identityKey}) – first hit kept.")
                        collected[job.identityKey] = previous
                    }
                }

                nextUrl = result.nextPageUrl
                if (nextUrl != null) delay(politeDelay)
            }

            jobsParsed = collected.size
            tracker.pagesTotal = pagesLoaded
            log.info("Crawling finished: $pagesLoaded page(s), $jobsParsed distinct offers.")

            // ------------------------------------------- 2. previous snapshot
            val previousEntries = lastSuccessful?.let { scanDao.snapshotOf(it.scanId) } ?: emptyList()
            val previousHashes = previousEntries.associate { it.identityKey to it.contentHash }

            if (collected.isEmpty() && previousHashes.isNotEmpty()) {
                throw AbortScan(
                    texts.get(R.string.err_nothing_read, previousHashes.size),
                    "Not a single offer was read although ${previousHashes.size} were known last time."
                )
            }

            // ------------------------------------------ 3. completeness check
            totalReported?.let { reported ->
                if (SnapshotDiff.isSuspiciouslyIncomplete(reported, jobsParsed)) {
                    val tolerance = SnapshotDiff.toleranceFor(reported)
                    throw AbortScan(
                        texts.get(R.string.err_incomplete, reported, jobsParsed, tolerance),
                        "Incomplete scan: GovJobs reports $reported offers, $jobsParsed were read (tolerance $tolerance).",
                        incomplete = true
                    )
                }
                log.info("Completeness check passed (reported $reported, read $jobsParsed).")
            }

            // ------------------------------------------------------ 4. diff
            progress(headline = texts.get(R.string.progress_comparing))

            val diff = SnapshotDiff.compute(
                current = collected.mapValues { it.value.contentHash },
                previous = previousHashes,
                knownKeys = existingJobs.keys,
                isBaseline = isBaseline,
                markAllNewOnBaseline = settings.current.markAllNewOnFirstImport
            )
            val states = diff.states
            val removedKeys = diff.removed

            val newCount = diff.newCount
            val changedCount = diff.changedCount
            val reappearedCount = diff.reappearedCount
            val unchangedCount = diff.unchangedCount

            log.info(
                "Diff: new $newCount, changed $changedCount, reappeared $reappearedCount, " +
                    "removed ${removedKeys.size}, unchanged $unchangedCount" +
                    if (isBaseline) " (first import)" else ""
            )
            removedKeys.forEach { key ->
                log.debug("Removed: ${existingJobs[key]?.title ?: key}")
            }

            // --------------------------------------------- 5. detail pages
            val detailCandidates = states
                .filterValues { it == ChangeState.NEW || it == ChangeState.REAPPEARED || it == ChangeState.CHANGED }
                .keys
                .toList()
            // Offers still lacking a detail page (an earlier fetch failed, or the first import ran
            // without details) are completed a few at a time. The field-of-study filter needs them.
            // Unchanged offers that already have their detail page are never loaded again.
            val missingDetails = if (isBaseline) emptyList() else collected.keys
                .filter { it !in detailCandidates && existingJobs[it]?.detailFetchedAt == null }
                .take(MAX_BACKFILL_PER_SCAN)
            val fetchDetails = if (isBaseline && !settings.current.fetchDetailsOnBaseline) {
                log.info("First import: detail pages skipped (can be enabled in the settings).")
                emptyList()
            } else {
                detailCandidates + missingDetails
            }
            if (missingDetails.isNotEmpty()) {
                log.info("${missingDetails.size} previously missing detail page(s) will be loaded.")
            }
            tracker.detailsTotal = fetchDetails.size

            val details = ArrayList<Pair<String, ParsedJobDetail>>(fetchDetails.size)
            fetchDetails.forEachIndexed { index, key ->
                currentCoroutineContext().ensureActive()
                val job = collected[key] ?: return@forEachIndexed
                progress(
                    headline = texts.get(R.string.progress_details, index + 1, fetchDetails.size),
                    detail = job.title,
                    detailsDone = index,
                    detailsTotal = fetchDetails.size
                )
                try {
                    val page = fetcher.fetch(job.canonicalUrl) { attempt, backoff, reason ->
                        log.warn("Detail page ${job.canonicalUrl}: attempt $attempt failed ($reason), retrying in $backoff ms.")
                    }
                    val parsed = detailParser.parse(page.document)
                    parsed.warnings.forEach { log.warn("Detail page \"${job.title}\": $it") }
                    details += key to parsed
                    log.debug("Detail page loaded: HTTP ${page.httpStatus} – ${job.canonicalUrl}")
                } catch (c: CancellationException) {
                    throw c
                } catch (e: Exception) {
                    // A detail page is additional information: its failure must not fail the scan.
                    log.warn("Detail page could not be loaded (${job.canonicalUrl}): ${e.message}")
                }
                if (index < fetchDetails.size - 1) delay(politeDelay)
            }

            // ------------------------------------------------------ 6. commit
            currentCoroutineContext().ensureActive()
            progress(
                headline = texts.get(R.string.progress_saving),
                detailsDone = fetchDetails.size,
                detailsTotal = fetchDetails.size,
                finishing = true
            )

            val timestamp = now()
            val detailByKey = details.toMap()
            val jobRows = collected.map { (key, job) ->
                toEntity(
                    job = job,
                    state = states.getValue(key),
                    existing = existingJobs[key],
                    scanId = scanId,
                    timestamp = timestamp,
                    detailFetched = detailByKey.containsKey(key)
                )
            }
            val detailRows = details.map { (key, parsed) ->
                toDetailEntity(key, collected.getValue(key).canonicalUrl, parsed, timestamp)
            }
            val snapshotRows = collected.map { (key, job) ->
                SnapshotEntryEntity(scanId = scanId, identityKey = key, contentHash = job.contentHash)
            }

            log.flush()
            val finishedAt = now()
            val summary = ScanSummary(
                scanId = scanId,
                status = ScanStatus.SUCCESS,
                trigger = trigger,
                startedAt = startedAt,
                finishedAt = finishedAt,
                pagesLoaded = pagesLoaded,
                jobsParsed = jobsParsed,
                totalReported = totalReported,
                newCount = newCount,
                changedCount = changedCount,
                reappearedCount = reappearedCount,
                removedCount = removedKeys.size,
                unchangedCount = unchangedCount,
                detailsFetched = details.size,
                isBaseline = isBaseline,
                errorMessage = null,
                warnings = log.warnings
            )

            // From here on the scan is committed as a whole; a late cancel request must not tear it.
            withContext(NonCancellable) {
                db.withTransaction {
                    jobDao.upsertAll(jobRows)
                    if (removedKeys.isNotEmpty()) {
                        jobDao.markRemoved(removedKeys, ChangeState.REMOVED.name, scanId, timestamp)
                    }
                    detailRows.forEach { jobDao.upsertDetail(it) }
                    scanDao.update(summary.toEntity())
                    scanDao.insertSnapshotEntries(snapshotRows)
                    scanDao.pruneSnapshots(KEEP_SNAPSHOTS)
                }
                db.logDao().pruneKeepingRecentScans(KEEP_LOG_SCANS)
                log.info("Scan #$scanId finished successfully (${ProgressMath.formatDuration(now() - startedAt)}).")
                log.flush()
            }
            return summary
        } catch (abort: AbortScan) {
            val status = if (abort.incomplete) ScanStatus.INCOMPLETE else ScanStatus.FAILED
            log.error("Scan #$scanId ended as ${status.name}: ${abort.logReason}")
            log.flush()
            return finalizeFailure(scanId, trigger, startedAt, status, abort.reason, pagesLoaded, jobsParsed, totalReported, log)
        } catch (c: CancellationException) {
            val reason = cancelReason() ?: CancelReason.USER
            return withContext(NonCancellable) {
                log.warn("Scan #$scanId cancelled (${reason.name}) after ${ProgressMath.formatDuration(now() - startedAt)}.")
                val message = texts.get(
                    if (reason == CancelReason.TIME_LIMIT) R.string.err_time_limit else R.string.err_cancelled
                )
                finalizeFailure(
                    scanId, trigger, startedAt, ScanStatus.FAILED, message, pagesLoaded, jobsParsed, totalReported, log,
                    cancelled = true
                )
            }
        } catch (e: Exception) {
            val reason = texts.get(R.string.err_unexpected, "${e.javaClass.simpleName}: ${e.message}")
            log.error("Scan #$scanId aborted. Unexpected error: ${e.javaClass.simpleName}: ${e.message}", e)
            log.flush()
            return finalizeFailure(scanId, trigger, startedAt, ScanStatus.FAILED, reason, pagesLoaded, jobsParsed, totalReported, log)
        }
    }

    private suspend fun finalizeFailure(
        scanId: Long,
        trigger: ScanTrigger,
        startedAt: Long,
        status: ScanStatus,
        reason: String,
        pagesLoaded: Int,
        jobsParsed: Int,
        totalReported: Int?,
        log: ScanLogger,
        cancelled: Boolean = false
    ): ScanSummary {
        val finishedAt = now()
        val summary = ScanSummary(
            scanId = scanId,
            status = status,
            trigger = trigger,
            startedAt = startedAt,
            finishedAt = finishedAt,
            pagesLoaded = pagesLoaded,
            jobsParsed = jobsParsed,
            totalReported = totalReported,
            newCount = 0,
            changedCount = 0,
            reappearedCount = 0,
            removedCount = 0,
            unchangedCount = 0,
            detailsFetched = 0,
            isBaseline = false,
            errorMessage = reason,
            warnings = log.warnings,
            cancelled = cancelled
        )
        // Only the scan row is written: no job, snapshot or detail row is touched.
        runCatching { db.scanDao().update(summary.toEntity()) }
        log.flush()
        return summary
    }

    private fun ScanSummary.toEntity() = ScanEntity(
        scanId = scanId,
        startedAt = startedAt,
        finishedAt = finishedAt,
        status = status.name,
        trigger = trigger.name,
        pagesLoaded = pagesLoaded,
        jobsParsed = jobsParsed,
        totalReported = totalReported,
        newCount = newCount,
        changedCount = changedCount,
        reappearedCount = reappearedCount,
        removedCount = removedCount,
        unchangedCount = unchangedCount,
        detailsFetched = detailsFetched,
        isBaseline = isBaseline,
        errorMessage = errorMessage,
        warningsJson = MapJson.encodeList(warnings)
    )

    private fun toEntity(
        job: ParsedJob,
        state: ChangeState,
        existing: JobEntity?,
        scanId: Long,
        timestamp: Long,
        detailFetched: Boolean
    ): JobEntity {
        val contentChanged = state == ChangeState.NEW || state == ChangeState.CHANGED || state == ChangeState.REAPPEARED
        return JobEntity(
            identityKey = job.identityKey,
            references = job.references.joinToString(","),
            title = job.title,
            canonicalUrl = job.canonicalUrl,
            studyLevel = job.studyLevel,
            jobCategory = job.jobCategory,
            status = job.status,
            workload = job.workload,
            ministry = job.ministry,
            administration = job.administration,
            municipality = job.municipality,
            region = job.region,
            applicationDeadline = job.applicationDeadline,
            remunerationType = job.remunerationType,
            remunerationRaw = job.remunerationRaw,
            normalizedCareerGroup = job.normalizedCareerGroup,
            nationality = job.nationality,
            vacancies = job.vacancies,
            contractType = job.contractType,
            place = job.place,
            urlDateHint = job.urlDateHint,
            extraFieldsJson = MapJson.encode(job.extraFields),
            firstSeenAt = existing?.firstSeenAt ?: timestamp,
            lastSeenAt = timestamp,
            lastChangedAt = if (contentChanged) timestamp else existing?.lastChangedAt ?: timestamp,
            active = true,
            contentHash = job.contentHash,
            lastChangeState = state.name,
            lastChangeScanId = scanId,
            detailFetchedAt = if (detailFetched) timestamp else existing?.detailFetchedAt,
            // A changed or reappeared offer carries new information, so it counts as unseen again.
            seenAt = if (state == ChangeState.CHANGED || state == ChangeState.REAPPEARED) null else existing?.seenAt
        )
    }

    private fun toDetailEntity(
        identityKey: String,
        sourceUrl: String,
        parsed: ParsedJobDetail,
        timestamp: Long
    ) = JobDetailEntity(
        identityKey = identityKey,
        sourceUrl = sourceUrl,
        fetchedAt = timestamp,
        informationsGenerales = parsed.informationsGenerales,
        quiRecrute = parsed.quiRecrute,
        missions = parsed.missions,
        profil = parsed.profil,
        competencesTechniques = parsed.competencesTechniques,
        competencesComportementales = parsed.competencesComportementales,
        atouts = parsed.atouts,
        conditionsAdmission = parsed.conditionsAdmission,
        niveauEtudes = parsed.niveauEtudes,
        langues = parsed.langues,
        nationalite = parsed.nationalite,
        documentsAFournir = parsed.documentsAFournir,
        contactName = parsed.contactName,
        contactEmail = parsed.contactEmail,
        contactPhone = parsed.contactPhone,
        extraFieldsJson = MapJson.encode(parsed.extraFields)
    )

    private fun describeFetchError(e: PageFetchException): String = when (e.kind) {
        PageFetchException.Kind.DNS -> texts.get(R.string.err_dns)
        PageFetchException.Kind.TIMEOUT -> texts.get(R.string.err_timeout, e.attempts)
        PageFetchException.Kind.HTTP -> texts.get(R.string.err_http, e.message ?: "")
        PageFetchException.Kind.EMPTY -> texts.get(R.string.err_empty)
        PageFetchException.Kind.NO_NETWORK -> texts.get(R.string.err_no_network)
        PageFetchException.Kind.OTHER -> texts.get(R.string.err_network, e.message ?: "")
    } + " " + texts.get(R.string.err_data_unchanged)

    private companion object {
        const val MAX_PAGES = 200
        const val MAX_BACKFILL_PER_SCAN = 60
        const val KEEP_SNAPSHOTS = 40
        const val KEEP_LOG_SCANS = 40
    }
}
