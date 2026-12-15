package com.affilemanager.app.operations

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

enum class OperationStatus {
    QUEUED,
    RUNNING,
    PAUSED,
    SUCCEEDED,
    COMPLETED_WITH_ERRORS,
    FAILED,
    CANCELLED,
    INTERRUPTED,
}

enum class OperationStage { PREPARING, PROCESSING, PUBLISHING_INDEX }

data class OperationSnapshot(
    val id: String,
    val title: String,
    val status: OperationStatus,
    val completedItems: Int = 0,
    val totalItems: Int? = null,
    val completedBytes: Long = 0,
    val totalBytes: Long? = null,
    val currentName: String? = null,
    val message: String? = null,
    val startedAtMillis: Long? = null,
    val finishedAtMillis: Long? = null,
    val retryable: Boolean = false,
    val errorCount: Int = 0,
    val stage: OperationStage = OperationStage.PREPARING,
)

/** Byte/item progress is not the completion of a later index commit. */
fun OperationSnapshot.visibleProgress(): Float? {
    if (status == OperationStatus.SUCCEEDED) return 1f
    if (stage != OperationStage.PROCESSING) return null
    return when {
        totalBytes != null && totalBytes > 0 -> (completedBytes.toDouble() / totalBytes).coerceIn(0.0, 1.0).toFloat()
        totalItems != null && totalItems > 0 -> (completedItems.toDouble() / totalItems).coerceIn(0.0, 1.0).toFloat()
        else -> null
    }
}

class OperationContext internal constructor(
    private val id: String,
    private val paused: MutableStateFlow<Boolean>,
    private val publish: (OperationSnapshot.() -> OperationSnapshot) -> Unit,
) {
    internal var completionStatus: OperationStatus = OperationStatus.SUCCEEDED
        private set
    private var pendingItems = 0
    private var pendingBytes = 0L
    private var pendingName: String? = null
    private var lastProgressPublishNanos = 0L

    companion object {
        private const val PROGRESS_PUBLISH_INTERVAL_NANOS = 100_000_000L
        fun background(): OperationContext = OperationContext("background", MutableStateFlow(false)) { }
    }

    suspend fun checkpoint() {
        currentCoroutineContext().ensureActive()
        if (paused.value) {
            flushProgress()
            publish { copy(status = OperationStatus.PAUSED) }
            paused.first { value -> !value }
            publish { copy(status = OperationStatus.RUNNING) }
        }
        currentCoroutineContext().ensureActive()
    }

    fun setTotals(items: Int?, bytes: Long?) {
        publish { copy(totalItems = items, totalBytes = bytes, stage = OperationStage.PROCESSING) }
    }

    fun setStage(stage: OperationStage) {
        flushProgress()
        publish { copy(stage = stage) }
    }

    @Synchronized
    fun progress(itemDelta: Int = 0, byteDelta: Long = 0, currentName: String? = null) {
        pendingItems = Math.addExact(pendingItems, itemDelta)
        pendingBytes = Math.addExact(pendingBytes, byteDelta)
        if (currentName != null) pendingName = currentName
        val now = System.nanoTime()
        if (lastProgressPublishNanos == 0L ||
            now - lastProgressPublishNanos >= PROGRESS_PUBLISH_INTERVAL_NANOS
        ) {
            flushProgressLocked(now)
        }
    }

    @Synchronized
    internal fun flushProgress() {
        flushProgressLocked(System.nanoTime())
    }

    private fun flushProgressLocked(now: Long) {
        if (pendingItems == 0 && pendingBytes == 0L && pendingName == null) return
        val itemDelta = pendingItems
        val byteDelta = pendingBytes
        val currentName = pendingName
        pendingItems = 0
        pendingBytes = 0L
        pendingName = null
        lastProgressPublishNanos = now
        publish {
            copy(
                completedItems = completedItems + itemDelta,
                completedBytes = completedBytes + byteDelta,
                currentName = currentName ?: this.currentName,
                stage = if (itemDelta > 0 || byteDelta > 0) OperationStage.PROCESSING else stage,
            )
        }
    }

    fun note(message: String) {
        flushProgress()
        publish { copy(message = message) }
    }

    fun completeWithErrors(errorCount: Int, message: String) {
        require(errorCount > 0) { "Klaidų skaičius turi būti teigiamas" }
        flushProgress()
        completionStatus = OperationStatus.COMPLETED_WITH_ERRORS
        publish { copy(errorCount = errorCount, message = message, retryable = true) }
    }

    fun setRetryable(value: Boolean) {
        publish { copy(retryable = value) }
    }
}

