package com.cinemana.compose.engine

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Message
import android.os.Messenger
import com.cinemana.compose.core.Freshness
import com.cinemana.compose.core.MediaCard
import com.cinemana.compose.core.Observation
import com.cinemana.compose.core.OwnerGateway
import com.cinemana.compose.core.OwnerPage
import com.cinemana.compose.core.OwnerRequest
import com.cinemana.compose.core.OwnerResult
import com.cinemana.compose.core.PageTarget
import com.cinemana.compose.core.RejectReason
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/**
 * ربط [OwnerGateway] بالخدمة الحقيقية قراءة-فقط `cp.realowner.RealOwnerService`
 * في التطبيق الأصلي `com.cinemana.pro` (عملية المالك)، بنفس UID.
 *
 * هذا **الواجهة الجديدة لا تملك المحرك**: لا Room، لا مسارات، لا معرفات خام، لا أوامر كتابة.
 * التواصل Messenger غير متزامن على خيط IPC خلفي، لا انتظار main، مهلة عند الطبقة العليا،
 * رفض الجيل/التسلسل القديم، fail-closed على أي بيانات مجهولة. لا إعادة تشغيل طلب.
 *
 * يُستخدم فقط في وضع same-package (`com.cinemana.pro:nativeui`) حيث تطبيق المالك يعمل؛
 * الوضع المستقل يستخدم [com.cinemana.compose.ui.EmptyOwnerGateway].
 */
class RealOwnerServiceGateway(private val appContext: Context) : OwnerGateway {

    private companion object {
        const val OWNER_PACKAGE = "com.cinemana.pro"
        const val OWNER_PROCESS = "com.cinemana.pro"
        const val OWNER_SERVICE = "cp.realowner.RealOwnerService"
        const val OWNER_APPLICATION = "com.shabakaty.cinemana.CinemanaApplication"

        // RealOwnerService protocol (read-only subset only)
        const val ATTACH = 1
        const val READ = 2
        const val DETACH = 3
        const val ATTACHED = 4
        const val PAGE = 5
        const val REJECTED = 6

        const val MOVE_FIRST = 1
        const val MOVE_NEXT = 2
        const val MOVE_REFRESH = 3

        const val MAX_ROWS = OwnerRequest.MAX_PAGE_SIZE
    }

    private val workerThread = HandlerThread("cp-ui-ipc").apply { start() }
    private val serialCounter = AtomicLong(0)

    @Volatile private var owner: Messenger? = null
    @Volatile private var generation: Long = 0
    @Volatile private var bound: Boolean = false

    private val pending = ConcurrentHashMap<Long, (OwnerResult) -> Unit>()
    private val pendingAttach = ConcurrentHashMap<Long, (OwnerResult) -> Unit>()

