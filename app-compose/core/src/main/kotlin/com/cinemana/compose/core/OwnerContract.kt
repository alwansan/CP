package com.cinemana.compose.core

/**
 * عقد فصل الثقل عن الواجهة.
 *
 * المبدأ الصارم للواجهة الجديدة:
 * - العمليات الثقيلة (تحميل، تحويل، Room، FFmpeg، شبكة، مسح، استرداد) لا تعمل في عملية/خيط الواجهة أبداً.
 * - الواجهة لا تلمس المحرك ولا DB ولا الملفات ولا الشبكة مباشرة.
 * - التواصل غير متزامن برسائل محدودة بحجم، قراءة فقط، مع جيل (generation) وتسلسل (serial).
 * - لا إعادة تشغيل أوامر عند إعادة إنشاء الواجهة؛ القراءة تُستأنف بطلب جديد صريح.
 */

/** طلب قراءة محدود من الواجهة إلى المالك. */
sealed interface OwnerRequest {
    /** معرف الجلسة الصادرة من المالك؛ لا يحمل صلاحية. */
    val generation: Long

    /** تسلسل رتيب لكل جلسة. */
    val serial: Long

    data class Attach(
        override val generation: Long = 0,
        override val serial: Long = 0,
    ) : OwnerRequest

    data class ReadPage(
        override val generation: Long,
        override val serial: Long,
        val target: PageTarget,
        val pageSize: Int = PAGE_SIZE,
    ) : OwnerRequest

    data class Detach(
        override val generation: Long,
        override val serial: Long,
    ) : OwnerRequest

    companion object {
        /** حجم صفحة ثابت محدود. */
        const val PAGE_SIZE: Int = 24
        /** أقصى حجم صفحة يقبله المالك. */
        const val MAX_PAGE_SIZE: Int = 64
        /** مهلة الطلب بالمللي ثانية. */
        const val TIMEOUT_MS: Long = 12_000
    }
}

/** هدف الصفحة. */
enum class PageTarget { FIRST, NEXT, REFRESH }

/** صفحة محدودة من المالك. */
data class OwnerPage(
    val generation: Long,
    val serial: Long,
    val page: Int,
    val total: Int,
    val rows: List<MediaCard>,
    val observation: Observation,
    val freshness: Freshness,
) {
    init {
        require(rows.size <= OwnerRequest.MAX_PAGE_SIZE) { "page too large" }
        require(page >= 1) { "page must be 1-based" }
        require(total >= 0) { "negative total" }
    }
}

/** نتيجة طلب المالك. */
sealed interface OwnerResult {
    data class Page(val value: OwnerPage) : OwnerResult
    /** رفض صحيح (جيل قديم، طلب مكرر، مشغول...). */
    data class Rejected(val reason: RejectReason) : OwnerResult
    data class Timeout(val afterMs: Long) : OwnerResult
    data object Disconnected : OwnerResult
}

enum class RejectReason {
    STALE_GENERATION,
    DUPLICATE_SERIAL,
    BUSY,
    CHANGED,
    UNKNOWN,
}

/**
 * منفذ المالك المنفصل عن الواجهة.
 * التنفيذ الفعلي يعيش في عملية/خدمة منفصلة وينفّذ على خيط عامل خلفي، لا على خيط UI.
 */
interface OwnerGateway {
    /** ربط جلسة جديدة؛ يُرجع جيلاً جديداً. */
    suspend fun attach(): OwnerResult

    /** قراءة صفحة محدودة. أي انتظار يحدث خارج خيط الواجهة. */
    suspend fun readPage(request: OwnerRequest.ReadPage): OwnerResult

    /** فصل الجلسة؛ يُبطل الطلبات الجارية. */
    suspend fun detach(generation: Long): OwnerResult
}

/**
 * منفذ الأوامر (كتابة/تشغيل) منفصل عن القراءة وعن الواجهة.
 * الواجهة لا تنفّذ أي أمر ثقيل؛ ترسل نية بسيطة وتنتظر إقراراً دائماً.
 */
interface EngineCommandGateway {
    suspend fun send(command: EngineCommand): EngineReceipt
}

sealed interface EngineCommand {
    data class Pause(val displayKey: String) : EngineCommand
    data class Resume(val displayKey: String) : EngineCommand
    data class Cancel(val displayKey: String) : EngineCommand
    data class Retry(val displayKey: String) : EngineCommand
    data class Open(val displayKey: String) : EngineCommand
}

/** إقرار دائم من المحرك؛ UNKNOWN لا يُعامل كنجاح. */
data class EngineReceipt(
    val commandId: String,
    val status: EngineStatus,
    val messageAr: String? = null,
)

enum class EngineStatus { ACKNOWLEDGED, APPLIED, REJECTED, UNKNOWN }
