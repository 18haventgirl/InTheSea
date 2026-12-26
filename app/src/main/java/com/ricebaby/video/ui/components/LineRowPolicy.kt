package com.ricebaby.video.ui.components

internal data class LineRows(val rows: List<List<Int>>, val hasMore: Boolean)

/**
 * 保留站点顺序及原下标。折叠时只需测到第三行的第一个元素，另加实际选中的线路。
 * 如果选中项在折叠区域，替换第二行末尾的最少项，确保当前线路始终可见。
 */
internal fun lineRows(
    count: Int,
    selected: Int,
    expanded: Boolean,
    available: Int,
    gap: Int,
    widthOf: (Int) -> Int,
): LineRows {
    val rows = mutableListOf<MutableList<Int>>()
    var used = 0
    for (index in 0 until count) {
        val width = widthOf(index)
        if (rows.isEmpty() || used + gap + width > available) {
            if (rows.size == 2 && !expanded) {
                if (selected in index until count) {
                    val last = rows.last()
                    val activeWidth = widthOf(selected)
                    while (last.isNotEmpty() && used + gap + activeWidth > available) {
                        used -= widthOf(last.removeAt(last.lastIndex)) + gap
                    }
                    last.add(selected)
                }
                return LineRows(rows, true)
            }
            rows.add(mutableListOf())
            used = 0
        }
        if (rows.last().isNotEmpty()) used += gap
        rows.last().add(index)
        used += width
    }
    return LineRows(rows, rows.size > 2)
}
