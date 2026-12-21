package com.affilemanager.app.transfer

import androidx.core.net.toUri
import com.affilemanager.app.ui.localization.appString
import com.affilemanager.app.ui.localization.appLanguageContext

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.affilemanager.app.MainActivity
import com.affilemanager.app.R
import com.affilemanager.app.core.FileSystemRules
import com.affilemanager.app.ui.localization.UiTranslator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.ensureActive
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okio.BufferedSink
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

enum class NearbyTransferStatus { IDLE, STARTING, RUNNING, COMPLETED, CANCELLED, ERROR }

data class NearbyTransferState(
    val status: NearbyTransferStatus = NearbyTransferStatus.IDLE,
    val receiverName: String? = null,
    val fileCount: Int = 0,
    val completedFiles: Int = 0,
    val totalBytes: Long = 0,
    val sentBytes: Long = 0,
    val currentFile: String? = null,
    val message: String? = null,
    val files: List<TransferFileProgress> = emptyList(),
    val bytesPerSecond: Long = 0L,
    val remainingMillis: Long? = null,
)

object NearbyTransferController {
    internal val connection = NearbyConnection()
    fun connectedPairing(): NearbyPairing? = connection.pairing()
    suspend fun prepareReturnPairing(
        context: Context,
        root: String,
        name: String,
        peer: NearbyPairing,
        durationMinutes: Int,
        receiveConfiguration: NearbyReceiveConfiguration = NearbyReceiveConfiguration(),
    ): NearbyPairing {
        var current = LanTransferController.state.value
        if (current.status !in setOf(LanTransferStatus.RUNNING, LanTransferStatus.STARTING)) {
            val before = current
            val address = NearbyReturnRoute.address(peer)
            LanTransferController.start(
                context = context,
                rootPath = root,
                durationMinutes = durationMinutes,
                bindAddress = address,
                receiveConfiguration = receiveConfiguration,
                phoneReceiver = true,
            )
            current = withTimeout(8_000L) { LanTransferController.state.first {
                it !== before && it.status in setOf(LanTransferStatus.RUNNING, LanTransferStatus.ERROR)
            } }
        }
        if (current.status == LanTransferStatus.STARTING && current.phoneReceiver) {
            current = withTimeout(8_000L) { LanTransferController.state.first { it.status != LanTransferStatus.STARTING } }
        }
        if (current.status == LanTransferStatus.ERROR) error(current.message ?: "Gavimo sesijos paleisti nepavyko")
        require(current.status == LanTransferStatus.RUNNING && current.protocol == LanTransferProtocol.WEB &&
            current.phoneReceiver && !current.readOnly && current.rootPath == root) { "Pirmiausia sustabdykite kitą bendrinimo sesiją" }
        val url = java.net.URI(requireNotNull(current.url))
        return NearbyPairing.create(url.host, url.port, requireNotNull(current.code), name)
    }
    fun disconnect(context: Context) {
        NearbyTransferHistoryController.initialize(context)
        context.startService(Intent(context, NearbyTransferService::class.java).setAction(NearbyTransferService.ACTION_DISCONNECT))
    }
    internal fun peerDisconnected(context: Context) {
        connection.clear()
        NearbyChatController.endSession()
        context.startService(Intent(context, NearbyTransferService::class.java).setAction(NearbyTransferService.ACTION_DISCONNECT)
            .putExtra("notify_peer", false))
    }
    private val _state = MutableStateFlow(NearbyTransferState())
    val state: StateFlow<NearbyTransferState> = _state.asStateFlow()

    internal val queue = NearbySendQueue {
        _state.value = it
        NearbyTransferHistoryController.recordTransfer(it, outgoing = true)
    }

    @Synchronized
    fun start(context: Context, pairing: NearbyPairing, prepared: PreparedNearbyTransfer, returnPairing: NearbyPairing? = null) {
        NearbyTransferHistoryController.initialize(context)
        val validated = NearbyPairing.parse(pairing.encoded())
        val batch = queue.enqueue(validated, prepared, returnPairing)
        try {
            ContextCompat.startForegroundService(context, Intent(context, NearbyTransferService::class.java)
                .setAction(NearbyTransferService.ACTION_START).putExtra("batch_id", batch.id))
        } catch (failure: Exception) {
            queue.rollback(batch.id)
            throw failure // The picker still owns its temporary sources if launch was rejected.
        }
    }

    fun cancel(context: Context) {
        val pending = queue.pendingIds()
        if (pending.isNotEmpty()) context.startService(Intent(context, NearbyTransferService::class.java)
            .setAction(NearbyTransferService.ACTION_CANCEL).putStringArrayListExtra("cancel_ids", ArrayList(pending)))
    }

    @Synchronized
    fun retryFile(context: Context, batchId: String, fileIndex: Int) {
        val batch = requireNotNull(queue.get(batchId)) { "Select the source again" }
        require(connection.cookieFor(batch.pairing) != null && connection.supportsQueue(batch.pairing)) { "Reconnect to the receiver before retrying" }
        queue.claimRetry(batchId, fileIndex)
        try {
            ContextCompat.startForegroundService(context, Intent(context, NearbyTransferService::class.java)
                .setAction(NearbyTransferService.ACTION_RETRY_FILE).putExtra(NearbyTransferService.EXTRA_BATCH_ID, batchId)
                .putExtra(NearbyTransferService.EXTRA_FILE_INDEX, fileIndex))
        } catch (failure: Exception) {
            queue.finishRetryClaim(batchId, fileIndex, "Could not retry the file")
            throw failure
        }
    }

    @Synchronized
    fun startGroup(context: Context, peers: List<NearbyPairing>, prepared: PreparedNearbyTransfer, returnPairing: NearbyPairing?) {
        val group = NearbyGroupController.state.value
        require(group.status in setOf(NearbyGroupStatus.HOSTING, NearbyGroupStatus.JOINED) &&
            peers.all { peer -> peer != group.ownPairing && group.members.any { it.pairing == peer } }) {
            "Pasirinkti gavėjai nebepriklauso grupei"
        }
        NearbyTransferHistoryController.initialize(context)
        val batches = queue.enqueueGroup(peers.map { NearbyPairing.parse(it.encoded()) }, prepared, returnPairing)
        try {
            connection.beginGroup(peers)
            ContextCompat.startForegroundService(context, Intent(context, NearbyTransferService::class.java)
                .setAction(NearbyTransferService.ACTION_START).putExtra("batch_id", batches.first().id))
        } catch (failure: Exception) {
            batches.forEach { queue.rollback(it.id) }
            throw failure
        }
    }

    fun cancelFile(context: Context, batchId: String, fileIndex: Int) {
        require(batchId.isNotBlank() && fileIndex in 1..NearbySourcePreparer.MAX_FILES) {
            "Siuntimo rinkinio keliai nesutampa"
        }
        context.startService(
            Intent(context, NearbyTransferService::class.java)
                .setAction(NearbyTransferService.ACTION_CANCEL_FILE)
                .putExtra(NearbyTransferService.EXTRA_BATCH_ID, batchId)
                .putExtra(NearbyTransferService.EXTRA_FILE_INDEX, fileIndex),
        )
    }

    fun sendMessage(context: Context, body: String, senderName: String) {
        val validated = NearbyChatController.validate(body)
        require(connection.pairing() != null) { "Telefonas nebeprisijungęs" }
        context.startService(Intent(context, NearbyTransferService::class.java)
            .setAction(NearbyTransferService.ACTION_SEND_MESSAGE)
            .putExtra(NearbyTransferService.EXTRA_MESSAGE, validated)
            .putExtra(NearbyTransferService.EXTRA_SENDER_NAME, senderName.take(NearbyPairing.MAX_NAME_LENGTH)))
    }

