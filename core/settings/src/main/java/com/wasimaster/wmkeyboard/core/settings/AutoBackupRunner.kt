package com.wasimaster.wmkeyboard.core.settings

import android.content.Context
import android.net.Uri
import android.util.Base64
import com.wasimaster.wmkeyboard.core.directboot.DirectBoot
import com.wasimaster.wmkeyboard.core.net.BackupTraffic
import com.wasimaster.wmkeyboard.core.settings.sink.AutoBackupNaming
import com.wasimaster.wmkeyboard.core.settings.sink.BackupLog
import com.wasimaster.wmkeyboard.core.settings.sink.BackupSink
import com.wasimaster.wmkeyboard.core.settings.sink.BackupSinkException
import com.wasimaster.wmkeyboard.core.settings.sink.DriveSink
import com.wasimaster.wmkeyboard.core.settings.sink.DriveAuth
import com.wasimaster.wmkeyboard.core.settings.sink.DropboxSink
import com.wasimaster.wmkeyboard.core.settings.sink.FtpSink
import com.wasimaster.wmkeyboard.core.settings.sink.GitSink
import com.wasimaster.wmkeyboard.core.settings.sink.ImapSink
import com.wasimaster.wmkeyboard.core.settings.sink.MailboxSink
import com.wasimaster.wmkeyboard.core.settings.sink.OneDriveSink
import com.wasimaster.wmkeyboard.core.settings.sink.S3Sink
import com.wasimaster.wmkeyboard.core.settings.sink.BackupClients
import com.wasimaster.wmkeyboard.core.settings.sink.SafFolderSink
import com.wasimaster.wmkeyboard.core.settings.sink.SftpSink
import com.wasimaster.wmkeyboard.core.settings.sink.SmbSink
import com.wasimaster.wmkeyboard.core.settings.sink.SinkError
import com.wasimaster.wmkeyboard.core.settings.sink.WebDavSink
import com.wasimaster.wmkeyboard.core.settings.sink.sinkErrorOf
import com.wasimaster.wmkeyboard.core.settings.sink.BoxSink
import com.wasimaster.wmkeyboard.core.settings.sink.ICloudSink
import com.wasimaster.wmkeyboard.core.settings.sink.MegaSink
import com.wasimaster.wmkeyboard.core.settings.sink.NfsSink
import com.wasimaster.wmkeyboard.core.settings.sink.PCloudSink
import com.wasimaster.wmkeyboard.core.settings.sink.ProfileLink
import com.wasimaster.wmkeyboard.core.settings.sink.QnapSink
import com.wasimaster.wmkeyboard.core.settings.sink.SynologySink
import com.wasimaster.wmkeyboard.core.settings.sink.proton.ProtonDriveSink
import com.wasimaster.wmkeyboard.core.util.runCancellable
import java.io.File
import java.io.OutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Takes one automatic backup, in the order that cannot lose data.
 *
 * The ordering is the whole point, so it is worth stating plainly. A backup is
 * staged locally, renamed into place locally, **read back and parsed**, and
 * only then copied to the destination — and only after *that* does anything
 * older get deleted. Every one of those steps exists because of a way the
 * obvious version goes wrong:
 *
 * - Writing straight to the destination cannot be atomic. A folder behind a
 *   `DocumentsProvider` may not support rename, and a process killed mid-write
 *   leaves a file that is the right shape and the wrong length.
 * - A half-written bundle that nobody reads back looks exactly like a good one
 *   in a folder listing. Rotation would then count it as a generation and
 *   delete a real one to make room.
 * - A backup taken while the device is locked is not a small backup, it is an
 *   almost empty one: the file-backed sections live in credential-encrypted
 *   storage and simply are not there. Written and rotated, a few lock-screen
 *   sessions would evict every good generation with nothing.
 *
 * One run at a time, process-wide, because "Back up now" and the scheduled job
 * can land together and they would otherwise fight over the staging file.
 */
object AutoBackupRunner {

    /**
     * The least the embedded files may take before sections are dropped.
     *
     * Not a tuning knob so much as a floor under [maxEmbeddedBytes], the
     * ceiling on how much of the heap one export may ask for. See
     * [SettingsRepository.embeddedByteEstimate].
     */
    private const val MIN_EMBEDDED_BYTES = 16L * 1024 * 1024

