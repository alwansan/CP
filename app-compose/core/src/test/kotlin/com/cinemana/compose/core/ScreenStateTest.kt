package com.cinemana.compose.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ScreenStateTest {

    private fun card(key: String, title: String = key) = MediaCard(displayKey = key, title = title)

    private fun page(
        generation: Long = 1,
        serial: Long = 1,
        page: Int = 1,
        total: Int = 1,
        rows: List<MediaCard> = listOf(card("a")),
        observation: Observation = Observation.OBSERVED,
        freshness: Freshness = Freshness.FRESH,
    ) = OwnerPage(generation, serial, page, total, rows, observation, freshness)

    @Test
    fun `five RTL tabs in order with search centered`() {
        val tabs = Tab.rtlOrder
        assertEquals(listOf(Tab.HOME, Tab.CATEGORIES, Tab.SEARCH, Tab.DOWNLOADS, Tab.ACCOUNT), tabs)
        assertEquals(2, tabs.indexOf(Tab.SEARCH)) // وسطاً
    }

    @Test
    fun `nine routes exposed`() {
        assertEquals(9, Route.entries.size)
    }

    @Test
    fun `page size bounded`() {
        assertEquals(24, OwnerRequest.PAGE_SIZE)
        assertTrue(OwnerRequest.PAGE_SIZE <= OwnerRequest.MAX_PAGE_SIZE)
    }

    @Test
    fun `old generation is ignored`() {
        val s0 = ScreenState(generation = 5, lastSerial = 3)
        val s1 = reduce(s0, ScreenEvent.PageArrived(generation = 4, serial = 99, page = page(generation = 4, serial = 99), replace = true))
        assertEquals(s0, s1)
    }

    @Test
    fun `old serial is ignored`() {
        val s0 = ScreenState(generation = 1, lastSerial = 10, rows = listOf(card("a")), total = 1, page = 1)
        val s1 = reduce(s0, ScreenEvent.PageArrived(1, serial = 10, page = page(serial = 10, rows = listOf(card("b"))), replace = true))
        assertEquals(s0, s1)
    }

    @Test
    fun `unknown observation does not become success rows`() {
        val s0 = ScreenState(generation = 1)
        val p = page(observation = Observation.UNAVAILABLE, rows = emptyList(), total = 0)
        val s1 = reduce(s0, ScreenEvent.PageArrived(1, 1, p, replace = true))
        assertTrue(s1.load is LoadState.Ready)
        assertEquals(0, (s1.load as LoadState.Ready).total)
        assertTrue(s1.rows.isEmpty())
    }

    @Test
    fun `conflict is not rendered as observed`() {
        assertFalse(Observation.CONFLICT.isActionable)
        assertFalse(Observation.NO_TRANSPORT_ROW.isActionable)
        assertFalse(Observation.UNKNOWN.isActionable)
        assertTrue(Observation.OBSERVED.isActionable)
    }

    @Test
    fun `merge by key keeps order and replaces`() {
        val merged = mergeByKey(
            listOf(card("a", "old"), card("b")),
            listOf(card("a", "new"), card("c")),
        )
        assertEquals(listOf("a", "b", "c"), merged.map { it.displayKey })
        assertEquals("new", merged.first { it.displayKey == "a" }.title)
    }

    @Test
    fun `append page merges and grows`() {
        val s0 = ScreenState(generation = 1, lastSerial = 1, rows = listOf(card("a")), total = 3, page = 1, load = LoadState.Ready(1, 1))
        val p = page(serial = 2, page = 2, total = 3, rows = listOf(card("b"), card("c")))
        val s1 = reduce(s0, ScreenEvent.PageArrived(1, 2, p, replace = false))
        assertEquals(3, s1.rows.size)
        assertEquals(3, s1.total)
        assertFalse(s1.canLoadMore)
    }

    @Test
    fun `stale marks keep data visible`() {
        val s0 = ScreenState(generation = 1, lastSerial = 1, rows = listOf(card("a")), total = 1, page = 1)
        val s1 = reduce(s0, ScreenEvent.RequestTimedOut(serial = 2))
        assertTrue(s1.stale)
        assertEquals(1, s1.rows.size) // لا نمسح البيانات عند الفشل
        assertTrue(s1.load is LoadState.Stale)
    }

    @Test
    fun `engine status unknown is not applied`() {
        assertTrue(EngineStatus.UNKNOWN != EngineStatus.APPLIED)
    }
}
