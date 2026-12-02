package com.cinemana.compose.engine

import android.app.Service
import android.content.Intent
import android.os.IBinder

/**
 * خدمة المالك في عملية `:engine` المنفصلة.
 *
 * هنا — وليس في الواجهة — يجب أن تعمل كل العمليات الثقيلة:
 * قراءة Room، تحميل، تحويل، FFmpeg، شبكة، مسح، استرداد.
 * الواجهة لا تتصل بها synchronously ولا تستلم أي مقبض محرك أو مسار أو رابط.
 *
 * التطبيق المستقل يبدأ بلا محرك حقيقي؛ الربط بالمالك الأصلي يتم عبر
 * عقد [com.cinemana.compose.core.OwnerGateway] بلا نقل المحرك إلى الواجهة.
 */
class EngineOwnerService : Service() {

    // في وضع "الواجهة الجديدة فقط" نُبقي الخدمة خاملة وخفيفة عمداً.
    // لا قراءة DB ولا إطلاق أي عمل على الخيط الرئيسي هنا.
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        // لا عمل ثقيل على الخيط الرئيسي للخدمة.
    }
}
