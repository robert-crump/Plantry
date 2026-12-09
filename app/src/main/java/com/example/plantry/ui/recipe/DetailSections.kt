package com.example.plantry.ui.recipe

import androidx.annotation.StringRes
import com.example.plantry.R

/** The sections of the recipe page, in order; each has a tab in the sticky row. */
enum class DetailSection(@StringRes val tab: Int) {
    INGREDIENTS(R.string.recipe_section_lines),
    STEPS(R.string.recipe_section_steps),
    NUTRITION(R.string.recipe_tab_nutrition),
    NOTES(R.string.recipe_section_notes),
    INFO(R.string.recipe_section_info),
}

/** Where [section]'s heading sits in the lazy list. */
data class SectionAnchor(val section: DetailSection, val itemIndex: Int)

/**
 * The tab to highlight while scrolling. [visibleTops] maps the index of each visible list item to its
 * top edge, [stickyBottom] is the bottom edge of the tab row. A section is active once its heading
 * has reached the tab row (or scrolled above); the last such section wins. Once the list [atBottom],
 * the last section whose heading is on screen wins instead, so short final sections can become
 * active although they never reach the top. [anchors] are in page order and not empty.
 */
internal fun activeSection(
    anchors: List<SectionAnchor>,
    firstVisibleIndex: Int,
    lastVisibleIndex: Int,
    visibleTops: Map<Int, Int>,
    stickyBottom: Int,
    atBottom: Boolean,
): DetailSection {
    if (atBottom) return (anchors.lastOrNull { it.itemIndex <= lastVisibleIndex } ?: anchors.first()).section
    val passed = anchors.lastOrNull { anchor ->
        visibleTops[anchor.itemIndex]?.let { it <= stickyBottom } ?: (anchor.itemIndex < firstVisibleIndex)
    }
    return (passed ?: anchors.first()).section
}
