package lu.govjobs.monitor.debug

import android.content.Context
import android.os.Build
import java.io.BufferedWriter
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.max

/**
 * When the debug log writes. Pure and unit-tested.
 *
 * - the first 24 hours after the very first installation,
 * - afterwards the first [minutesAfterStart] minutes after every start of the app process,
 * - always while [permanent] is on or the user switched on [manualSession] ("activate now").
 */
data class DebugLogPolicy(
    val firstInstallAt: Long,
    val processStartAt: Long,
    val minutesAfterStart: Int = DEFAULT_MINUTES,
    val permanent: Boolean = false,
    val manualSession: Boolean = false
) {
    private val installWindowEnd: Long get() = firstInstallAt + FIRST_INSTALL_WINDOW_MS
    private val startWindowEnd: Long get() = processStartAt + minutesAfterStart.coerceAtLeast(0) * 60_000L

    fun isActive(now: Long): Boolean =
        permanent || manualSession || now < installWindowEnd || now < startWindowEnd

    /** End of the current logging window; null when inactive or when there is no end (permanent/manual). */
    fun activeUntil(now: Long): Long? {
        if (!isActive(now) || permanent || manualSession) return null
        return max(installWindowEnd, startWindowEnd)
    }

    companion object {
        const val FIRST_INSTALL_WINDOW_MS = 24L * 60 * 60 * 1000
        const val DEFAULT_MINUTES = 1
        const val MAX_MINUTES = 100_000
    }
}

/**
 * App-wide debug log: one UTF-8 .txt file per app session in files/debug/. Lines are only written
 * while [DebugLogPolicy] says so. Viewable, shareable and exportable from the menu (⋮ → Debug log).
 */
object DebugLog {

    private const val PREFS = "govjobs_settings"
    private const val KEY_MINUTES = "debug_minutes_after_start"
    private const val KEY_PERMANENT = "debug_permanent"
    private const val DIR = "debug"
    private const val KEEP_FILES = 30

