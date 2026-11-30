package com.alwansan.cinemana.appearancehost

internal data class PresetLabel(val text: String, val selected: Boolean)

// Exact marker from the original ThemeStudio142.presetRow source.
// Default is localized by the original owner, never translated here.
internal fun presetLabels(original: List<String>): List<PresetLabel> {
    val marker = "   ✓"
    require(original.size == 3)
    val labels = original.map { text ->
        val selected = text.endsWith(marker)
        val base = if (selected) text.removeSuffix(marker) else text
        require(base.isNotBlank() && base == base.trim() && base.length <= 80)
        require(base.none { it == '✓' || it == '\n' || it == '\r' })
        PresetLabel(text, selected) to base
    }
    require(labels.count { it.first.selected } == 1)
    require(labels[1].second == "Dark" && labels[2].second == "OLED")
    require(labels.map { it.second }.toSet().size == 3)
    return labels.map { it.first }
}
