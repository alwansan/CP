private var assertions = 0
private var cases = 0
private fun verify(ok: Boolean, label: String) { assertions++; check(ok) { label } }
private fun case(name: String, body: () -> Unit) { body(); cases++; println("PASS $name") }
private fun <T> value(x: T) = Field.Value(x)
private val rawRow = RawRow(7, 0, 3, "raw")
private val legacy = LegacyFields(7, 1, 2, 3, 4, false)
private val row = DisplayRow(Content("title", "S", "E", "date", "thumb"), legacy)
private fun source(rows: Field<List<RawRow>>, counter: Field<String> = Field.Missing): Source =
    Source.Observed(value(RawDto(rows, counter)))
private fun mapped(rows: Field<List<DisplayRow>>, counter: Field<String> = Field.Missing): Field<MappedDto> =
    value(MappedDto(rows, counter))

fun main() {
    val emptyRaw = value(emptyList<RawRow>())
    val emptyMapped = value(emptyList<DisplayRow>())
    val oneRaw = value(listOf(rawRow))
    val oneMapped = value(listOf(row))
    case("source_provenance_matrix") {
        val sources = listOf(Source.Unavailable, Source.Unknown, Source.Observed(Field.Missing),
            Source.Observed(Field.NullValue), source(Field.Missing), source(Field.NullValue))
        val outputs = listOf(Field.Missing, Field.NullValue, mapped(Field.Missing), mapped(Field.NullValue),
            mapped(emptyMapped, value("")), mapped(oneMapped, value("9")))
        for (s in sources) for (m in outputs) {
            val a = admit(s, m)
            verify(a.source == s, "source provenance")
            verify(a.mapped == m, "mapped provenance")
            verify(a.state == if (s == Source.Unavailable) DisplayState.UNAVAILABLE else DisplayState.UNKNOWN, "unknown not empty")
            verify(a.displayRows.isEmpty(), "unproven rows not exposed")
            verify(a.counterText == CounterText.UNPROVEN, "no inferred counter")
            verify(a.identity == Identity.UNPROVEN, "no identity")
        }
    }
    case("known_shape_matrix") {
        val sources = listOf(emptyRaw, oneRaw, value(listOf(rawRow, rawRow)))
        val outputs = listOf(emptyMapped, oneMapped, value(listOf(row, row)))
        for ((i,s) in sources.withIndex()) for ((j,m) in outputs.withIndex()) {
            val a = admit(source(s), mapped(m))
            val expected = if (i != j) DisplayState.INCONSISTENT else if (i == 0) DisplayState.OBSERVED_EMPTY else DisplayState.OBSERVED_ROWS
            verify(a.state == expected, "shape admission")
            verify(a.displayRows == if (expected == DisplayState.OBSERVED_ROWS) m.value else emptyList(), "display only admitted rows")
            verify(a.identity == Identity.UNPROVEN, "shape cannot prove identity")
        }
        for (s in sources) for (m in listOf(Field.Missing, Field.NullValue, mapped(Field.Missing), mapped(Field.NullValue))) {
            val a = admit(source(s), m)
            verify(a.state == DisplayState.UNKNOWN, "missing output not empty")
            verify(a.displayRows.isEmpty(), "no fallback invented")
        }
    }
    case("lossy_defaults_distinguished") {
        val after = mapped(emptyMapped, value(""))
        val unknown = admit(Source.Observed(Field.NullValue), after)
        val absent = admit(source(Field.NullValue, Field.NullValue), after)
        val known = admit(source(emptyRaw, value("")), after)
        verify(unknown.mapped == known.mapped && absent.mapped == known.mapped, "same output")
        verify(unknown.source != known.source && absent.source != known.source, "different provenance")
        verify(known.state == DisplayState.OBSERVED_EMPTY, "explicit observed empty")
        verify(unknown.state == DisplayState.UNKNOWN && absent.state == DisplayState.UNKNOWN, "null not empty")
        verify(known.counterText == CounterText.PRESERVED && absent.counterText == CounterText.UNPROVEN, "empty text != missing text")
    }
    case("raw_counter_matrix") {
        val fields: List<Field<String>> = listOf(Field.Missing, Field.NullValue, value(""), value("0"), value("42"),
            value(" 42 "), value("-1"), value("not-a-number"), value("999999999999999999999999"), value("\u0661\u0662"))
        for (r in fields) for (m in fields) {
            val a = admit(source(emptyRaw, r), mapped(emptyMapped, m))
            val expected = if (r !is Field.Value || m !is Field.Value) CounterText.UNPROVEN else if (r.value == m.value) CounterText.PRESERVED else CounterText.DIFFERENT
            verify(a.source == source(emptyRaw, r) && a.mapped == mapped(emptyMapped, m), "verbatim fields")
            verify(a.counterText == expected, "text comparison only")
            verify(a.state == DisplayState.OBSERVED_EMPTY, "counter cannot change rows state")
            verify(a.identity == Identity.UNPROVEN, "counter cannot establish identity")
        }
    }
    case("duplicate_rows_not_identity") {
        val a = admit(source(value(listOf(rawRow, rawRow, rawRow.copy(root=7)))), mapped(value(listOf(row, row, row))))
        verify(a.state == DisplayState.OBSERVED_ROWS, "observed")
        verify(a.displayRows == listOf(row, row, row), "duplicates retained")
        verify(a.identity == Identity.UNPROVEN, "no key from media fields")
        verify(compareDisplay(row, row).identity == Identity.UNPROVEN, "equal content not identity")
    }
    case("content_changes_independent_of_legacy") {
        val c = row.content
        for (changed in listOf(c.copy(title="different"), c.copy(season="other"), c.copy(episode="other"),
            c.copy(date="other"), c.copy(thumbnail="other"), c.copy(title=null), c.copy(title=""))) {
            val r = row.copy(content=changed)
            for ((l,h) in listOf(row to r, r to row)) {
                val d = compareDisplay(l,h)
                verify(d.displayChanged, "display revision")
                verify(d.legacyFieldsEqual, "legacy witness equal")
                verify(d.identity == Identity.UNPROVEN, "no same item claim")
            }
        }
        for (changed in listOf(legacy.copy(nb=8), legacy.copy(status=2), legacy.copy(task=3), legacy.copy(time=4), legacy.copy(size=5), legacy.copy(downloading=true))) {
            val d = compareDisplay(row, row.copy(legacy=changed))
            verify(!d.displayChanged && !d.legacyFieldsEqual, "legacy-only change")
            verify(d.identity == Identity.UNPROVEN, "no different item claim")
        }
        val both = compareDisplay(row, row.copy(content=c.copy(title="new"), legacy=legacy.copy(nb=8)))
        verify(both.displayChanged && !both.legacyFieldsEqual, "both change")
        val same = compareDisplay(row, row.copy())
        verify(!same.displayChanged && same.legacyFieldsEqual && same.identity == Identity.UNPROVEN, "same fields not identity")
    }
    case("no_stale_or_cross_observation_fallback") {
        val first = admit(source(oneRaw), mapped(oneMapped))
        val second = admit(Source.Unavailable, mapped(oneMapped))
        val third = admit(source(emptyRaw), mapped(emptyMapped))
        verify(first.displayRows == listOf(row), "first")
        verify(second.state == DisplayState.UNAVAILABLE && second.displayRows.isEmpty(), "no stale fallback")
        verify(third.state == DisplayState.OBSERVED_EMPTY && third.displayRows.isEmpty(), "explicit empty")
        verify(first.displayRows == listOf(row), "prior immutable observation")
    }
    case("snapshot_isolation") {
        val raw = mutableListOf(rawRow); val out = mutableListOf(row)
        val a = admit(source(value(raw)), mapped(value(out)))
        raw.clear(); out.clear()
        verify(a.source == source(oneRaw), "raw snapshot copied")
        verify(a.mapped == mapped(oneMapped) && a.displayRows == listOf(row), "mapped snapshot copied")
        val lists = listOf(((a.source as Source.Observed).dto as Field.Value).value.rows, (a.mapped as Field.Value).value.rows)
        for (f in lists) verify(runCatching { ((f as Field.Value).value as MutableList<*>).clear() }.isFailure, "unmodifiable evidence")
        verify(runCatching { (a.displayRows as MutableList<DisplayRow>).clear() }.isFailure, "unmodifiable display")
        verify(a.displayRows == listOf(row), "unchanged")
    }
    println("CP_NOTIFICATION_DTO_ADMISSION_JVM_PASS cases=$cases assertions=$assertions runtime=JVM source=synthetic actions=none")
}