    /** مرسل الرد: Handler بـcallback على workerThread واحد؛ لا مشاركة حالة مع main. */
    private val replyMessenger = Messenger(Handler(workerThread.looper, ReplyRouter()))

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            owner = Messenger(service)
            bound = true
        }
        override fun onServiceDisconnected(name: ComponentName?) {
            bound = false
            owner = null
            // انقطاع: لا نعيد أي طلب؛ نُبلغ ونُبطل المعلقين.
            drainPending(OwnerResult.Disconnected)
        }
    }

    init {
        val intent = Intent().apply { component = ComponentName(OWNER_PACKAGE, OWNER_SERVICE) }
        // ربط على خيط خلفي؛ لا ننتظر على main.
        Handler(workerThread.looper).post {
            try {
                appContext.bindService(intent, connection, Context.BIND_AUTO_CREATE)
            } catch (e: SecurityException) {
                bound = false
            }
        }
    }

    /** موجّه ردود Messenger؛ fail-closed. */
    private inner class ReplyRouter : android.os.Handler.Callback {
        override fun handleMessage(msg: Message): Boolean {
            val serial = msg.arg1.toLong()
            val data: Bundle = msg.peekData() ?: Bundle.EMPTY
            when (msg.what) {
                ATTACHED -> {
                    val g = data.getLong("generation", -1L)
                    val cont = pendingAttach.remove(serial) ?: pendingAttach.entries.firstOrNull()?.value?.also { pendingAttach.clear() }
                    if (g <= 0L) { cont?.invoke(OwnerResult.Disconnected); return true }
                    generation = g
                    cont?.invoke(
                        OwnerResult.Page(
                            OwnerPage(generation = g, serial = 0, page = 1, total = 0, rows = emptyList(), observation = Observation.OBSERVED, freshness = Freshness.FRESH),
                        ),
                    )
                }
                PAGE -> pending.remove(serial)?.invoke(parsePage(data, serial))
                REJECTED -> (pending.remove(serial) ?: pendingAttach.remove(serial))?.invoke(OwnerResult.Rejected(RejectReason.UNKNOWN))
            }
            return true
        }
    }

    override suspend fun attach(): OwnerResult = withContext(Dispatchers.Default) {
        awaitBound()
        suspendCancellableCoroutine { cont ->
            val token = serialCounter.incrementAndGet()
            pendingAttach[token] = { cont.resume(it) }
            val msg = Message.obtain(null, ATTACH, 0, 0)
            msg.replyTo = replyMessenger
            try {
                owner?.send(msg) ?: run { pendingAttach.remove(token); cont.resume(OwnerResult.Disconnected) }
            } catch (e: Exception) {
                pendingAttach.remove(token); cont.resume(OwnerResult.Disconnected)
            }
            cont.invokeOnCancellation { pendingAttach.remove(token) }
        }
    }

    override suspend fun readPage(request: OwnerRequest.ReadPage): OwnerResult = withContext(Dispatchers.Default) {
        awaitBound()
        val o = owner ?: return@withContext OwnerResult.Disconnected
        if (request.generation <= 0 || request.generation != generation) return@withContext OwnerResult.Rejected(RejectReason.STALE_GENERATION)
        if (request.pageSize < 1 || request.pageSize > MAX_ROWS) return@withContext OwnerResult.Rejected(RejectReason.UNKNOWN)
        suspendCancellableCoroutine { cont ->
            val serial = request.serial
            pending[serial] = { cont.resume(it) }
            val move = when (request.target) {
                PageTarget.FIRST -> MOVE_FIRST
                PageTarget.NEXT -> MOVE_NEXT
                PageTarget.REFRESH -> MOVE_REFRESH
            }
            val msg = Message.obtain(null, READ, serial.toInt(), move)
            msg.replyTo = replyMessenger
            msg.data = Bundle().apply { putLong("generation", request.generation) }
            try {
                o.send(msg)
            } catch (e: Exception) {
                pending.remove(serial); cont.resume(OwnerResult.Disconnected)
            }
            cont.invokeOnCancellation { pending.remove(serial) }
        }
    }

    override suspend fun detach(generation: Long): OwnerResult = withContext(Dispatchers.Default) {
        val o = owner
        if (o != null) {
            val msg = Message.obtain(null, DETACH, 0, 0)
            msg.replyTo = replyMessenger
            msg.data = Bundle().apply { putLong("generation", generation) }
            try { o.send(msg) } catch (e: Exception) { /* fail-closed */ }
        }
        this@RealOwnerServiceGateway.generation = 0
        OwnerResult.Page(OwnerPage(generation = generation, serial = 0, page = 1, total = 0, rows = emptyList(), observation = Observation.OBSERVED, freshness = Freshness.UNKNOWN))
    }

    // ---------- تحليل محدود fail-closed ----------

    private fun parsePage(data: Bundle, serial: Long): OwnerResult {
        return try {
            val g = data.getLong("generation", -1L)
            if (g <= 0) return OwnerResult.Rejected(RejectReason.UNKNOWN)
            val status = data.getString("status") // لا نحتاجه لعرض صف؛ الملاحظة per-row
            @Suppress("UNUSED_VARIABLE") val ignored = status
            val more = data.getBoolean("more", false)
            val observations = data.getStringArray("observations") ?: return OwnerResult.Rejected(RejectReason.UNKNOWN)
            val titles = data.getStringArray("titles") ?: return OwnerResult.Rejected(RejectReason.UNKNOWN)
            val keys = data.getStringArray("displayKeys") ?: return OwnerResult.Rejected(RejectReason.UNKNOWN)
            val progress = data.getLongArray("progress") ?: LongArray(titles.size) { -1L }
            val total = data.getLongArray("total") ?: LongArray(titles.size) { -1L }
            val states = data.getStringArray("states") ?: Array(titles.size) { "" }
            val n = titles.size
            if (n > MAX_ROWS) return OwnerResult.Rejected(RejectReason.UNKNOWN)
            if (observations.size != n || keys.size != n) return OwnerResult.Rejected(RejectReason.UNKNOWN)
            if (keys.toSet().size != keys.size) return OwnerResult.Rejected(RejectReason.UNKNOWN) // مفتاح مكرر → مرفوض
            val rows = ArrayList<MediaCard>(n)
            var pageObservation = Observation.OBSERVED
            for (i in 0 until n) {
                val key = keys[i]
                if (key.isBlank() || key.length > 4096) return OwnerResult.Rejected(RejectReason.UNKNOWN)
                val title = sanitizeTitle(titles[i])
                val obs = mapObservation(observations[i])
                if (obs != Observation.OBSERVED) pageObservation = Observation.UNKNOWN // لا نعرض غير-OBSERVED كنجاح
                rows.add(MediaCard(displayKey = key, title = title, subtitle = progressLabel(progress.getOrElse(i){-1L}, total.getOrElse(i){-1L}), badgeAr = mapState(states.getOrElse(i){""}), observation = obs))
            }
            OwnerResult.Page(
                OwnerPage(
                    generation = g,
                    serial = serial,
                    page = 1,
                    total = if (more) rows.size + 1 else rows.size,
                    rows = rows,
                    observation = if (n == 0) Observation.OBSERVED else pageObservation,
                    freshness = Freshness.FRESH,
                ),
            )
        } catch (e: Exception) {
            OwnerResult.Rejected(RejectReason.UNKNOWN) // fail-closed
        }
    }

    private fun mapObservation(name: String?): Observation = when (name) {
        "OBSERVED" -> Observation.OBSERVED
        "NO_TRANSPORT_ROW" -> Observation.NO_TRANSPORT_ROW
        "CONFLICT" -> Observation.CONFLICT
        "STALE" -> Observation.STALE
        "UNAVAILABLE" -> Observation.UNAVAILABLE
        else -> Observation.UNKNOWN
    }

    private fun mapState(name: String): String? = when (name) {
        "" -> null
        "PROGRESS" -> "قيد التحميل"
        "COMPLETED" -> "اكتمل النقل (جاهزية الملف غير متحققة)"
        "PAUSED" -> "موقوف"
        else -> null // لا نختلق حالة
    }

    private fun progressLabel(progress: Long, total: Long): String? = when {
        total > 0 && progress in 0..total -> "${(progress * 100 / total)}%"
        total > 0 -> "مجهول"
        else -> null
    }

    /** نص منقّح: بلا تحكم/فواصل/سطور، محدود 160 وحدة. */
    private fun sanitizeTitle(raw: String?): String {
        if (raw == null) return ""
        val sb = StringBuilder(raw.length.coerceAtMost(160))
        var i = 0
        while (i < raw.length && sb.length < 160) {
            val c = raw[i]
            val ok = !(c == '\n' || c == '\r' || c == '\t' || c.code == 0 || Character.isISOControl(c) || Character.getType(c) == Character.FORMAT.toInt())
            if (ok) sb.append(c)
            i++
        }
        return sb.toString()
    }

    private suspend fun awaitBound() {
        // انتظار محدود بسيط خارج main؛ لا انتظار synchronous.
        var tries = 0
        while (!bound && tries < 50) {
            kotlinx.coroutines.delay(20)
            tries++
        }
    }

    private fun drainPending(result: OwnerResult) {
        pending.values.forEach { it(result) }; pending.clear()
        pendingAttach.values.forEach { it(result) }; pendingAttach.clear()
    }
}
