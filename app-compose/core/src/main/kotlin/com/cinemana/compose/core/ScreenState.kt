package com.cinemana.compose.core

/**
 * حالة شاشة خفيفة ثابتة + مخفّض صريح.
 *
 * لا حالة قابلة للتعديل داخل الواجهة، لا اشتقاق ثقيل في الرسم،
 * وأي رد قديم (جيل أقدم أو تسلسل أقل) يُرفض ولا يغيّر الحالة.
 */

data class ScreenState(
    val tab: Tab = Tab.HOME,
    val load: LoadState = LoadState.Idle,
    val rows: List<MediaCard> = emptyList(),
    val page: Int = 0,
    val total: Int = 0,
    val generation: Long = 0,
    val lastSerial: Long = 0,
    val stale: Boolean = false,
    val searchQuery: String = "",
    val selectedKeys: Set<String> = emptySet(),
    val scrollAnchorKey: String? = null,
) {
    val canLoadMore: Boolean get() = rows.size < total
}

sealed interface ScreenEvent {
    data class TabSelected(val tab: Tab) : ScreenEvent
    data class RequestStarted(val serial: Long) : ScreenEvent

    data class PageArrived(
        val generation: Long,
        val serial: Long,
        val page: OwnerPage,
        val replace: Boolean,
    ) : ScreenEvent

    data class RequestRejected(val serial: Long, val reason: RejectReason) : ScreenEvent
    data class RequestTimedOut(val serial: Long) : ScreenEvent
    data object Disconnected : ScreenEvent
    data class GenerationChanged(val generation: Long) : ScreenEvent
    data class SearchQueryChanged(val query: String) : ScreenEvent
    data class SelectionToggled(val key: String) : ScreenEvent
    data class ScrollAnchorChanged(val key: String?) : ScreenEvent
    data class StaleMarked(val stale: Boolean) : ScreenEvent
}

/**
 * مخفّض نقي بلا آثار جانبية.
 *
 * حماية من الردود القديمة:
 * - جيل أقدم من الجيل الحالي يُتجاهل.
 * - تسلسل أقل من آخر مقبول يُتجاهل.
 */
fun reduce(state: ScreenState, event: ScreenEvent): ScreenState = when (event) {
    is ScreenEvent.TabSelected -> state.copy(tab = event.tab, scrollAnchorKey = null)

    is ScreenEvent.RequestStarted ->
        if (event.serial <= state.lastSerial && state.lastSerial != 0L) state
        else state.copy(load = LoadState.Loading)

    is ScreenEvent.PageArrived -> {
        if (event.generation != state.generation && state.generation != 0L) state
        else if (event.serial <= state.lastSerial) state
        else {
            val p = event.page
            val newRows = if (event.replace) p.rows else mergeByKey(state.rows, p.rows)
            state.copy(
                load = when {
                    p.freshness == Freshness.STALE || p.observation == Observation.STALE ->
                        LoadState.Stale(newRows.size, p.page)
                    p.observation != Observation.OBSERVED && p.rows.isEmpty() && p.total == 0 ->
                        LoadState.Ready(0, p.page)
                    else -> LoadState.Ready(newRows.size, p.page)
                },
                rows = newRows,
                page = p.page,
                total = p.total,
                generation = p.generation,
                lastSerial = p.serial,
                stale = p.freshness != Freshness.FRESH,
            )
        }
    }

    is ScreenEvent.RequestRejected -> state.copy(load = LoadState.Stale(state.rows.size, state.page), stale = true)
    is ScreenEvent.RequestTimedOut -> state.copy(load = LoadState.Stale(state.rows.size, state.page), stale = true)
    ScreenEvent.Disconnected -> state.copy(load = LoadState.Stale(state.rows.size, state.page), stale = true)
    is ScreenEvent.GenerationChanged -> state.copy(generation = event.generation, lastSerial = 0)
    is ScreenEvent.SearchQueryChanged -> state.copy(searchQuery = event.query)
    is ScreenEvent.SelectionToggled ->
        state.copy(selectedKeys = if (event.key in state.selectedKeys) state.selectedKeys - event.key else state.selectedKeys + event.key)
    is ScreenEvent.ScrollAnchorChanged -> state.copy(scrollAnchorKey = event.key)
    is ScreenEvent.StaleMarked -> state.copy(stale = event.stale)
}

/** دمج ثابت بالمفتاح مع حفظ الترتيب؛ لا نكرر عنصراً. */
fun mergeByKey(existing: List<MediaCard>, incoming: List<MediaCard>): List<MediaCard> {
    if (incoming.isEmpty()) return existing
    val byKey = LinkedHashMap<String, MediaCard>(existing.size + incoming.size)
    for (c in existing) byKey[c.displayKey] = c
    for (c in incoming) byKey[c.displayKey] = c // الأحدث يستبدل نفس المفتاح
    return byKey.values.toList()
}