    fun clearFinished() {
        if (_state.value.status in setOf(NearbyTransferStatus.COMPLETED, NearbyTransferStatus.CANCELLED, NearbyTransferStatus.ERROR)) {
            queue.clearFinished()
        }
    }

    internal fun publish(state: NearbyTransferState) {
        _state.value = state
    }
}

class NearbyTransferService : Service() {
    companion object {
        const val ACTION_START = "com.affilemanager.app.action.START_NEARBY_TRANSFER"
        const val ACTION_CANCEL = "com.affilemanager.app.action.CANCEL_NEARBY_TRANSFER"
        const val ACTION_CANCEL_FILE = "com.affilemanager.app.action.CANCEL_NEARBY_FILE"
        const val ACTION_RETRY_FILE = "com.affilemanager.app.action.RETRY_NEARBY_FILE"
        const val ACTION_DISCONNECT = "com.affilemanager.app.action.DISCONNECT_NEARBY_TRANSFER"
        const val ACTION_SEND_MESSAGE = "com.affilemanager.app.action.SEND_NEARBY_MESSAGE"
        const val EXTRA_MESSAGE = "message"
        const val EXTRA_SENDER_NAME = "sender_name"
        const val EXTRA_PAIRING = "pairing"
        const val EXTRA_PATHS = "paths"
        const val EXTRA_RELATIVE_PATHS = "relative_paths"
        const val EXTRA_DIRECTORIES = "directories"
        const val EXTRA_CLEANUP_ROOT = "cleanup_root"
        const val EXTRA_BATCH_ID = "batch_id"
        const val EXTRA_FILE_INDEX = "file_index"
        private const val CHANNEL_ID = "nearby_transfer"
        private const val NOTIFICATION_ID = 42
        private const val PROGRESS_INTERVAL_MILLIS = NearbyTransferTuning.PROGRESS_INTERVAL_MILLIS
        private const val IDLE_STOP_GRACE_MILLIS = 750L
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var transferJob: Job? = null
    @Volatile private var activeCall: Call? = null
    @Volatile private var cancelledByUser = false
    @Volatile private var payloadBatchFailed = false
    private val payloadCalls = java.util.concurrent.ConcurrentHashMap<String, Call>()
    private val cancelledFileKeys = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val preparationJobs = mutableMapOf<String, Job>()
    private val metadataLock = kotlinx.coroutines.sync.Mutex()
    private var currentBatchId: String? = null
    private var lastStartId = 0
    @Volatile private var disconnecting = false
    private var controlJobs = 0
    private var idleStopJob: Job? = null
    private val ownedIds = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.MINUTES)
        .writeTimeout(10, TimeUnit.MINUTES)
        .followRedirects(false)
        .retryOnConnectionFailure(true)
        .build()

    override fun onCreate() {
        super.onCreate()
        TransferDiagnostics.initialize(this)
        NearbyTransferHistoryController.initialize(this)
        createChannel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        idleStopJob?.cancel()
        idleStopJob = null
        when (intent?.action) {
            ACTION_CANCEL -> cancelTransfer(intent.getStringArrayListExtra("cancel_ids")?.toSet())
            ACTION_CANCEL_FILE -> cancelFile(
                intent.getStringExtra(EXTRA_BATCH_ID).orEmpty(),
                intent.getIntExtra(EXTRA_FILE_INDEX, 0),
            )
            ACTION_RETRY_FILE -> {
                startAsForeground(progressNotification(NearbyTransferController.state.value))
                retryFile(intent.getStringExtra(EXTRA_BATCH_ID).orEmpty(), intent.getIntExtra(EXTRA_FILE_INDEX, 0))
            }
            ACTION_DISCONNECT -> disconnectPeer(intent.getBooleanExtra("notify_peer", true))
            ACTION_SEND_MESSAGE -> sendMessage(
                intent.getStringExtra(EXTRA_MESSAGE).orEmpty(),
                intent.getStringExtra(EXTRA_SENDER_NAME).orEmpty(),
            )
            ACTION_START -> {
                val id = intent.getStringExtra("batch_id")
                val batch = id?.let(NearbyTransferController.queue::get)
                if (batch == null || disconnecting) { finishIfIdle(); return START_NOT_STICKY }
                startAsForeground(progressNotification(NearbyTransferController.state.value))
                prepareBatch(batch)
            }
            else -> finishIfIdle()
        }
        return START_NOT_STICKY
    }

    @Synchronized private fun prepareBatch(batch: NearbySendBatch) {
        if (preparationJobs.isNotEmpty() || disconnecting) return
        val job = scope.launch(start = kotlinx.coroutines.CoroutineStart.LAZY) {
            try {
            while (true) {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                val batch = NearbyTransferController.queue.nextToPrepare() ?: break
                ownedIds.add(batch.id)
            try {
                val files = validateFiles(
                    batch.sources,
                    allowEmpty = batch.sources.directories.isNotEmpty() || batch.sources.paths.isEmpty(),
                )
                val details = files.map { TransferFileProgress(
                    it.relativePath,
                    it.length,
                    localPath = it.localPath,
                    modifiedAtMillis = it.modifiedAtMillis,
                ) }
                metadataLock.lock()
                val announced: Boolean
                try {
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                    val cookie = NearbyTransferController.connection.cookieFor(batch.pairing) ?: login(batch.pairing, batchId = batch.id)
                    NearbyTransferController.connection.capacity(batch.pairing).requireFiles(details.size)
                    batch.returnPairing?.let { announceReturnPeer(batch.pairing, cookie, it) }
                    announced = NearbyTransferController.connection.supportsQueue(batch.pairing)
                    if (announced) announceFiles(batch.pairing, cookie, details, batch.id)
                    details.forEachIndexed { index, file ->
                        if (file.status == TransferFileStatus.CANCELLED || fileKey(batch.id, index + 1) in cancelledFileKeys) {
                            runCatching { sendFileControl(batch.pairing, cookie, "/nearby/cancel-file", batch.id, index + 1) }
                        }
                    }
                } finally { metadataLock.unlock() }
                NearbyTransferController.queue.ready(batch.id, details, announced)
            } catch (failure: Exception) {
                val current = NearbyTransferController.queue.get(batch.id)?.state ?: batch.state
                val status = if (failure is CancellationException || current.status == NearbyTransferStatus.CANCELLED) NearbyTransferStatus.CANCELLED else NearbyTransferStatus.ERROR
                // The receiver may have accepted the manifest before its reply was lost.
                // Retire that exact batch before announcing another one, without replaying files.
                val cookie = NearbyTransferController.connection.cookieFor(batch.pairing)
                if (cookie != null && NearbyTransferController.connection.supportsQueue(batch.pairing)) {
                    runCatching { sendControl(batch.pairing, cookie, "/nearby/cancel", batch.id) }
                }
                NearbyTransferController.queue.update(batch.id, current.copy(status = status,
                    message = if (status == NearbyTransferStatus.CANCELLED) "Siuntimas atšauktas" else (failure.message ?: "Siuntimas nepavyko").take(240),
                    files = current.files.map { file -> file.stopPending(if (status == NearbyTransferStatus.CANCELLED) TransferFileStatus.CANCELLED else TransferFileStatus.FAILED)
                        .let { stopped -> if (batch.sources.cleanupRootPath != null && stopped.status != TransferFileStatus.COMPLETED) stopped.copy(localPath = null) else stopped } }))
                batch.sources.cleanupRootPath?.let { path ->
                    if (!NearbyTransferController.queue.stageInUse(path)) safeDeleteStage(path)
                }
            }
            startNext()
            }
            } finally {
                synchronized(this@NearbyTransferService) {
                    preparationJobs.clear()
                    NearbyTransferController.queue.nextToPrepare()?.let(::prepareBatch)
                }
                finishIfIdle()
            }
        }
        preparationJobs[batch.id] = job
        job.start()
    }

