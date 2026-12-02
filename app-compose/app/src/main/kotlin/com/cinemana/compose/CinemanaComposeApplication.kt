package com.cinemana.compose

import android.app.Application

/**
 * تطبيق خفيف جداً.
 *
 * لا تهيئة محرك، لا Room، لا شبكة، لا FFmpeg، لا فحص مجلدات، لا إشعارات على الخيط الرئيسي.
 * كل العمليات الثقيلة في عملية `:engine` المنفصلة، والواجهة لا تنتظر شيئاً synchronously.
 */
class CinemanaComposeApplication : Application() {
    // لا عمل ثقيل في onCreate عمداً.
}