    /**
     * How much embedded file data one export may carry: an eighth of the heap
     * this process may grow to, never under [MIN_EMBEDDED_BYTES]. The bundle is
     * written a section at a time and sealed a piece at a time (#1080), so
     * what this bounds in memory is the one section being built, word lists
     * or vocabulary. Stickers and icons never sit in memory
     * ([BackupFiles]): for them it is only how much an upload to a server may
     * carry on every run, and a folder on the phone has no such limit.
     */
    private fun maxEmbeddedBytes(): Long = maxOf(MIN_EMBEDDED_BYTES, Runtime.getRuntime().maxMemory() / 8)

    /**
     * The heavy sections to leave out of a bundle of [requested] so the rest
     * fits under [limit]: the largest first, one at a time, until it does.
     *
     * Issue #692: every heavy section went at once when their sum was over the
     * line, so a big sticker collection also took the word lists and the
     * vocabulary with it, though those were a few hundred kilobytes.
     */
    fun sectionsToDrop(
        requested: Set<ConfigBackup.Section>,
        limit: Long,
        estimate: (ConfigBackup.Section) -> Long,
    ): Set<ConfigBackup.Section> {
        val sizes = (requested intersect HEAVY_SECTIONS).associateWith(estimate)
        var total = sizes.values.sum()
        val dropped = LinkedHashSet<ConfigBackup.Section>()
        for ((section, size) in sizes.entries.sortedByDescending { it.value }) {
            if (total <= limit) break
            dropped += section
            total -= size
        }
        return dropped
    }

    /**
     * The heavy sections a file export from the settings screen leaves out.
     *
     * Never the stickers or the icons, however many: they go from disk to the
     * file one by one. Word lists and vocabulary are built in memory, so for
     * them the automatic backup's rule holds with twice the room, as the
     * export runs while the user waits for it rather than inside a keyboard
     * that is typing (#693).
     */
    fun exportSectionsToDrop(
        repository: SettingsRepository,
        requested: Set<ConfigBackup.Section>,
    ): Set<ConfigBackup.Section> =
        sectionsToDrop(requested - BackupFiles.SECTIONS, maxEmbeddedBytes() * 2) { repository.embeddedByteEstimate(setOf(it)) }

    /** Sections that carry whole files, and so are the ones worth dropping. */
    private val HEAVY_SECTIONS = setOf(
        ConfigBackup.Section.STICKERS,
        ConfigBackup.Section.ICONS,
        ConfigBackup.Section.WORDLISTS,
        ConfigBackup.Section.VOCAB,
        ConfigBackup.Section.DYNAMIC_STICKERS,
    )

    private const val STAGING_DIR = "backup"


    /** What one run did, for the settings screen and for the job's retry choice. */
    sealed interface Outcome {

        /**
         * At least one location has the backup. [name] is what the file ended
         * up called at the first of them, which is not always what we asked.
         * [failed] names the locations that did not get it, by id.
         */
        data class Done(
            val name: String,
            val skipped: Set<ConfigBackup.Section>,
            val failed: Map<String, SinkError> = emptyMap(),
        ) : Outcome

        /** Nothing to do: turned off, paused, no folder, or the interval has not elapsed. */
        data object Skipped : Outcome

        /**
         * The device was locked, so the bundle would have been nearly empty.
         * Not recorded as an error: nothing is wrong, this was the wrong moment.
         */
        data object Locked : Outcome

        /** [reason] is worth retrying only when it is [SinkError.IO]. */
        data class Failed(val reason: SinkError) : Outcome
    }

    /**
     * Runs a backup if one is due.
     *
     * [force] is the "Back up now" button: it skips the interval check, the
     * pause and the enabled switch, but not the lock check or the destination
     * check, because
     * those are about whether a backup can be any good rather than whether one
     * was asked for.
     */
    suspend fun run(
        context: Context,
        repository: SettingsRepository,
        force: Boolean = false,
        nowMs: Long = System.currentTimeMillis(),
        /** The frequent schedule's run (#970) rather than the main one's. */
        frequent: Boolean = false,
    ): Outcome = BackupGate.mutex.withLock {
        // Files this run's traffic as scheduled in the network activity log,
        // unless the user pressed "Back up now". The gate holds one run at a time.
        BackupTraffic.unattended = !force
        try {
            runLocked(context, repository, force, nowMs, frequent)
        } finally {
            BackupTraffic.unattended = false
        }
    }