    private fun retryFile(batchId: String, fileIndex: Int) {
        synchronized(this) { controlJobs++ }
        scope.launch {
            try {
                val batch = requireNotNull(NearbyTransferController.queue.get(batchId)) { "Select the source again" }
                val index = fileIndex - 1
                val file = requireNotNull(batch.state.files.getOrNull(index)) { "Select the source again" }
                require(file.retrySubmitted && file.status in setOf(TransferFileStatus.FAILED, TransferFileStatus.CANCELLED)) { "File is not available for retry" }
                require(batch.sources.retainsRetrySource(index)) { "The temporary source has been removed. Select it again." }
                val cookie = requireNotNull(NearbyTransferController.connection.cookieFor(batch.pairing)) { "Reconnect to the receiver before retrying" }
                // A previous lost HTTP reply must not turn an already committed file into a new upload.
                val report = remoteFileReport(batch.pairing, cookie, batchId, fileIndex)
                require(report?.status != null && report.status != TransferFileStatus.TRANSFERRING) { "The receiver has not confirmed the previous transfer. Try again after reconnecting." }
                if (report.status == TransferFileStatus.COMPLETED) {
                    NearbyTransferController.queue.finishRetryClaim(batchId, fileIndex, received = true)
                    return@launch
                }
                val relative = batch.sources.relativePaths[index]
                val subset = PreparedNearbyTransfer(paths = listOf(batch.sources.paths[index]), relativePaths = listOf(relative),
                    sourceUris = listOf(batch.sources.sourceUris[index]), fileSizes = listOf(file.sizeBytes), totalBytes = file.sizeBytes,
                    privilegedPaths = listOf(batch.sources.privilegedPaths[index]),
                    directories = batch.sources.directories.filter { relative.startsWith("$it/") })
                val source = validateFiles(subset, allowEmpty = false).single()
                require(source.length == file.sizeBytes && (file.modifiedAtMillis == 0L || source.modifiedAtMillis == file.modifiedAtMillis)) { "Failas pasikeitė po peržiūros" }
                require(NearbyTransferController.connection.cookieFor(batch.pairing) != null) { "Reconnect to the receiver before retrying" }
                NearbyTransferController.start(this@NearbyTransferService, batch.pairing, subset, batch.returnPairing)
                NearbyTransferController.queue.finishRetryClaim(batchId, fileIndex)
            } catch (cancelled: CancellationException) {
                NearbyTransferController.queue.finishRetryClaim(batchId, fileIndex, "Siuntimas atšauktas")
                throw cancelled
            } catch (failure: Exception) {
                val known = setOf("Select the source again", "File is not available for retry",
                    "The temporary source has been removed. Select it again.", "Reconnect to the receiver before retrying",
                    "The receiver has not confirmed the previous transfer. Try again after reconnecting.", "Failas pasikeitė po peržiūros")
                NearbyTransferController.queue.finishRetryClaim(batchId, fileIndex,
                    failure.message?.takeIf { it in known } ?: "Could not retry the file. Check the source and reconnect to the receiver.")
            } finally {
                synchronized(this@NearbyTransferService) { controlJobs-- }
                finishIfIdle()
            }
        }
    }

    @Synchronized private fun startNext() {
        if (disconnecting || transferJob != null) return
        val batch = NearbyTransferController.queue.takeNext() ?: return
        cancelledByUser = false
        payloadBatchFailed = false
        currentBatchId = batch.id
        transferJob = scope.launch(start = kotlinx.coroutines.CoroutineStart.LAZY) {
            runTransfer(batch)
        }
        transferJob?.start()
    }

    @Synchronized private fun finishIfIdle() {
        if (disconnecting || controlJobs > 0 || transferJob != null || preparationJobs.isNotEmpty() || NearbyTransferController.queue.hasPending()) return
        if (idleStopJob?.isActive == true) return
        idleStopJob = scope.launch {
            delay(IDLE_STOP_GRACE_MILLIS)
            synchronized(this@NearbyTransferService) {
                idleStopJob = null
                if (!disconnecting && controlJobs == 0 && transferJob == null && preparationJobs.isEmpty() &&
                    !NearbyTransferController.queue.hasPending()) {
                    finishForeground()
                    stopSelf(lastStartId)
                }
            }
        }
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        disconnecting = true
        finishForeground()
        stopSelf()
        // onDestroy cancels the local work and cleans up only service-owned staging.
        ownedIds.addAll(NearbyTransferController.queue.pendingIds())
        client.dispatcher.cancelAll()
    }

    override fun onDestroy() {
        disconnecting = true
        client.dispatcher.cancelAll()
        scope.cancel()
        // Process-local queued metadata never restores a transfer after service/process death.
        NearbyTransferController.queue.cancel(ownedIds).filter { it.id != currentBatchId }.forEach { it.sources.cleanupRootPath?.let(::safeDeleteStage) }
        super.onDestroy()
    }