    private val LINE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS")
    private val FILE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss")

    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "debug-log").apply { isDaemon = true }
    }

    @Volatile private var appContext: Context? = null
    @Volatile private var policy = DebugLogPolicy(0L, 0L)
    @Volatile private var headerInfo: List<String> = emptyList()
    private var sessionFile: File? = null
    private var writer: BufferedWriter? = null
    private var sessionStart = 0L

    /** Called once from Application.onCreate. */
    fun init(context: Context, header: List<String>) {
        val app = context.applicationContext
        appContext = app
        headerInfo = header
        sessionStart = System.currentTimeMillis()
        val firstInstall = runCatching {
            app.packageManager.getPackageInfo(app.packageName, 0).firstInstallTime
        }.getOrDefault(sessionStart)
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        policy = DebugLogPolicy(
            firstInstallAt = firstInstall,
            processStartAt = sessionStart,
            minutesAfterStart = prefs.getInt(KEY_MINUTES, DebugLogPolicy.DEFAULT_MINUTES),
            permanent = prefs.getBoolean(KEY_PERMANENT, false),
            manualSession = false
        )
        executor.execute { pruneOldFiles(app) }

        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            logBlocking("CRASH", "App", "Uncaught exception in thread ${thread.name}\n${error.stackTraceToString()}")
            previous?.uncaughtException(thread, error)
        }
    }

    // ------------------------------------------------------------------ settings

    val currentPolicy: DebugLogPolicy get() = policy

    fun isActive(now: Long = System.currentTimeMillis()): Boolean = policy.isActive(now)

    fun activeUntil(now: Long = System.currentTimeMillis()): Long? = policy.activeUntil(now)

    fun setManual(enabled: Boolean) {
        policy = policy.copy(manualSession = enabled)
        i("DebugLog", "Manual activation ${if (enabled) "on" else "off"}")
    }

    fun setMinutes(minutes: Int) {
        val value = minutes.coerceIn(0, DebugLogPolicy.MAX_MINUTES)
        appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()?.putInt(KEY_MINUTES, value)?.apply()
        policy = policy.copy(minutesAfterStart = value)
        i("DebugLog", "Minutes after start set to $value")
    }

    fun setPermanent(enabled: Boolean) {
        appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()?.putBoolean(KEY_PERMANENT, enabled)?.apply()
        policy = policy.copy(permanent = enabled)
        i("DebugLog", "Permanent logging ${if (enabled) "on" else "off"}")
    }

    /** Part of "reset inputs": back to the installation defaults (the 24-hour window is not affected). */
    fun resetSettings() {
        appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()
            ?.putInt(KEY_MINUTES, DebugLogPolicy.DEFAULT_MINUTES)?.putBoolean(KEY_PERMANENT, false)?.apply()
        policy = policy.copy(minutesAfterStart = DebugLogPolicy.DEFAULT_MINUTES, permanent = false, manualSession = false)
        i("DebugLog", "Settings reset to defaults")
    }

    // ------------------------------------------------------------------ logging

    fun d(tag: String, message: String) = log("DEBUG", tag, message)
    fun i(tag: String, message: String) = log("INFO", tag, message)
    fun w(tag: String, message: String) = log("WARN", tag, message)
    fun e(tag: String, message: String, error: Throwable? = null) =
        log("ERROR", tag, if (error == null) message else "$message\n${error.stackTraceToString()}")

    fun log(level: String, tag: String, message: String) {
        val now = System.currentTimeMillis()
        if (appContext == null || !policy.isActive(now)) return
        val line = format(now, level, tag, message)
        executor.execute { write(line) }
    }

    private fun logBlocking(level: String, tag: String, message: String) {
        val now = System.currentTimeMillis()
        if (appContext == null || !policy.isActive(now)) return
        val line = format(now, level, tag, message)
        runCatching { executor.submit { write(line) }.get(2, TimeUnit.SECONDS) }
    }

    private fun format(now: Long, level: String, tag: String, message: String): String =
        "${LINE_TIME.format(Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()))}  ${level.padEnd(5)}  [$tag] $message"

    /** Runs on the log thread only. */
    private fun write(line: String) {
        val context = appContext ?: return
        runCatching {
            val out = writer ?: openSession(context)
            out.write(line)
            out.newLine()
            out.flush()
        }
    }

    private fun openSession(context: Context): BufferedWriter {
        val dir = directory(context).apply { mkdirs() }
        val stamp = FILE_TIME.format(Instant.ofEpochMilli(sessionStart).atZone(ZoneId.systemDefault()))
        var file = File(dir, "debug_$stamp.txt")
        var n = 2
        while (file.exists() && sessionFile != file) file = File(dir, "debug_${stamp}_${n++}.txt")
        val out = BufferedWriter(OutputStreamWriter(FileOutputStream(file, true), Charsets.UTF_8))
        if (file.length() == 0L) {
            out.write("GovJobs – debug log"); out.newLine()
            headerInfo.forEach { out.write(it); out.newLine() }
            out.write("Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · ${Build.MANUFACTURER} ${Build.MODEL}")
            out.newLine()
            out.write("Session start: ${LINE_TIME.format(Instant.ofEpochMilli(sessionStart).atZone(ZoneId.systemDefault()))}")
            out.newLine()
            out.write("Logging rule: first 24 h after installation, then the first ${policy.minutesAfterStart} minute(s) after each start" +
                (if (policy.permanent) "; permanent logging is on" else "") +
                (if (policy.manualSession) "; activated manually" else ""))
            out.newLine()
            out.write("-".repeat(70)); out.newLine()
        }
        sessionFile = file
        writer = out
        return out
    }

    // ------------------------------------------------------------------ files

    fun directory(context: Context): File = File(context.applicationContext.filesDir, DIR)

    /** All session files, newest first. */
    fun files(context: Context): List<File> =
        directory(context).listFiles { f -> f.isFile && f.name.endsWith(".txt") }
            ?.sortedByDescending { it.name }
            .orEmpty()

    /** The file of the running session, if anything was written yet. */
    fun currentFile(): File? = runCatching { executor.submit<File?> { sessionFile }.get(1, TimeUnit.SECONDS) }.getOrNull()

    /** Makes sure everything queued so far is on disk (before showing or sharing a file). */
    fun flush() {
        runCatching { executor.submit { writer?.flush() }.get(2, TimeUnit.SECONDS) }
    }

    fun deleteAll(context: Context) {
        runCatching {
            executor.submit {
                runCatching { writer?.close() }
                writer = null
                sessionFile = null
                files(context).forEach { it.delete() }
            }.get(3, TimeUnit.SECONDS)
        }
    }

    private fun pruneOldFiles(context: Context) {
        files(context).drop(KEEP_FILES).forEach { it.delete() }
    }
}