    private suspend fun runLocked(
        context: Context,
        repository: SettingsRepository,
        force: Boolean,
        nowMs: Long,
        frequent: Boolean,
    ): Outcome {
        val appContext = context.applicationContext
        val settings = repository.settings.first().autoBackup
        // First, and before anything is listed or built: while paused, the
        // periodic job still fires (see BackupPause), and each of those
        // firings should cost one settings read.
        if (!force && settings.paused(nowMs)) return Outcome.Skipped
        val all = settings.backupTargets

        if (!force && !settings.enabled) return Outcome.Skipped
        if (frequent && !settings.frequent.enabled) return Outcome.Skipped
        if (all.isEmpty()) return Outcome.Skipped
        if (!force && frequent && !isDue(
                settings.frequent.lastRunAtMs,
                settings.frequent.intervalHours,
                nowMs + AutoBackupScheduler.flexMs(settings.frequent.intervalHours),
            )
        ) {
            return Outcome.Skipped
        }
        // Each location on its own schedule: the job fires as often as the
        // most frequent one asks, and a run writes only where a copy is due
        // and the location's own conditions hold. "Back up now" writes
        // everywhere, as it always did.
        val targets = if (force) {
            all
        } else {
            val conditions = Conditions.read(appContext, settings)
            all.filter { location ->
                (frequent || isDue(settings, location, nowMs)) && conditions.allow(settings, location)
            }
        }
        if (targets.isEmpty()) return Outcome.Skipped
        // Before anything else. A locked device cannot produce a real bundle,
        // and an unreal one is worse than none.
        if (!DirectBoot.isUserUnlocked(appContext)) return Outcome.Locked

        BackupLog.d("run force=$force frequent=$frequent locations=${targets.map { "${it.type.id}:${it.id}" }}")
        val outcome = runCancellable {
            backUp(appContext, repository, targets, settings, frequent, nowMs, announce = !force)
        }
        return outcome.getOrElse { failure ->
            fail(appContext, repository, failure, nowMs, announce = !force, location = null, frequent = frequent)
        }
    }