    private suspend fun runTransfer(batch: NearbySendBatch) {
        val pairing = batch.pairing
        val directories = batch.sources.directories
        val cleanupRoot = batch.sources.cleanupRootPath
        var terminalState: NearbyTransferState? = null
        var fileWorkersFinished = false
        // The worker owns its snapshot until it exits, independently of cleared UI history.
        var latestState = batch.state
        fun currentState() = NearbyTransferController.queue.get(batch.id)?.state ?: latestState
        fun publish(state: NearbyTransferState) {
            latestState = state
            publishBatch(batch.id, state)
        }
        try {
            val validatedDirectories = directories.map(::validateRelativePath).distinct()
            require(validatedDirectories.size <= NearbySourcePreparer.MAX_DIRECTORIES) {
                "Siunčiamame rinkinyje per daug aplankų"
            }
            val files = validateFiles(batch.sources, allowEmpty = validatedDirectories.isNotEmpty() || batch.sources.paths.isEmpty())
            val details = files.mapIndexed { index, file ->
                TransferFileProgress(
                    file.relativePath,
                    file.length,
                    status = batch.state.files.getOrNull(index)?.status
                        ?.takeIf { it == TransferFileStatus.CANCELLED }
                        ?: TransferFileStatus.WAITING,
                    localPath = file.localPath,
                    modifiedAtMillis = file.modifiedAtMillis,
                )
            }.toMutableList()
            val fileOffsets = LongArray(files.size + 1)
            files.forEachIndexed { index, file -> fileOffsets[index + 1] = Math.addExact(fileOffsets[index], file.length) }
            val totalBytes = fileOffsets.last()
            require(files.map(TransferFile::length) == batch.state.files.map { it.sizeBytes }) { "Failas pasikeitė po peržiūros" }
            var completedBytes = 0L
            var completedFiles = 0
            publish(
                NearbyTransferState(
                    status = NearbyTransferStatus.RUNNING,
                    receiverName = pairing.receiverName,
                    fileCount = files.size,
                    totalBytes = totalBytes,
                    message = if (files.isEmpty()) "Siejami telefonai" else "Siunčiama tame pačiame privačiame tinkle",
                    files = details.toList(),
                ),
            )
            val cookie = NearbyTransferController.connection.cookieFor(pairing) ?: login(pairing)
            NearbyTransferController.connection.capacity(pairing).requireFiles(files.size)
            val batchId = batch.id
            if (!batch.announced) announceFiles(pairing, cookie, details, batchId)
            validatedDirectories.sortedBy { it.count { char -> char == '/' } }
                .forEach { relative -> createRemoteDirectory(pairing, cookie, relative, batchId) }
            val payloadStartedAt = SystemClock.elapsedRealtime()
            val progressLock = Any()
            var lastProgressAt = 0L
            fun publishProgress(currentFile: String? = null, force: Boolean = false) {
                val now = SystemClock.elapsedRealtime()
                if (!force && now - lastProgressAt < PROGRESS_INTERVAL_MILLIS) return
                lastProgressAt = now
                val transferred = details.sumOf { it.transferredBytes }.coerceAtMost(totalBytes)
                val metrics = TransferProgressEstimator.calculate(transferred, totalBytes, (now - payloadStartedAt).coerceAtLeast(0L))
                publish(currentState().copy(completedFiles = completedFiles, sentBytes = transferred,
                    currentFile = currentFile ?: currentState().currentFile, files = details.toList(),
                    bytesPerSecond = metrics.bytesPerSecond, remainingMillis = metrics.remainingMillis))
            }
            val parallelism = NearbyTransferController.connection.concurrentUploads(pairing)
            NearbyReceiveConfiguration(parallelism).checkMemory()
            forEachFileBounded(files.size, parallelism, abort = {
                payloadBatchFailed = true
                payloadCalls.values.forEach(Call::cancel)
                synchronized(progressLock) { publishProgress(force = true) }
            }) { index ->
                val transferFile = files[index]
                if (cancelledByUser) throw CancellationException("Siuntimas atšauktas")
                val key = fileKey(batchId, index + 1)
                if (key in cancelledFileKeys || synchronized(progressLock) { details[index].status == TransferFileStatus.CANCELLED }) {
                    cancelledFileKeys += key
                    if (batch.announced) {
                        runCatching { sendFileControl(pairing, cookie, "/nearby/cancel-file", batchId, index + 1) }
                    }
                    synchronized(progressLock) {
                        details[index] = details[index].copy(transferredBytes = 0, status = TransferFileStatus.CANCELLED)
                        publishProgress(force = true)
                    }
                    return@forEachFileBounded
                }
                synchronized(progressLock) {
                    details[index] = details[index].copy(status = TransferFileStatus.TRANSFERRING)
                    publishProgress(transferFile.name)
                }
                try {
                    uploadReliably(
                        pairing = pairing,
                        batchId = batchId,
                        cookie = cookie,
                        source = transferFile,
                        fileIndex = index + 1,
                        fileCount = files.size,
                        totalBytes = totalBytes,
                        completedBytes = fileOffsets[index],
                    ) { fileBytes ->
                        synchronized(progressLock) {
                            details[index] = details[index].copy(transferredBytes = fileBytes, status = TransferFileStatus.TRANSFERRING)
                            publishProgress(transferFile.name)
                        }
                    }
                } catch (failure: Throwable) {
                    if (cancelledByUser || payloadBatchFailed) throw failure
                    val cancelled = key in cancelledFileKeys || runCatching {
                        remoteFileStatus(pairing, cookie, batchId, index + 1) == TransferFileStatus.CANCELLED
                    }.getOrDefault(false)
                    if (cancelled) {
                        cancelledFileKeys += key
                        synchronized(progressLock) {
                            details[index] = details[index].copy(transferredBytes = 0, status = TransferFileStatus.CANCELLED)
                            publishProgress(force = true)
                        }
                    } else {
                        // A confirmed final-save permission denial belongs to this file.
                        // Unknown failures, auth, and transport errors still abort the batch.
                        if (failure !is NearbyUploadException || !failure.isFinalSavePermissionDenied) throw failure
                        synchronized(progressLock) {
                            details[index] = details[index].copy(status = TransferFileStatus.FAILED, failure = failure.failure)
                            publishProgress(force = true)
                        }
                    }
                    return@forEachFileBounded
                } finally {
                    payloadCalls.remove(key)?.cancel()
                }
                synchronized(progressLock) {
                    completedBytes = Math.addExact(completedBytes, transferFile.length)
                    completedFiles += 1
                    details[index] = details[index].copy(transferredBytes = transferFile.length, status = TransferFileStatus.COMPLETED)
                    publishProgress(transferFile.name)
                }
            }
            fileWorkersFinished = true
            val failedFile = details.firstOrNull { it.status == TransferFileStatus.FAILED }
            val allCancelled = details.isNotEmpty() && details.all { it.status == TransferFileStatus.CANCELLED }
            val completed = NearbyTransferState(
                status = when {
                    failedFile != null -> NearbyTransferStatus.ERROR
                    allCancelled -> NearbyTransferStatus.CANCELLED
                    else -> NearbyTransferStatus.COMPLETED
                },
                receiverName = pairing.receiverName,
                fileCount = files.size,
                completedFiles = completedFiles,
                totalBytes = totalBytes,
                sentBytes = completedBytes,
                message = when {
                    files.isEmpty() -> "Telefonai susieti"
                    failedFile != null -> "Serverio klaida (${failedFile.failure?.code ?: TransferFailure.UNKNOWN.code})"
                    allCancelled -> "Siuntimas atšauktas"
                    details.any { it.status == TransferFileStatus.CANCELLED } -> "Siuntimas baigtas, dalis failų atšaukta"
                    else -> "Siuntimas baigtas"
                },
                files = details.toList(),
                remainingMillis = 0L,
            )
            terminalState = completed
        } catch (cancelled: CancellationException) {
            val state = currentState().copy(
                status = NearbyTransferStatus.CANCELLED,
                message = "Siuntimas atšauktas",
                files = stoppedFiles(TransferFileStatus.CANCELLED, currentState()),
            )
            terminalState = state
        } catch (error: Throwable) {
            val state = currentState().copy(
                status = if (cancelledByUser) NearbyTransferStatus.CANCELLED else NearbyTransferStatus.ERROR,
                message = if (cancelledByUser) "Siuntimas atšauktas" else (error.message ?: "Siuntimas nepavyko").take(240),
                files = stoppedFiles(if (cancelledByUser) TransferFileStatus.CANCELLED else TransferFileStatus.FAILED,
                    currentState().copy(files = currentState().files.map { file ->
                        if (file.status == TransferFileStatus.TRANSFERRING) file.copy(
                            failure = (error as? NearbyUploadException)?.failure,
                        ) else file
                    })),
            )
            terminalState = state
            val failurePhase = if (error is NearbySourceException) TransferPhase.SOURCE else TransferPhase.RESPONSE
            val failureCode = if (error is NearbyUploadException) error.failure ?: TransferFailure.UNKNOWN
                else TransferFailure.classify(error, failurePhase)
            TransferDiagnostics.record(TransferDiagnosticEvent(TransferRole.SEND, failurePhase,
                batchId = batch.id, fileIndex = state.files.indexOfFirst { it.status == TransferFileStatus.FAILED } + 1,
                transferredBytes = state.sentBytes, totalBytes = state.totalBytes,
                httpStatus = (error as? NearbyUploadException)?.httpStatus ?: 0, failure = failureCode,
                errno = TransferDiagnostics.errno(error)))
        } finally {
            if (terminalState?.status != NearbyTransferStatus.ERROR) TransferDiagnostics.record(TransferDiagnosticEvent(TransferRole.SEND,
                if (terminalState?.status == NearbyTransferStatus.CANCELLED) TransferPhase.CANCEL else TransferPhase.COMPLETE,
                batchId = batch.id, transferredBytes = terminalState?.sentBytes ?: latestState.sentBytes,
                totalBytes = latestState.totalBytes))
            activeCall = null
            if ((terminalState?.status == NearbyTransferStatus.CANCELLED ||
                    (terminalState?.status == NearbyTransferStatus.ERROR && !fileWorkersFinished)) &&
                NearbyTransferController.connection.supportsQueue(pairing)) {
                val cookie = NearbyTransferController.connection.cookieFor(pairing)
                if (cookie != null) runCatching { sendControl(pairing, cookie, "/nearby/cancel", batch.id) }
            }
            cleanupRoot?.let { path ->
                if (!NearbyTransferController.queue.stageInUse(path, excludingId = batch.id)) safeDeleteStage(path)
            }
            cancelledFileKeys.removeIf { it.startsWith("${batch.id}:") }
            terminalState?.let { state -> NearbyTransferController.queue.update(batch.id,
                if (cleanupRoot == null) state else state.copy(files = state.files.map { it.copy(localPath = null) })) }
            synchronized(this@NearbyTransferService) { transferJob = null; currentBatchId = null }
            startNext()
            finishIfIdle()
        }
    }

