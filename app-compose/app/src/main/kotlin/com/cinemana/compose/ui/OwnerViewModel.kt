package com.cinemana.compose.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cinemana.compose.core.Freshness
import com.cinemana.compose.core.LoadState
import com.cinemana.compose.core.Observation
import com.cinemana.compose.core.OwnerGateway
import com.cinemana.compose.core.OwnerPage
import com.cinemana.compose.core.OwnerRequest
import com.cinemana.compose.core.OwnerResult
import com.cinemana.compose.core.PageTarget
import com.cinemana.compose.core.ScreenEvent
import com.cinemana.compose.core.ScreenState
import com.cinemana.compose.core.Tab
import com.cinemana.compose.core.reduce
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

/**
 * مصدر مالك فارغ خفيف للوضع المستقل.
 * لا يلمس المحرك؛ يُرجع صفحة محدودة فارغة بصدق. يُستبدل بتنفيذ IPC منفصل لاحقاً.
 */
class EmptyOwnerGateway : OwnerGateway {
    override suspend fun attach(): OwnerResult = withContext(Dispatchers.Default) {
        OwnerResult.Page(
            OwnerPage(generation = 1, serial = 0, page = 1, total = 0, rows = emptyList(), observation = Observation.OBSERVED, freshness = Freshness.FRESH),
        )
    }

    override suspend fun readPage(request: OwnerRequest.ReadPage): OwnerResult = withContext(Dispatchers.Default) {
        OwnerResult.Page(
            OwnerPage(
                generation = request.generation,
                serial = request.serial,
                page = 1,
                total = 0,
                rows = emptyList(),
                observation = Observation.OBSERVED,
                freshness = Freshness.FRESH,
            ),
        )
    }

    override suspend fun detach(generation: Long): OwnerResult = OwnerResult.Page(
        OwnerPage(generation = generation, serial = 0, page = 1, total = 0, rows = emptyList(), observation = Observation.OBSERVED, freshness = Freshness.FRESH),
    )
}

/**
 * ViewModel خفيف.
 *
 * - كل طلب على خيط خلفي (Dispatchers.Default/IO عبر البوابة)، لا انتظار على main.
 * - تسلسل رتيب؛ الردود القديمة تُرفض في المخفّض.
 * - طلب واحد فعّال؛ الإغلاق يلغي ولا يعيد أوامر.
 */
class OwnerViewModel(private val gateway: OwnerGateway = EmptyOwnerGateway()) : ViewModel() {

    private val _state = MutableStateFlow(ScreenState())
    val state: StateFlow<ScreenState> = _state.asStateFlow()

    private var serial: Long = 0
    private var job: Job? = null

    fun onTabSelected(tab: Tab) = dispatch(ScreenEvent.TabSelected(tab))

    fun onSearchQueryChanged(query: String) = dispatch(ScreenEvent.SearchQueryChanged(query))

    fun onSelectionToggled(key: String) = dispatch(ScreenEvent.SelectionToggled(key))

    fun onScrollAnchorChanged(key: String?) = dispatch(ScreenEvent.ScrollAnchorChanged(key))

    fun refresh() = load(PageTarget.REFRESH, replace = true)

    fun loadFirst() = load(PageTarget.FIRST, replace = true)

    fun loadMore() {
        if (!_state.value.canLoadMore) return
        load(PageTarget.NEXT, replace = false)
    }

    private fun load(target: PageTarget, replace: Boolean) {
        job?.cancel()
        job = viewModelScope.launch(Dispatchers.Default) {
            serial += 1
            val mySerial = serial
            val myGeneration = _state.value.generation
            dispatch(ScreenEvent.RequestStarted(mySerial))
            try {
                val result = withTimeout(OwnerRequest.TIMEOUT_MS) {
                    gateway.readPage(
                        OwnerRequest.ReadPage(
                            generation = myGeneration,
                            serial = mySerial,
                            target = target,
                            pageSize = OwnerRequest.PAGE_SIZE,
                        ),
                    )
                }
                when (result) {
                    is OwnerResult.Page ->
                        dispatch(ScreenEvent.PageArrived(result.value.generation, result.value.serial.let { if (it == 0L) mySerial else it }, result.value, replace))
                    is OwnerResult.Rejected -> dispatch(ScreenEvent.RequestRejected(mySerial, result.reason))
                    is OwnerResult.Timeout -> dispatch(ScreenEvent.RequestTimedOut(mySerial))
                    OwnerResult.Disconnected -> dispatch(ScreenEvent.Disconnected)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                dispatch(ScreenEvent.RequestTimedOut(mySerial))
            } catch (e: Exception) {
                dispatch(ScreenEvent.RequestTimedOut(mySerial))
            }
        }
    }

    private fun dispatch(event: ScreenEvent) {
        _state.value = reduce(_state.value, event)
    }

    override fun onCleared() {
        job?.cancel() // الإغلاق يلغي القراءة؛ لا نعيد أي أمر
    }
}