    /**
     * What the phone is doing now, for a location whose own schedule waits
     * for more than the job did. Read once per run.
     *
     * Only a condition the job did not already wait for is checked here: one
     * the job holds out for is true when the job runs, and reading it again
     * could only disagree in the corner cases (a VPN that calls Wi-Fi
     * metered) and stop a backup that ran before.
     */
    private class Conditions(
        private val jobCharging: Boolean,
        private val jobUnmetered: Boolean,
        private val plugged: () -> Boolean,
        private val unmetered: () -> Boolean,
    ) {
        private val pluggedNow by lazy(plugged)
        private val unmeteredNow by lazy(unmetered)

        fun allow(settings: AutoBackupSettings, location: BackupLocation): Boolean {
            val schedule = settings.scheduleOf(location)
            if (schedule.requireCharging && !jobCharging && !pluggedNow) return false
            if (location.type.needsNetwork && schedule.requireUnmetered && !jobUnmetered && !unmeteredNow) return false
            return true
        }

        companion object {
            fun read(context: Context, settings: AutoBackupSettings) = Conditions(
                jobCharging = AutoBackupScheduler.jobRequiresCharging(settings),
                jobUnmetered = AutoBackupScheduler.networkTypeFor(settings) == android.app.job.JobInfo.NETWORK_TYPE_UNMETERED,
                plugged = {
                    runCatching {
                        context.registerReceiver(null, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED))
                            ?.getIntExtra(android.os.BatteryManager.EXTRA_PLUGGED, 0) != 0
                    }.getOrDefault(true)
                },
                unmetered = {
                    runCatching {
                        val cm = context.getSystemService(android.net.ConnectivityManager::class.java)
                        cm != null && cm.activeNetwork != null && !cm.isActiveNetworkMetered
                    }.getOrDefault(true)
                },
            )
        }
    }

    /**
     * What one bundle holds: the main schedule's choices for a set of
     * locations that share them, or the frequent one's (#970). Locations with
     * contents of their own get a bundle of their own; the passphrase and the
     * staging are shared by all of them.
     */
    private data class Plan(
        val sections: Set<ConfigBackup.Section>,
        val encrypt: Boolean,
        val includeSecrets: Boolean,
        val frequent: Boolean,
    ) {
        companion object {
            fun of(settings: AutoBackupSettings, contents: LocationContents) = Plan(
                sections = contents.sectionSet,
                encrypt = contents.encrypt && settings.passphrase.isNotEmpty(),
                includeSecrets = contents.includeSecrets,
                frequent = false,
            )

            // Never the keys: see [FrequentBackup].
            fun frequent(settings: AutoBackupSettings) = Plan(
                sections = settings.frequent.sectionSet,
                encrypt = settings.frequent.encrypt && settings.passphrase.isNotEmpty(),
                includeSecrets = false,
                frequent = true,
            )
        }
    }

    /**
     * The sink for [location], or null when this build cannot reach it.
     *
     * Only Drive, Dropbox, OneDrive and Box can be missing: Drive on a build
     * with no Play services compiled in ([DriveAuth.provider] is what `:app`
     * fills in behind that seam), the other three on a build with no client id. A null
     * is that build, not a failure.
     */
    fun sinkFor(context: Context, location: BackupLocation): BackupSink? =
        when (location.type) {
            BackupDestination.FOLDER ->
                SafFolderSink(context, Uri.parse(location.folderUri))
            BackupDestination.WEBDAV -> WebDavSink(
                baseUrl = location.webDavUrl,
                user = location.webDavUser,
                password = location.webDavPassword,
                certPin = location.webDavCertPin,
            )
            BackupDestination.DRIVE -> DriveAuth.provider?.let {
                DriveSink(it, location.driveSpace, location.driveFolder)
            }
            BackupDestination.S3 -> S3Sink(location.s3)
            BackupDestination.FTP -> FtpSink(location.ftp)
            BackupDestination.DROPBOX -> BackupClients.dropbox()?.let {
                DropboxSink(location.refreshToken, it)
            }
            BackupDestination.ONEDRIVE -> BackupClients.oneDrive()?.let {
                OneDriveSink(location.refreshToken, it) { rotated ->
                    storeRefreshToken(context, location.id, rotated)
                }
            }
            BackupDestination.SFTP -> SftpSink(location.sftp) { key ->
                storeHostKey(context, location.id, key)
            }
            BackupDestination.SMB -> SmbSink(location.smb)
            BackupDestination.GIT -> GitSink(location.git, BackupInstall.deviceLabel(context))
            BackupDestination.IMAP -> ImapSink(location.imap)
            BackupDestination.NEARBY -> com.wasimaster.wmkeyboard.core.settings.sink.NearbySync
                .dir(context, location.nearbyDeviceId)
                ?.let { dir ->
                    MailboxSink(dir, "nearby:${location.nearbyDeviceId}") { name, bytes ->
                        // Queued for the device as well as sent, so a file that
                        // finds it out of reach counts as waiting (#308).
                        com.wasimaster.wmkeyboard.core.settings.sink.NearbySyncQueue
                            .push(context, location.nearbyDeviceId, name, bytes)
                    }
                }
            BackupDestination.PROFILE -> MailboxSink(ProfileLink.mailbox(context), "profile", ProfileLink::send)
            BackupDestination.BOX -> BackupClients.box()?.let {
                BoxSink(
                    location.refreshToken,
                    it,
                    location.box,
                    storedRefreshToken = {
                        kotlinx.coroutines.runBlocking {
                            SettingsRepository(context.applicationContext).settings.first().autoBackup.locations
                                .firstOrNull { saved -> saved.id == location.id }?.refreshToken?.takeIf { t -> t.isNotEmpty() }
                        }
                    },
                ) { rotated ->
                    storeRefreshToken(context, location.id, rotated)
                }
            }
            BackupDestination.PCLOUD -> PCloudSink(location.pcloud)
            BackupDestination.SYNOLOGY -> SynologySink(location.nas) { pin -> storeCertPin(context, location.id, pin) }
            BackupDestination.QNAP -> QnapSink(location.nas) { pin -> storeCertPin(context, location.id, pin) }
            BackupDestination.NFS -> NfsSink(location.nfs)
            BackupDestination.MEGA -> MegaSink(location.mega)
            BackupDestination.ICLOUD -> ICloudSink(location.icloud) { cookies, trust ->
                storeLocation(context, location.id, "iCloud session") {
                    it.copy(icloud = it.icloud.copy(cookies = cookies, trustToken = trust.ifEmpty { it.icloud.trustToken }))
                }
            }
            BackupDestination.PROTON -> ProtonDriveSink(location.proton) { access, refresh ->
                storeLocation(context, location.id, "Proton tokens") {
                    it.copy(proton = it.proton.copy(accessToken = access, refreshToken = refresh))
                }
            }
        }

    /**
     * Saves the certificate the first connection to a NAS saw, so every later
     * one is held to it, as [storeHostKey] does for SFTP. Only fills an empty
     * slot.
     */
    internal fun storeCertPin(context: Context, id: String, pin: String) {
        storeLocation(context, id, "NAS certificate") {
            if (it.nas.certPin.isEmpty()) it.copy(nas = it.nas.copy(certPin = pin)) else it
        }
    }

    /**
     * Saves what a sink learned mid-run: a rotated token, a new session.
     * Blocking for the reason [storeRefreshToken] gives.
     */
    internal fun storeLocation(context: Context, id: String, what: String, change: (BackupLocation) -> BackupLocation) {
        runCatching {
            runBlocking { SettingsRepository(context.applicationContext).updateBackupLocation(id, change) }
        }.onFailure { BackupLog.w("could not store the $what for $id", it) }
    }

    /**
     * Saves the host key the first SFTP connection saw, so every later one is
     * held to it. Blocking for the same reason as [storeRefreshToken]. Only
     * fills an empty slot: a key already there is never replaced from here.
     */
    internal fun storeHostKey(context: Context, id: String, key: String) {
        runCatching {
            runBlocking {
                SettingsRepository(context.applicationContext).updateBackupLocation(id) {
                    if (it.sftp.hostKey.isEmpty()) it.copy(sftp = it.sftp.copy(hostKey = key)) else it
                }
            }
        }.onFailure { BackupLog.w("could not store the SFTP host key for $id", it) }
    }

    /**
     * Saves the refresh token a service sent in place of [BackupLocation.refreshToken].
     *
     * Blocking, and before the call that needed the token goes on: a run the
     * system stops right after would otherwise leave only the old token saved.
     * The old token keeps working until its own expiry, so a lost write costs
     * nothing at once, but three months later it is a location that has to be
     * signed in to again.
     */
    internal fun storeRefreshToken(context: Context, id: String, token: String) {
        runCatching {
            runBlocking {
                SettingsRepository(context.applicationContext).updateBackupLocation(id) {
                    it.copy(refreshToken = token)
                }
            }
        }.onFailure { BackupLog.w("could not store the new refresh token for $id", it) }
    }

    /**
     * Whether enough wall-clock time has passed since the last good run.
     *
     * Pure, and public so the tests in `:app` can reach it — the arithmetic has
     * two edge cases that are easy to get wrong and impossible to observe from
     * outside a run.
     */
    fun isDue(settings: AutoBackupSettings, nowMs: Long): Boolean =
        isDue(settings.lastRunAtMs, settings.intervalHours, nowMs)

    /**
     * Whether [location] is due a copy from the main schedule: its own
     * interval, or the shared one, since its own last good backup.
     *
     * A location on a slower schedule than the job's is only looked at when
     * the job fires, and periodic jobs drift inside their window; half a job
     * period of slack keeps a weekly location from slipping a whole firing
     * because the run came a few minutes early.
     */
    fun isDue(settings: AutoBackupSettings, location: BackupLocation, nowMs: Long): Boolean {
        val interval = settings.scheduleOf(location).intervalHours.coerceAtLeast(1)
        val last = settings.locationStatus[location.id]?.backupAtMs ?: 0L
        if (last <= 0L || last > nowMs) return true
        val jobHours = AutoBackupScheduler.jobIntervalHours(settings)
        // A location on the job's own schedule still gets the job's flex: the
        // job may fire that much early, and without it a run a few minutes
        // short of the interval skipped the copy for a whole period (#1471).
        val slackMs = if (interval > jobHours) {
            jobHours * 60L * 60L * 1000L / 2
        } else {
            AutoBackupScheduler.flexMs(jobHours)
        }
        return nowMs - last + slackMs >= interval * 60L * 60L * 1000L
    }

    /** [isDue] for any schedule: its last good run and its interval. */
    fun isDue(last: Long, intervalHours: Int, nowMs: Long): Boolean {
        // A last-run time in the future is a clock that moved, or a bundle from
        // another device that got through. Either way, waiting for it to come
        // round again could mean waiting for weeks; take one now instead.
        if (last <= 0L || last > nowMs) return true
        return nowMs - last >= intervalHours.coerceAtLeast(1) * 60L * 60L * 1000L
    }

    private suspend fun backUp(
        appContext: Context,
        repository: SettingsRepository,
        targets: List<BackupLocation>,
        settings: AutoBackupSettings,
        frequent: Boolean,
        nowMs: Long,
        announce: Boolean,
    ): Outcome {
        // One bundle per distinct choice of contents, in the locations' order:
        // most installs have one, and it is built and checked once however
        // many places get it.
        val chosen: Map<Plan, List<BackupLocation>> = if (frequent) {
            mapOf(Plan.frequent(settings) to targets)
        } else {
            targets.groupBy { Plan.of(settings, settings.contentsOf(it)) }
        }
        // A folder on the phone gets the stickers however many there are. A
        // server's copy has a ceiling, so where that leaves something out the
        // two are separate files.
        val plans = chosen.flatMap { (plan, locations) ->
            val (here, away) = locations.partition { it.type == BackupDestination.FOLDER }
            if (here.isEmpty() || away.isEmpty() || dropped(repository, plan, away).isEmpty()) {
                listOf(plan to locations)
            } else {
                listOf(plan to here, plan to away)
            }
        }
        var firstName: String? = null
        val skipped = LinkedHashSet<ConfigBackup.Section>()
        val failed = LinkedHashMap<String, SinkError>()
        for ((plan, locations) in plans) {
            val written = backUpPlan(appContext, repository, locations, settings, plan, nowMs, announce, failed)
                ?: continue
            if (firstName == null) firstName = written.first
            skipped += written.second
        }

        val landed = firstName
        if (landed == null) {
            if (failed.isEmpty()) return Outcome.Skipped
            return fail(
                appContext,
                repository,
                BackupSinkException(failed.values.first()),
                nowMs,
                announce = false,
                location = null,
                frequent = frequent,
            )
        }
        // The run counts as done when any location has it: the schedule is
        // about whether a recent copy exists somewhere, and the failures are
        // recorded per location for the screen to show.
        if (frequent) {
            repository.setFrequentBackupOutcome(ranAtMs = nowMs, error = "")
        } else {
            repository.setAutoBackupOutcome(ranAtMs = nowMs, error = "")
        }
        BackupLog.d("done $landed skipped=$skipped failed=$failed")
        return Outcome.Done(landed, skipped, failed)
    }

    /** What a bundle of [plan] for [locations] has to leave out. */
    private fun dropped(
        repository: SettingsRepository,
        plan: Plan,
        locations: List<BackupLocation>,
    ): Set<ConfigBackup.Section> {
        val onPhone = locations.all { it.type == BackupDestination.FOLDER }
        val bounded = if (onPhone) plan.sections - BackupFiles.SECTIONS else plan.sections
        return sectionsToDrop(bounded, maxEmbeddedBytes()) { repository.embeddedByteEstimate(setOf(it)) }
    }

    /**
     * Builds one bundle of [plan] and copies it to [locations]. The name it
     * got at the first location that took it and the sections it left out,
     * or null when none took it; failures go into [failed] by location id.
     */
    private suspend fun backUpPlan(
        appContext: Context,
        repository: SettingsRepository,
        locations: List<BackupLocation>,
        settings: AutoBackupSettings,
        plan: Plan,
        nowMs: Long,
        announce: Boolean,
        failed: MutableMap<String, SinkError>,
    ): Pair<String, Set<ConfigBackup.Section>>? {
        val encrypt = plan.encrypt
        val requested = plan.sections
        if (requested.isEmpty()) return null

        // Drop the bulky sections before building anything, not after: the
        // failure being avoided is an allocation, so noticing it in the
        // finished string would be noticing it too late.
        val skipped = dropped(repository, plan, locations)
        val sections = requested - skipped
        if (sections.isEmpty()) return null

        val version = appVersion(appContext)

        // Staged and verified once, then copied to every location: the
        // expensive part and the safety check do not scale with how many
        // places the user wants a copy in. Written straight to the file, never
        // held whole as a string, because this runs inside the keyboard's own
        // process and whatever heap the keyboard has left (#1080).
        val staged = stage(appContext, settings, encrypt) { out ->
            repository.exportConfigTo(
                out = out,
                sections = sections,
                // The user's call, on the automatic backup's own switch. The screen
                // strongly suggests a passphrase before it goes on, and warns when
                // it is on without one; it does not quietly drop keys the user
                // asked to keep.
                includeSecrets = plan.includeSecrets,
                appVersion = version.first,
                appVersionName = version.second,
                // Never the locations themselves. A backup at one location holding
                // the passwords and sign-ins for all of them would hand every one
                // of them to whoever can open that one.
                excludeKeys = setOf(SettingsBackup.AUTO_BACKUP_LOCATIONS),
                // Locked notes ride only in an encrypted file (#560).
                encrypted = encrypt,
            )
        }
        try {
            if (!verify(staged, settings, encrypt)) {
                for (location in locations) failed[location.id] = SinkError.IO
                return null
            }
            val installId = BackupInstall.id(appContext)
            val name = AutoBackupNaming.name(
                stampMs = nowMs,
                encrypted = encrypt,
                installId = installId,
                device = BackupInstall.deviceLabel(appContext),
                group = settings.sync.group,
                frequent = plan.frequent,
            )
            val mime =
                if (encrypt) ConfigBackup.ENCRYPTED_MIME_TYPE else ConfigBackup.MIME_TYPE

            var firstName: String? = null
            for (location in locations) {
                // The frequent schedule keeps its own count everywhere; the
                // main one keeps what each location asks for.
                val schedule = settings.scheduleOf(location)
                val keep = if (plan.frequent) settings.frequent.keep else schedule.keep
                val staggered = !plan.frequent && schedule.staggered
                val written = copyTo(appContext, location, name, mime, staged, keep, staggered, installId, plan.frequent)
                written.onSuccess { entry ->
                    if (firstName == null) firstName = entry.name
                    // A location's status is the main schedule's: what the
                    // screen calls its last backup is the whole one, and what
                    // its own interval counts from.
                    if (!plan.frequent) {
                        repository.setLocationStatus(location.id) { it.copy(backupAtMs = nowMs, backupError = "") }
                    }
                }.onFailure { failure ->
                    val reason = (failure as? BackupSinkException)?.reason ?: SinkError.IO
                    BackupLog.w("location ${location.id} failed: $reason", failure)
                    failed[location.id] = reason
                    if (!plan.frequent) repository.setLocationStatus(location.id) { it.copy(backupError = reason.name) }
                    if (announce && reason != SinkError.NOT_CONFIGURED) {
                        BackupNotification.post(appContext, reason, location.type)
                    }
                }
            }
            BackupLog.d("bundle ${staged.length()} B to ${locations.size} location(s), first ${firstName ?: "none"}")
            return firstName?.let { it to skipped }
        } finally {
            staged.delete()
        }
    }

    /**
     * One location's share of a run: readiness, the copy, then rotation.
     * Rotation only after the copy is confirmed, as ever: it is the one step
     * that destroys a generation.
     */
    private suspend fun copyTo(
        appContext: Context,
        location: BackupLocation,
        name: String,
        mime: String,
        staged: File,
        keep: Int,
        staggered: Boolean,
        installId: String,
        frequent: Boolean,
    ): Result<com.wasimaster.wmkeyboard.core.settings.sink.SinkEntry> {
        val sink = sinkFor(appContext, location)
            ?: return Result.failure(BackupSinkException(SinkError.NOT_CONFIGURED))
        sink.readiness().exceptionOrNull()?.let { return Result.failure(it) }
        val written = sink.write(name, mime) { out -> staged.inputStream().use { it.copyTo(out) } }
        if (written.isSuccess) rotate(sink, keep, staggered, installId, frequent)
        return written
    }

    /**
     * Writes the bundle to local storage and renames it into place.
     *
     * The rename is the atomic step the rest of the app already relies on, and
     * it is available here because this is an ordinary file. It is what makes
     * [verify] meaningful: without it, a reader could see a file still being
     * written and call the short read corruption.
     */
    private suspend fun stage(
        appContext: Context,
        settings: AutoBackupSettings,
        encrypt: Boolean,
        write: suspend (OutputStream) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        val dir = File(appContext.filesDir, STAGING_DIR).apply { mkdirs() }
        val part = File(dir, "staging.part")
        val staged = File(dir, "staging")
        part.delete()
        staged.delete()

        try {
            part.outputStream().buffered().use { out ->
                if (encrypt) {
                    // The cipher's doFinal runs at the close, after [write] has
                    // returned and let go of what it built.
                    BackupCrypto.encrypting(
                        out = out,
                        passphrase = settings.passphrase.toCharArray(),
                        salt = Base64.decode(settings.kdfSalt, Base64.NO_WRAP),
                    ).buffered().use { write(it) }
                } else {
                    write(out)
                }
            }
        } catch (failure: Throwable) {
            part.delete()
            throw failure
        }
        if (!part.renameTo(staged)) throw BackupSinkException(SinkError.IO)
        staged
    }

    /**
     * Reads the staged file back to its last byte, and for an encrypted one
     * checks its tag.
     *
     * Not paranoia about the disk: this is the check that a truncated or
     * garbled generation never reaches the destination, and so never gets
     * counted as the reason an older one can be deleted. It does not build the
     * bundle again, which is what used to run a busy keyboard out of heap at
     * the very end of a run, and an encrypted file is opened a piece at a
     * time, every tag checked to the last, never held whole (#1080).
     */
    private suspend fun verify(
        staged: File,
        settings: AutoBackupSettings,
        encrypt: Boolean,
    ): Boolean = withContext(Dispatchers.IO) {
        if (encrypt) {
            staged.inputStream().use { raw ->
                val opened = BackupCrypto.decrypting(raw, settings.passphrase.toCharArray())
                    ?: return@withContext false
                val plain = opened.buffered()
                // The parser stops at the closing brace; the pieces after it,
                // the last tag included, are checked by reading them out.
                ConfigBackup.isComplete(plain) && runCatching { plain.skipToEnd() }.isSuccess
            }
        } else {
            staged.inputStream().use { ConfigBackup.isComplete(it.buffered()) }
        }
    }

    private fun java.io.InputStream.skipToEnd() {
        val sink = ByteArray(8 * 1024)
        do {
            val read = read(sink)
        } while (read >= 0)
    }

    /**
     * The running app's version, read from the package rather than taken from
     * a `BuildConfig` this module cannot see. It is stamped into the bundle so
     * a restore can tell it came from a newer app than the one reading it.
     */
    private fun appVersion(appContext: Context): Pair<Int, String> = runCatching {
        val info = appContext.packageManager.getPackageInfo(appContext.packageName, 0)
        @Suppress("DEPRECATION")
        info.versionCode to info.versionName.orEmpty()
    }.getOrDefault(0 to "")

    private suspend fun rotate(sink: BackupSink, keep: Int, staggered: Boolean, installId: String, frequent: Boolean) {
        // Backups only, and only this schedule's (#970). A sink lists sync
        // files too, and a sync file or the other schedule's backup counted
        // here would be a generation to delete.
        val entries = sink.list().getOrNull()?.filter { AutoBackupNaming.isOurs(it.name, frequent) } ?: return
        val doomed = AutoBackupNaming.rotation(entries, keep, installId, staggered)
        BackupLog.d("rotate: ${entries.size} listed, keep $keep, deleting ${doomed.map { it.name }}")
        for (entry in doomed) {
            sink.delete(entry)
        }
    }

    /**
     * Records a failed run, and says so in the shade when nobody was watching.
     *
     * [announce] is false for the "Back up now" button: the user is looking at
     * the screen that is about to show the same sentence, and a notification
     * for something they just watched fail is the kind that teaches people to
     * turn the channel off. [SinkError.NOT_CONFIGURED] is never announced
     * either — no destination is a setting, not a fault.
     */
    private suspend fun fail(
        context: Context,
        repository: SettingsRepository,
        failure: Throwable,
        nowMs: Long,
        announce: Boolean,
        location: BackupLocation?,
        frequent: Boolean = false,
    ): Outcome {
        val reason = sinkErrorOf(failure)
        BackupLog.w("failed: $reason", failure)
        if (frequent) {
            repository.setFrequentBackupOutcome(ranAtMs = nowMs, error = reason.name)
        } else {
            repository.setAutoBackupOutcome(ranAtMs = nowMs, error = reason.name)
        }
        if (announce && reason != SinkError.NOT_CONFIGURED) {
            BackupNotification.post(context, reason, location?.type ?: BackupDestination.FOLDER)
        }
        return Outcome.Failed(reason)
    }
}