    private fun stoppedFiles(status: TransferFileStatus, state: NearbyTransferState): List<TransferFileProgress> =
        state.files.map { it.stopPending(status) }

    private fun announceFiles(pairing: NearbyPairing, cookie: String, files: List<TransferFileProgress>, batchId: String) {
        val url = "${pairing.endpoint}/nearby/manifest".toHttpUrl()
        val request = Request.Builder().url(url)
            .post(NearbyTransferManifest.encode(files).toRequestBody("application/json".toMediaType()))
            .header("Cookie", cookie).header("X-AF-Batch-ID", batchId).build()
        val call = NearbyTls.client(client, pairing.code).newCall(request)
        if (request.url.encodedPath != "/upload") call.timeout().timeout(15, TimeUnit.SECONDS)
        activeCall = call
        call.execute().use { response ->
            checkSessionResponse(pairing, response.code)
            // Older AF receivers do not support metadata but still accept files.
            require(response.isSuccessful || response.code == 404) { "Siuntimo rinkinio keliai nesutampa" }
        }
    }

    private fun login(pairing: NearbyPairing, rememberSession: Boolean = true, batchId: String? = currentBatchId,
        chatName: String? = null,
    ): String {
        val batch = batchId?.let(NearbyTransferController.queue::get)
        val group = NearbyGroupController.state.value
        val ownGroupName = group.ownPairing?.receiverName?.takeIf {
            group.members.any { member -> member.pairing == pairing }
        }
        val senderName = chatName?.takeIf(String::isNotBlank) ?: batch?.returnPairing?.receiverName ?: ownGroupName ?: Build.MODEL
        val result = NearbyLoginClient.login(client, pairing, senderName,
            checkCancelled = {
                if (disconnecting || batchId != null && NearbyTransferController.queue.get(batchId)?.state?.status?.finished() != false)
                    throw CancellationException("Siuntimas atšauktas")
            },
            onCall = { activeCall = it }, onWaiting = {
                batch?.let { publishBatch(it.id, it.state.copy(message = "Laukiama gavėjo patvirtinimo")) }
            })
        if (rememberSession) {
            NearbyChatController.beginSession(pairing)
            NearbyTransferController.connection.remember(pairing, result.cookie, result.expires,
                supportsProfile = result.profileSupported && group.status == NearbyGroupStatus.IDLE)
            NearbyTransferController.connection.setQueueSupported(pairing, result.queue)
            NearbyTransferController.connection.setConcurrentUploads(pairing, result.concurrency)
            NearbyTransferController.connection.setCapacity(pairing, result.capacity)
        }
        return result.cookie
    }

    private fun announceReturnPeer(pairing: NearbyPairing, cookie: String, returnPairing: NearbyPairing) {
        val exchange = NearbyGroupController.state.value.status == NearbyGroupStatus.IDLE &&
            NearbyTransferController.connection.supportsProfile(pairing, cookie)
        val request = Request.Builder().url("${pairing.endpoint}/nearby/peer")
            .apply {
                if (exchange) {
                    header(NearbyProfilePhoto.VERSION, "1")
                    (application as com.affilemanager.app.AFFileManagerApplication).graph.uiPreferences.outgoingPhoto?.let {
                        header(NearbyProfilePhoto.PHOTO, it.encoded)
                    }
                }
            }
            .header("Cookie", cookie).post(returnPairing.encoded().toRequestBody("text/plain".toMediaType())).build()
        val call = NearbyTls.client(client, pairing.code).newCall(request)
        if (request.url.encodedPath != "/upload") call.timeout().timeout(15, TimeUnit.SECONDS)
        activeCall = call
        call.execute().use { response ->
            checkSessionResponse(pairing, response.code)
            // Previous AF versions remain usable for one-way transfers.
            require(response.isSuccessful || response.code == 404) { "Gavimo sesija nepatvirtinta" }
            if (exchange && response.isSuccessful && response.header(NearbyProfilePhoto.VERSION) == "1") {
                NearbyTransferHistoryController.updatePeerPhoto(pairing, response.header(NearbyProfilePhoto.PHOTO))
            }
        }
    }

    private fun upload(
        pairing: NearbyPairing,
        batchId: String,
        cookie: String,
        source: TransferFile,
        fileIndex: Int,
        fileCount: Int,
        totalBytes: Long,
        completedBytes: Long,
        onProgress: (Long) -> Unit,
    ) {
        val relativePath = source.relativePath
        TransferDiagnostics.record(TransferDiagnosticEvent(TransferRole.SEND, TransferPhase.SOURCE,
            batchId, fileIndex, totalBytes = source.length))
        val directory = relativePath.substringBeforeLast('/', "")
        val name = relativePath.substringAfterLast('/')
        val url = "${pairing.endpoint}/".toHttpUrl().newBuilder()
            .addPathSegment("upload")
            .addQueryParameter("dir", directory)
            .addQueryParameter("name", name)
            .addQueryParameter("fileIndex", fileIndex.toString())
            .addQueryParameter("fileCount", fileCount.toString())
            .addQueryParameter("batchBytes", totalBytes.toString())
            .addQueryParameter("batchOffset", completedBytes.toString())
            .build()
        val request = Request.Builder()
            .url(url)
            .post(ProgressSourceRequestBody(source, fileKey(batchId, fileIndex), onProgress))
            .header("Cookie", cookie)
            .header("X-AF-Batch-ID", batchId)
            .header("User-Agent", "AF-File-Manager/Nearby")
            .build()
        val call = NearbyTls.client(client, pairing.code).newCall(request)
        if (request.url.encodedPath != "/upload") call.timeout().timeout(15, TimeUnit.SECONDS)
        val uploadKey = fileKey(batchId, fileIndex)
        check(payloadCalls.putIfAbsent(uploadKey, call) == null) { "Failas jau siunčiamas" }
        try {
        if (payloadBatchFailed || cancelledByUser || uploadKey in cancelledFileKeys) {
            call.cancel(); throw CancellationException("Siuntimas atšauktas")
        }
        call.execute().use { response ->
            checkSessionResponse(pairing, response.code)
            if (!response.isSuccessful) {
                val code = TransferFailure.fromCode(response.header(LanHttpServer.ERROR_CODE_HEADER))
                val phaseCode = response.header(LanHttpServer.ERROR_PHASE_HEADER)
                val receiverPhase = TransferPhase.entries.firstOrNull { it.code == phaseCode }
                TransferDiagnostics.record(TransferDiagnosticEvent(TransferRole.SEND, TransferPhase.RESPONSE,
                    batchId, fileIndex, totalBytes = source.length, httpStatus = response.code, failure = code))
                throw NearbyUploadException(response.code, code,
                    if (code != null) "Serverio klaida (${code.code})" else
                        response.peekBody(200L).string().ifBlank { null } ?: "Gavęs telefonas atmetė failą (${response.code})",
                    receiverPhase)
            }
        }
        } finally { payloadCalls.remove(uploadKey, call) }
    }