class FileOperationManager(
    private val scope: CoroutineScope,
    private val onOperationQueued: () -> Unit = {},
) {
    companion object {
        private const val MAX_QUEUED_OPERATIONS = 32
        private const val MAX_VISIBLE_HISTORY = 64
    }

    private data class Request(
        val id: String,
        val title: String,
        val block: suspend OperationContext.() -> Unit,
    )

    private val queue = Channel<Request>(capacity = MAX_QUEUED_OPERATIONS)
    private val pauseSignals = ConcurrentHashMap<String, MutableStateFlow<Boolean>>()
    private val runningJobs = ConcurrentHashMap<String, Job>()
    private val cancelledBeforeStart = ConcurrentHashMap.newKeySet<String>()
    private val _operations = MutableStateFlow<List<OperationSnapshot>>(emptyList())
    val operations: StateFlow<List<OperationSnapshot>> = _operations.asStateFlow()
    // New results only: restored history must never reopen old error dialogs.
    // The visible history retains details if more than 64 results arrive before the UI returns.
    private val _resultNotifications = MutableStateFlow<List<OperationSnapshot>>(emptyList())
    val resultNotifications = _resultNotifications.asStateFlow()

    init {
        scope.launch {
            for (request in queue) {
                if (cancelledBeforeStart.remove(request.id)) continue
                val paused = pauseSignals.getOrPut(request.id) { MutableStateFlow(false) }
                update(request.id) {
                    copy(status = OperationStatus.RUNNING, startedAtMillis = System.currentTimeMillis())
                }
                val operationJob = launch(start = CoroutineStart.LAZY) {
                    val context = OperationContext(request.id, paused) { transform -> update(request.id, transform) }
                    try {
                        request.block(context)
                        context.flushProgress()
                        update(request.id) {
                            copy(
                                status = context.completionStatus,
                                currentName = null,
                                finishedAtMillis = System.currentTimeMillis(),
                            )
                        }
                        if (context.completionStatus == OperationStatus.COMPLETED_WITH_ERRORS) notifyResult(request.id)
                    } catch (_: CancellationException) {
                        context.flushProgress()
                        update(request.id) {
                            copy(status = OperationStatus.CANCELLED, finishedAtMillis = System.currentTimeMillis())
                        }
                    } catch (error: Throwable) {
                        context.flushProgress()
                        update(request.id) {
                            copy(
                                status = OperationStatus.FAILED,
                                message = error.message ?: error::class.java.simpleName,
                                finishedAtMillis = System.currentTimeMillis(),
                            )
                        }
                        notifyResult(request.id)
                    } finally {
                        runningJobs.remove(request.id)
                        pauseSignals.remove(request.id)
                    }
                }
                runningJobs[request.id] = operationJob
                // A timeout may cancel the lazy job before its try/finally ever runs.
                operationJob.invokeOnCompletion { cause ->
                    if (cause is CancellationException && runningJobs.remove(request.id, operationJob)) {
                        pauseSignals.remove(request.id)
                        update(request.id) { copy(status = OperationStatus.CANCELLED, finishedAtMillis = System.currentTimeMillis()) }
                    }
                }
                if (cancelledBeforeStart.remove(request.id)) operationJob.cancel()
                operationJob.start()
                operationJob.join()
            }
        }
    }

    fun submit(title: String, block: suspend OperationContext.() -> Unit): Result<String> {
        val id = UUID.randomUUID().toString()
        return submitExisting(id, title, retryable = false, block = block)
    }

    fun submitExisting(
        id: String,
        title: String,
        retryable: Boolean,
        block: suspend OperationContext.() -> Unit,
    ): Result<String> {
        require(id.isNotBlank() && id.length <= 80) { "Netinkama operacijos tapatybė" }
        if (runningJobs.containsKey(id)) return Result.failure(IllegalStateException("Operacija jau vykdoma"))
        val snapshot = OperationSnapshot(id = id, title = title, status = OperationStatus.QUEUED, retryable = retryable)
        _operations.update { current ->
            (listOf(snapshot) + current.filterNot { it.id == id }).take(MAX_VISIBLE_HISTORY)
        }
        val result = queue.trySend(Request(id, title, block))
        if (result.isFailure) {
            update(id) { copy(status = OperationStatus.FAILED, message = "Operacijų eilė pilna") }
            return Result.failure(IllegalStateException("Operacijų eilė pilna"))
        }
        runCatching(onOperationQueued)
        return Result.success(id)
    }

    fun restore(snapshots: List<OperationSnapshot>) {
        require(snapshots.size <= MAX_VISIBLE_HISTORY) { "Operacijų istorijos riba viršyta" }
        _operations.update { current ->
            (snapshots + current.filterNot { existing -> snapshots.any { it.id == existing.id } })
                .distinctBy(OperationSnapshot::id)
                .take(MAX_VISIBLE_HISTORY)
        }
    }

    fun pause(id: String) {
        pauseSignals[id]?.value = true
    }

    fun resume(id: String) {
        pauseSignals[id]?.value = false
    }

    internal fun cancelPendingOperations() {
        _operations.value.filter { it.status == OperationStatus.QUEUED }.forEach { cancel(it.id) }
        runningJobs.values.forEach { it.cancel() }
        _operations.value.filter { it.status == OperationStatus.RUNNING || it.status == OperationStatus.PAUSED }
            .forEach { cancel(it.id) }
    }

    fun cancel(id: String) {
        val job = runningJobs[id]
        if (job != null) {
            job.cancel()
        } else {
            if (_operations.value.none { it.id == id && it.status in setOf(OperationStatus.RUNNING, OperationStatus.PAUSED, OperationStatus.QUEUED) }) return
            cancelledBeforeStart.add(id)
            runningJobs[id]?.let { cancelledBeforeStart.remove(id); it.cancel(); return }
            update(id) {
                if (status in setOf(OperationStatus.RUNNING, OperationStatus.PAUSED, OperationStatus.QUEUED))
                    copy(status = OperationStatus.CANCELLED, finishedAtMillis = System.currentTimeMillis()) else this
            }
        }
    }

    fun dismissFinished() {
        _operations.update { snapshots ->
            snapshots.filter { it.status == OperationStatus.RUNNING || it.status == OperationStatus.PAUSED || it.status == OperationStatus.QUEUED }
        }
    }

    private fun update(id: String, transform: OperationSnapshot.() -> OperationSnapshot) {
        _operations.update { snapshots -> snapshots.map { if (it.id == id) it.transform() else it } }
    }

    private fun notifyResult(id: String) {
        _operations.value.firstOrNull { it.id == id }?.let { result ->
            _resultNotifications.update { (it.filterNot { old -> old.id == id } + result).takeLast(MAX_VISIBLE_HISTORY) }
        }
    }

    fun dismissResult(id: String) { _resultNotifications.update { it.filterNot { result -> result.id == id } } }
}
