package com.cinemana.compose.core

/**
 * نماذج خفيفة ثابتة للواجهة الجديدة.
 *
 * لا يحمل أي نموذج مقابض محرك أو معرّفات خام أو مسارات أو روابط موقعة؛
 * المعرف الوحيد [displayKey] مفتاح عرض opaque من المالك لا صلاحية عليه.
 */

/** الأقسام الخمسة في شريط التنقل RTL. */
enum class Tab(val route: String, val titleAr: String) {
    HOME("home", "الرئيسية"),
    CATEGORIES("categories", "الأقسام"),
    SEARCH("search", "البحث"),
    DOWNLOADS("downloads", "التنزيلات"),
    ACCOUNT("account", "الحساب"),
    ;

    companion object {
        /** ترتيب RTL الفعلي على الشاشة: الرئيسية، الأقسام، البحث وسطاً، التنزيلات، الحساب. */
        val rtlOrder: List<Tab> = listOf(HOME, CATEGORIES, SEARCH, DOWNLOADS, ACCOUNT)

        fun fromRoute(route: String?): Tab = entries.firstOrNull { it.route == route } ?: HOME
    }
}

/** المسارات التسعة المطابقة لمصفوفة التكافؤ. */
enum class Route(val path: String, val titleAr: String) {
    HOME("home", "الرئيسية"),
    CATEGORIES("categories", "الأقسام"),
    SEARCH("search", "البحث"),
    DETAIL("detail/{key}", "التفاصيل"),
    MULTI_DOWNLOAD("multi-download/{key}", "التنزيل المتعدد"),
    DOWNLOADS("downloads", "التنزيلات"),
    ACCOUNT("account", "الحساب"),
    SETTINGS("settings", "الإعدادات"),
    PLAYER("player/{key}", "المشغل"),
}

/** حالة تحميل عامة خفيفة. */
sealed interface LoadState {
    data object Idle : LoadState
    data object Loading : LoadState
    data class Ready(val total: Int, val page: Int) : LoadState
    data class Stale(val total: Int, val page: Int) : LoadState
    data class Error(val messageAr: String) : LoadState
}

/** عنصر قائمة معروض خفيف. بيانات نصية منقّحة فقط. */
data class MediaCard(
    val displayKey: String,
    val title: String,
    val subtitle: String? = null,
    val badgeAr: String? = null,
    val imageRef: String? = null, // مرجع صورة داخلي؛ لا رابط شبكة خام
    val observation: Observation = Observation.UNKNOWN, // لا يُرسم غير OBSERVED كنجاح
)

/** بطاقة تنزيل معروضة. */
data class DownloadCard(
    val displayKey: String,
    val title: String,
    val statusAr: String,
    val progressPercent: Int?, // null = مجهول؛ لا نختلق رقماً
    val progressLabelAr: String,
    val freshness: Freshness,
    val observation: Observation,
) {
    init {
        require(progressPercent == null || progressPercent in 0..100) { "progress out of range" }
    }
}

/** حداثة البيانات كما يرسلها المالك. */
enum class Freshness { FRESH, STALE, UNKNOWN }

/** نتيجة ملاحظة حقيقية من المالك — لا نحوّل UNKNOWN إلى فراغ أو نجاح. */
enum class Observation {
    OBSERVED,
    NO_TRANSPORT_ROW,
    CONFLICT,
    STALE,
    UNAVAILABLE,
    UNKNOWN,
    ;

    val isActionable: Boolean get() = this == OBSERVED
}