    private suspend fun uploadReliably(
        pairing: NearbyPairing,
        batchId: String,
        cookie: String,
        source: TransferFile,
        fileIndex: Int,
        fileCount: Int,
        totalBytes: Long,
        completedBytes: Long,
        onProgress: (Long) -> Unit,
    ) {
        var attempt = 1
        while (true) {
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            try {
                upload(
                    pairing = pairing,
                    batchId = batchId,
                    cookie = cookie,
                    source = source,
                    fileIndex = fileIndex,
                    fileCount = fileCount,
                    totalBytes = totalBytes,
                    completedBytes = completedBytes,
                    onProgress = onProgress,
                )
                return
            } catch (failure: Throwable) {
                if (failure is CancellationException || cancelledByUser || payloadBatchFailed ||
                    fileKey(batchId, fileIndex) in cancelledFileKeys) throw failure
                val recovery = uploadRecovery(pairing, cookie, batchId, fileIndex, source.length, failure, attempt)
                when (recovery) {
                    NearbyUploadRecovery.COMPLETE -> return
                    NearbyUploadRecovery.CANCEL -> throw CancellationException("Siuntimas atšauktas")
                    NearbyUploadRecovery.RETRY -> {
                        delay(NearbyTransferRetry.retryDelayMillis(attempt))
                        attempt += 1
                    }
                    NearbyUploadRecovery.WAIT, NearbyUploadRecovery.FAIL -> throw failure
                }
            }
        }
    }

    private suspend fun uploadRecovery(
        pairing: NearbyPairing,
        cookie: String,
        batchId: String,
        fileIndex: Int,
        expectedBytes: Long,
        failure: Throwable,
        attempt: Int,
    ): NearbyUploadRecovery {
        if (!NearbyTransferController.connection.supportsQueue(pairing)) return NearbyUploadRecovery.FAIL
        val window = NearbyRecoveryWindow(SystemClock.elapsedRealtime())
        repeat(NearbyTransferRetry.MAX_STATUS_CHECKS) { check ->
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            if (cancelledByUser || fileKey(batchId, fileIndex) in cancelledFileKeys)
                throw CancellationException("Siuntimas atšauktas")
            if (window.expired(SystemClock.elapsedRealtime())) return NearbyUploadRecovery.FAIL
            val report = runCatching { remoteFileReport(pairing, cookie, batchId, fileIndex,
                minOf(3_000L, window.remainingMillis(SystemClock.elapsedRealtime())).coerceAtLeast(1L)) }.getOrNull()
            if (NearbyTransferController.connection.cookieFor(pairing) == null) return NearbyUploadRecovery.FAIL
            val now = SystemClock.elapsedRealtime()
            window.observe(now, report?.status != null,
                awaitingSave = report?.status == TransferFileStatus.TRANSFERRING && report.receivedBytes == expectedBytes)
            val recoveredFailure = if (failure is java.io.IOException && failure !is NearbySourceException &&
                report?.failure != null) {
                val directFailure = failure as? NearbyUploadException
                NearbyUploadException(directFailure?.httpStatus ?: 500, report.failure, failure.message.orEmpty(),
                    directFailure?.takeIf { it.failure == report.failure }?.receiverPhase)
            } else failure
            TransferDiagnostics.record(TransferDiagnosticEvent(TransferRole.SEND, TransferPhase.RECOVER,
                batchId, fileIndex, transferredBytes = report?.receivedBytes ?: 0,
                failure = report?.failure ?: (failure as? NearbyUploadException)?.failure))
            val decision = NearbyTransferRetry.decide(recoveredFailure, report?.status, attempt)
            if (decision == NearbyUploadRecovery.FAIL && report?.failure != null &&
                recoveredFailure is NearbyUploadException) {
                throw NearbyUploadException(recoveredFailure.httpStatus, report.failure,
                    "Serverio klaida (${report.failure.code})", recoveredFailure.receiverPhase)
            }
            if (decision != NearbyUploadRecovery.WAIT) return decision
            if (window.expired(now)) return NearbyUploadRecovery.FAIL
            delay(minOf(NearbyTransferRetry.statusDelayMillis(check), window.remainingMillis(now)))
        }
        return NearbyUploadRecovery.FAIL
    }

    private fun createRemoteDirectory(pairing: NearbyPairing, cookie: String, relativePath: String, batchId: String) {
        val url = "${pairing.endpoint}/".toHttpUrl().newBuilder()
            .addPathSegment("mkdir")
            .addQueryParameter("path", relativePath)
            .build()
        val request = Request.Builder()
            .url(url)
            .post(ByteArray(0).toRequestBody("application/octet-stream".toMediaType()))
            .header("Cookie", cookie)
            .header("X-AF-Batch-ID", batchId)
            .header("User-Agent", "AF-File-Manager/Nearby")
            .build()
        val call = NearbyTls.client(client, pairing.code).newCall(request)
        if (request.url.encodedPath != "/upload") call.timeout().timeout(15, TimeUnit.SECONDS)
        activeCall = call
        call.execute().use { response ->
            checkSessionResponse(pairing, response.code)
            require(response.isSuccessful) {
                response.body.string().take(200).ifBlank { null }
                    ?: "Gavęs telefonas neatvėrė aplanko (${response.code})"
            }
        }
    }

    private fun checkSessionResponse(pairing: NearbyPairing, status: Int) {
        check(!NearbyTransferController.connection.clearIfRejected(pairing, status)) { "Gavimo sesija nepatvirtinta" }
    }

    private fun validateFiles(sources: PreparedNearbyTransfer, allowEmpty: Boolean): List<TransferFile> {
        val paths = sources.paths
        val relativePaths = sources.relativePaths
        val sourceUris = sources.sourceUris
        val privilegedPaths = sources.privilegedPaths
        require(
            paths.size <= NearbySourcePreparer.MAX_FILES &&
                paths.size == relativePaths.size &&
                paths.size == sourceUris.size &&
                paths.size == privilegedPaths.size &&
                (sources.fileSizes.isEmpty() || sources.fileSizes.size == paths.size) &&
                (paths.isNotEmpty() || allowEmpty),
        ) {
            "Netinkamas siunčiamų failų skaičius"
        }
        var total = 0L
        val seenSources = HashSet<String>()
        return relativePaths.indices.map { index ->
            val relativePath = validateRelativePath(relativePaths[index])
            val uriValue = sourceUris[index]
            val privilegedPath = privilegedPaths[index]
            val transfer = if (privilegedPath != null) {
                require(uriValue == null && paths[index].isBlank() && seenSources.add("privileged:$privilegedPath")) {
                    "Siuntimo rinkinio keliai nesutampa"
                }
                val repository = (application as com.affilemanager.app.AFFileManagerApplication).graph.privilegedFiles
                val entry = repository.readEntry(privilegedPath)
                require(!entry.isDirectory && entry.sizeBytes == sources.fileSizes.getOrNull(index)) { "Failas pasikeitė po peržiūros" }
                TransferFile(null, null, relativePath, entry.sizeBytes, entry.modifiedAtMillis, privilegedPath)
            } else if (uriValue == null) {
                val file = File(paths[index]).canonicalFile
                require(file.isFile && file.canRead()) { "Failas nepasiekiamas: ${file.name}" }
                require(seenSources.add("file:${file.absolutePath}")) { "Tas pats failas siuntimo rinkinyje kartojasi" }
                TransferFile(
                    file = file,
                    contentUri = null,
                    relativePath = relativePath,
                    length = file.length(),
                    modifiedAtMillis = file.lastModified(),
                )
            } else {
                require(paths[index].isBlank()) { "Siuntimo rinkinio keliai nesutampa" }
                val uri = uriValue.toUri()
                require(uri.scheme == "content" && seenSources.add("uri:$uri")) {
                    "Palaikomos tik Android dokumentų nuorodos"
                }
                val expected = sources.fileSizes.getOrNull(index)
                    ?: throw IllegalArgumentException("Failo dydis nepasiekiamas: ${relativePath.substringAfterLast('/')}")
                val measured = contentLength(uri) ?: expected
                require(measured == expected) { "Failas pasikeitė po peržiūros" }
                contentResolver.openInputStream(uri)?.use { Unit }
                    ?: throw IllegalArgumentException("Failo srautas nepasiekiamas: ${relativePath.substringAfterLast('/')}")
                TransferFile(
                    file = null,
                    contentUri = uri,
                    relativePath = relativePath,
                    length = measured,
                    modifiedAtMillis = 0L,
                )
            }
            require(transfer.length in 0..LanHttpServer.MAX_UPLOAD_BYTES) {
                "Failas viršija saugyklos ribą"
            }
            total = Math.addExact(total, transfer.length)
            require(total <= NearbySourcePreparer.MAX_TOTAL_BYTES) { "Siuntimo rinkinys viršija 60 GB ribą" }
            transfer
        }
    }

