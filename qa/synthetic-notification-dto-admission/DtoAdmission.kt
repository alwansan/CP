// Synthetic display-only contract. No application classes or I/O.
import java.util.Collections

sealed interface Field<out T> {
    object Missing : Field<Nothing>
    object NullValue : Field<Nothing>
    data class Value<T>(val value: T) : Field<T>
}

data class RawRow(val mediaNumber: Long?, val root: Long?, val listId: Long?, val title: String?)
data class RawDto(val rows: Field<List<RawRow>>, val counter: Field<String>)
data class Content(val title: String?, val season: String?, val episode: String?, val date: String?, val thumbnail: String?)
// A supplied synthetic witness for the six fields compared in audit 267; not original equals.
data class LegacyFields(val nb: Long, val status: Int, val task: Long, val time: Long, val size: Long, val downloading: Boolean)
data class DisplayRow(val content: Content, val legacy: LegacyFields)
data class MappedDto(val rows: Field<List<DisplayRow>>, val counter: Field<String>)
sealed interface Source {
    object Unavailable : Source
    object Unknown : Source
    data class Observed(val dto: Field<RawDto>) : Source
}
enum class DisplayState { UNAVAILABLE, UNKNOWN, INCONSISTENT, OBSERVED_EMPTY, OBSERVED_ROWS }
enum class CounterText { UNPROVEN, PRESERVED, DIFFERENT }
enum class Identity { UNPROVEN }
data class Admission(val source: Source, val mapped: Field<MappedDto>, val state: DisplayState,
    val displayRows: List<DisplayRow>, val counterText: CounterText, val identity: Identity = Identity.UNPROVEN)
data class PairComparison(val displayChanged: Boolean, val legacyFieldsEqual: Boolean,
    val identity: Identity = Identity.UNPROVEN)

private fun <T> Field<T>.present(): T? = (this as? Field.Value)?.value
private fun <T> freeze(rows: List<T>): List<T> = Collections.unmodifiableList(ArrayList(rows))
private fun <T> Field<List<T>>.freezeRows(): Field<List<T>> = when (this) {
    Field.Missing -> Field.Missing
    Field.NullValue -> Field.NullValue
    is Field.Value -> Field.Value(freeze(value))
}
private fun freezeSource(source: Source): Source = when (source) {
    Source.Unavailable -> source
    Source.Unknown -> source
    is Source.Observed -> Source.Observed(when (val dto = source.dto) {
        Field.Missing -> Field.Missing
        Field.NullValue -> Field.NullValue
        is Field.Value -> Field.Value(dto.value.copy(rows = dto.value.rows.freezeRows()))
    })
}
private fun freezeMapped(mapped: Field<MappedDto>): Field<MappedDto> = when (mapped) {
    Field.Missing -> Field.Missing
    Field.NullValue -> Field.NullValue
    is Field.Value -> Field.Value(mapped.value.copy(rows = mapped.value.rows.freezeRows()))
}

fun admit(source: Source, mapped: Field<MappedDto>): Admission {
    val before = freezeSource(source)
    val after = freezeMapped(mapped)
    val raw = (before as? Source.Observed)?.dto?.present()
    val converted = after.present()
    val rawRows = raw?.rows?.present()
    val mappedRows = converted?.rows?.present()
    val state = when {
        before == Source.Unavailable -> DisplayState.UNAVAILABLE
        rawRows == null || mappedRows == null -> DisplayState.UNKNOWN
        rawRows.size != mappedRows.size -> DisplayState.INCONSISTENT
        rawRows.isEmpty() -> DisplayState.OBSERVED_EMPTY
        else -> DisplayState.OBSERVED_ROWS
    }
    val rawText = raw?.counter?.present()
    val mappedText = converted?.counter?.present()
    val counter = when {
        rawText == null || mappedText == null -> CounterText.UNPROVEN
        rawText == mappedText -> CounterText.PRESERVED
        else -> CounterText.DIFFERENT
    }
    // Empty means this supplied observation, never the entire inbox. No numeric interpretation.
    // Size agreement is shape-only, not a proof of mapping or positional identity.
    return Admission(before, after, state,
        if (state == DisplayState.OBSERVED_ROWS) requireNotNull(mappedRows) else emptyList(), counter)
}

// Caller supplies a pair for content comparison, not proof these are the same notification.
fun compareDisplay(left: DisplayRow, right: DisplayRow): PairComparison =
    PairComparison(left.content != right.content, left.legacy == right.legacy)