    private fun validateRelativePath(value: String): String {
        require(value.length in 1..4_096 && '\u0000' !in value) { "Netinkamas santykinis kelias" }
        val normalized = value.replace('\\', '/')
        require(!normalized.startsWith('/') && !normalized.endsWith('/')) { "Netinkamas santykinis kelias" }
        val parts = normalized.split('/')
        require(parts.none(String::isBlank)) { "Netinkamas santykinis kelias" }
        require(parts.isNotEmpty() && parts.size <= 65) { "Netinkamas santykinis kelias" }
        return parts.joinToString("/") { FileSystemRules.validateFileName(it).getOrThrow() }
    }

    private fun contentLength(uri: Uri): Long? {
        val descriptorSize = runCatching {
            contentResolver.openAssetFileDescriptor(uri, "r")?.use { descriptor ->
                descriptor.length.takeIf { it >= 0L }
            }
        }.getOrNull()
        val statSize = runCatching {
            contentResolver.openFileDescriptor(uri, "r")?.use { descriptor ->
                descriptor.statSize.takeIf { it >= 0L }
            }
        }.getOrNull()
        var providerSize: Long? = null
        runCatching {
            contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.SIZE), null, null, null)
        }.getOrNull()?.use { cursor ->
            if (cursor.moveToFirst()) {
                cursor.getColumnIndex(android.provider.OpenableColumns.SIZE).takeIf { it >= 0 && !cursor.isNull(it) }
                    ?.let { index -> providerSize = cursor.getLong(index).takeIf { it >= 0L } }
            }
        }
        return descriptorSize ?: statSize ?: providerSize
    }

    private inner class TransferFile(
        val file: File?,
        val contentUri: Uri?,
        val relativePath: String,
        val length: Long,
        val modifiedAtMillis: Long,
        val privilegedPath: String? = null,
    ) {
        val name: String get() = relativePath.substringAfterLast('/')
        val localPath: String? get() = file?.absolutePath
        fun openInput(): InputStream = privilegedPath?.let {
            (application as com.affilemanager.app.AFFileManagerApplication).graph.privilegedFiles.openInput(it)
        } ?: file?.let(::FileInputStream)
            ?: contentResolver.openInputStream(requireNotNull(contentUri))
            ?: throw IOException("Failo srautas nepasiekiamas: $name")
    }

    private fun cancelTransfer(ids: Set<String>? = null) {
        val abandoned = NearbyTransferController.queue.cancel(ids)
        if (ids != null && abandoned.isEmpty()) { finishIfIdle(); return }
        ownedIds.addAll(abandoned.map { it.id })
        synchronized(this) {
            if (ids == null || !NearbyTransferController.queue.hasPending()) {
                client.dispatcher.cancelAll()
                preparationJobs.values.forEach { it.cancel() }
            }
            if (ids == null || currentBatchId in ids) {
                cancelledByUser = true
                transferJob?.cancel(CancellationException("Siuntimas atšauktas"))
            }
        }
        synchronized(this) { controlJobs++ }
        scope.launch {
            try {
            // Local temporary copies do not wait for a slow/unreachable peer's acknowledgement.
            abandoned.filter { it.id != currentBatchId }.forEach { it.sources.cleanupRootPath?.let(::safeDeleteStage) }
            abandoned.forEach { batch ->
                val cookie = NearbyTransferController.connection.cookieFor(batch.pairing)
                if (cookie != null && NearbyTransferController.connection.supportsQueue(batch.pairing)) {
                    runCatching { sendControl(batch.pairing, cookie, "/nearby/cancel", batch.id) }
                }
            }
            } finally {
                synchronized(this@NearbyTransferService) { controlJobs-- }
                finishIfIdle()
            }
        }
    }

    private fun cancelFile(batchId: String, fileIndex: Int) {
        if (!NearbyTransferController.queue.cancelFile(batchId, fileIndex)) return
        val key = fileKey(batchId, fileIndex)
        cancelledFileKeys += key
        payloadCalls[key]?.cancel()
        val batch = NearbyTransferController.queue.get(batchId) ?: return
        val cookie = NearbyTransferController.connection.cookieFor(batch.pairing) ?: return
        if (!NearbyTransferController.connection.supportsQueue(batch.pairing)) return
        synchronized(this) { controlJobs++ }
        scope.launch {
            try {
                runCatching { sendFileControl(batch.pairing, cookie, "/nearby/cancel-file", batchId, fileIndex) }
            } finally {
                synchronized(this@NearbyTransferService) { controlJobs-- }
                finishIfIdle()
            }
        }
    }

    private fun disconnectPeer(notifyPeer: Boolean) {
        if (disconnecting) return
        disconnecting = true
        val peer = NearbyTransferController.connectedPairing()
        val cookie = peer?.let(NearbyTransferController.connection::cookieFor)
        cancelTransfer()
        NearbyTransferController.connection.clear()
        NearbyChatController.endSession()
        scope.launch {
            try {
                if (notifyPeer && peer != null && cookie != null) {
                    // Disconnect never asks a new sender approval merely to close a session.
                    sendControl(peer, cookie, "/nearby/disconnect")
                }
            } catch (_: Exception) {
                // Local stop is unconditional, even when the other phone is already gone.
            } finally {
                NearbyTransferController.connection.clear()
                LanTransferController.stop(this@NearbyTransferService)
                finishForeground()
                stopSelf(lastStartId)
            }
        }
    }

    private fun sendMessage(raw: String, senderName: String) {
        val message = runCatching { NearbyChatController.validate(raw) }.getOrElse {
            NearbyChatController.failed(it.message ?: "Žinutės išsiųsti nepavyko")
            finishIfIdle()
            return
        }
        val peer = NearbyTransferController.connectedPairing()
        if (peer == null) {
            NearbyChatController.failed("Telefonas nebeprisijungęs")
            finishIfIdle()
            return
        }
        synchronized(this) { controlJobs++ }
        NearbyChatController.sending(true)
        scope.launch {
            try {
                val cookie = NearbyTransferController.connection.cookieFor(peer) ?: login(peer, batchId = null, chatName = senderName)
                val request = Request.Builder().url("${peer.endpoint}/nearby/message")
                    .header("Cookie", cookie)
                    .post(message.toRequestBody("text/plain; charset=utf-8".toMediaType()))
                    .build()
                NearbyTls.client(client, peer.code).newCall(request).apply { timeout().timeout(15, TimeUnit.SECONDS) }.execute().use { response ->
                    require(response.code != 403 || response.header("X-AF-Message-Blocked") != "1") {
                        "Žinutės iš šio telefono užblokuotos"
                    }
                    checkSessionResponse(peer, response.code)
                    require(response.isSuccessful) { "Žinutės išsiųsti nepavyko (${response.code})" }
                }
                NearbyChatController.sent(senderName.ifBlank { "Šis telefonas" }, message)
            } catch (failure: Exception) {
                NearbyChatController.failed(
                    if (failure is IllegalArgumentException || failure is IllegalStateException) {
                        failure.message?.take(240) ?: "Žinutės išsiųsti nepavyko"
                    } else {
                        // Socket/provider messages are platform copy and may use another language.
                        "Žinutės išsiųsti nepavyko"
                    },
                )
            } finally {
                synchronized(this@NearbyTransferService) { controlJobs-- }
                finishIfIdle()
            }
        }
    }

    private fun sendControl(peer: NearbyPairing, cookie: String, path: String, id: String? = null) {
        val request = Request.Builder().url("${peer.endpoint}$path").header("Cookie", cookie)
            .post(ByteArray(0).toRequestBody(null)).apply { if (id != null) header("X-AF-Batch-ID", id) }.build()
        val call = NearbyTls.client(client, peer.code).newCall(request)
        call.timeout().timeout(3, TimeUnit.SECONDS)
        call.execute().use { require(it.isSuccessful || it.code == 404) { "Gavimo sesija nepatvirtinta" } }
    }

    private fun sendFileControl(
        peer: NearbyPairing,
        cookie: String,
        path: String,
        batchId: String,
        fileIndex: Int,
    ) {
        val url = "${peer.endpoint}$path".toHttpUrl().newBuilder()
            .addQueryParameter("fileIndex", fileIndex.toString())
            .build()
        val request = Request.Builder().url(url).header("Cookie", cookie).header("X-AF-Batch-ID", batchId)
            .post(ByteArray(0).toRequestBody(null)).build()
        NearbyTls.client(client, peer.code).newCall(request).apply { timeout().timeout(3, TimeUnit.SECONDS) }.execute().use {
            require(it.isSuccessful || it.code == 404) { "Gavimo sesija nepatvirtinta" }
        }
    }

    private data class RemoteFileReport(val status: TransferFileStatus?, val receivedBytes: Long = 0, val failure: TransferFailure? = null)

    private fun remoteFileStatus(peer: NearbyPairing, cookie: String, batchId: String, fileIndex: Int): TransferFileStatus? =
        remoteFileReport(peer, cookie, batchId, fileIndex)?.status

    private fun remoteFileReport(
        peer: NearbyPairing,
        cookie: String,
        batchId: String,
        fileIndex: Int,
        timeoutMillis: Long = 3_000L,
    ): RemoteFileReport? {
        if (!NearbyTransferController.connection.supportsQueue(peer)) return null
        val url = "${peer.endpoint}/nearby/file-status".toHttpUrl().newBuilder()
            .addQueryParameter("fileIndex", fileIndex.toString())
            .build()
        val request = Request.Builder().url(url).header("Cookie", cookie).header("X-AF-Batch-ID", batchId).get().build()
        return NearbyTls.client(client, peer.code).newCall(request).apply { timeout().timeout(timeoutMillis, TimeUnit.MILLISECONDS) }.execute().use { response ->
            checkSessionResponse(peer, response.code)
            if (!response.isSuccessful) return@use null
            RemoteFileReport(runCatching { TransferFileStatus.valueOf(response.peekBody(32L).string()) }.getOrNull(),
                response.header(LanHttpServer.RECEIVED_BYTES_HEADER)?.toLongOrNull()?.coerceIn(0L, LanHttpServer.MAX_UPLOAD_BYTES) ?: 0L,
                TransferFailure.fromCode(response.header(LanHttpServer.ERROR_CODE_HEADER)))
        }
    }

    private fun fileKey(batchId: String, fileIndex: Int): String = "$batchId:$fileIndex"

    private fun publishBatch(batchId: String, state: NearbyTransferState) {
        NearbyTransferController.queue.update(batchId, state)
        // Updating an active foreground notification does not require the optional Android 13
        // notification-drawer permission. The transfer remains visible in Android's foreground
        // service UI even when that permission is unavailable.
        startAsForeground(progressNotification(state))
    }

    private fun safeDeleteStage(path: String) {
        if (NearbyTransferController.queue.stageInUse(path, excludingId = currentBatchId)) return
        if (!NearbyStagingCleanup.delete(File(cacheDir, "nearby-send-staging"), path)) {
            android.util.Log.w("NearbyTransfer", "nearby_stage_cleanup_failed")
        }
    }

    private fun createChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            appString(R.string.nearby_transfer_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply { setShowBadge(false) }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun startAsForeground(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun progressNotification(state: NearbyTransferState): Notification {
        val max = state.totalBytes.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        val progress = if (state.totalBytes <= 0) 0 else
            ((state.sentBytes.toDouble() / state.totalBytes.toDouble()) * max).toInt().coerceIn(0, max)
        return notificationBuilder()
            .setContentTitle(appString(R.string.nearby_transfer_notification_title))
            .setContentText(
                nearbyTransferNotificationText(
                    state,
                    appLanguageContext().resources.configuration.locales[0].language,
                    appString(R.string.nearby_transfer_starting_text),
                ),
            )
            .setProgress(max.coerceAtLeast(1), progress, state.totalBytes <= 0)
            .setOngoing(state.status in setOf(NearbyTransferStatus.STARTING, NearbyTransferStatus.RUNNING))
            .addAction(0, appString(R.string.stop), cancelPendingIntent())
            .build()
    }

    private fun finishForeground() = stopForeground(STOP_FOREGROUND_REMOVE)

    private fun notificationBuilder(): NotificationCompat.Builder {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_app)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setContentIntent(openIntent)
    }

    private fun cancelPendingIntent(): PendingIntent = PendingIntent.getService(
        this,
        2,
        Intent(this, NearbyTransferService::class.java).setAction(ACTION_CANCEL),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private inner class ProgressSourceRequestBody(
        private val source: TransferFile,
        private val uploadKey: String,
        private val onProgress: (Long) -> Unit,
    ) : RequestBody() {
        override fun isOneShot() = true
        override fun contentType() = "application/octet-stream".toMediaType()
        override fun contentLength(): Long = source.length

        override fun writeTo(sink: BufferedSink) {
            val opened = try { source.openInput() } catch (failure: IOException) { throw NearbySourceException(failure) }
            opened.use { input ->
                val buffer = ByteArray(NearbyTransferTuning.IO_BUFFER_BYTES)
                var sent = 0L
                var nextProgressAt = 0L
                try {
                    while (sent < source.length) {
                        if (cancelledByUser || payloadBatchFailed || uploadKey in cancelledFileKeys) throw CancellationException("Siuntimas atšauktas")
                        val read = try { input.read(buffer, 0, minOf(buffer.size.toLong(), source.length - sent).toInt()) }
                            catch (failure: IOException) { throw NearbySourceException(failure) }
                        if (read < 0) throw NearbySourceException(java.io.EOFException("source ended"))
                        sink.write(buffer, 0, read)
                        sent = Math.addExact(sent, read.toLong())
                        // Some document providers yield many short reads. Do not copy
                        // and lock the shared file list on each one.
                        val now = SystemClock.elapsedRealtime()
                        if (sent == source.length || now >= nextProgressAt) {
                            onProgress(sent)
                            nextProgressAt = now + PROGRESS_INTERVAL_MILLIS
                        }
                    }
                } finally {
                    buffer.fill(0)
                }
            }
        }
    }
}

/** Keeps user file names untouched while localizing only app-owned notification status copy. */
internal fun nearbyTransferNotificationText(
    state: NearbyTransferState,
    language: String,
    startingText: String,
): String = state.currentFile
    ?: state.message?.let { UiTranslator.translate(it, language) }
    ?: startingText
