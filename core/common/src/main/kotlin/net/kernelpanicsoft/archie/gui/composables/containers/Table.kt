package net.kernelpanicsoft.archie.gui.composables.containers

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import net.kernelpanicsoft.archie.gui.composables.basic.Text
import net.kernelpanicsoft.archie.gui.layout.Alignment
import net.kernelpanicsoft.archie.gui.layout.Layout
import net.kernelpanicsoft.archie.gui.layout.LayoutDirection
import net.kernelpanicsoft.archie.gui.layout.MeasurePolicy
import net.kernelpanicsoft.archie.gui.layout.MeasureResult
import net.kernelpanicsoft.archie.gui.modifiers.Modifier
import net.kernelpanicsoft.archie.gui.theme.LocalTheme
import net.minecraft.network.chat.Component
import kotlin.math.max

/** Default gap between columns and between rows, in pixels. */
private const val DEFAULT_COLUMN_SPACING = 6
private const val DEFAULT_ROW_SPACING = 1

/**
 * A column of a [Table].
 *
 * @property header its header, or `null` for none. Without any headers, the table has no header row.
 * @property alignment where cells are placed within the column. Use [Alignment.End] for numbers.
 * @property width its width in pixels, or `null` to fit the widest cell. Set it if the content changes, so that the
 *   column doesn't change width.
 */
data class TableColumn(
    val header: Component? = null,
    val alignment: Alignment.Horizontal = Alignment.Start,
    val width: Int? = null,
)

/** Keeps [TableScope.row] from being called inside a cell. */
@DslMarker
annotation class TableDsl

/** Receiver scope for [Table]'s `content` lambda. */
@TableDsl
class TableScope internal constructor() {
    internal val rows = mutableListOf<List<@Composable () -> Unit>>()

    /** Adds a row. Missing cells are left empty, and any beyond the last column are ignored. */
    fun row(vararg cells: @Composable () -> Unit) {
        rows += cells.toList()
    }

    internal fun reset() = rows.clear()
}

/**
 * The sizes of a table's columns or rows. Each is as large as its largest cell, unless [fixedSize] gives a size.
 *
 * @param trackCount how many columns or rows there are to size
 * @param crossCount how many cells each has
 * @param sizeOf the size of a cell, given its index within the column or row, and then the index of that
 */
internal fun tableTrackSizes(
    trackCount: Int,
    crossCount: Int,
    fixedSize: (Int) -> Int?,
    sizeOf: (Int, Int) -> Int,
): IntArray = IntArray(trackCount) { track ->
    fixedSize(track) ?: (0 until crossCount).maxOfOrNull { cross -> sizeOf(cross, track) } ?: 0
}

/** The total of [sizes] with [spacing] between them. */
internal fun tableExtent(sizes: IntArray, spacing: Int): Int =
    sizes.sum() + spacing * max(0, sizes.size - 1)

/**
 * A table. Columns are as wide as their widest cell, so that text and numbers line up. Cells can hold any widget.
 *
 * It's as large as its content. If that may not fit, put it in a [Scrollable].
 *
 * @param columns the columns, from left to right
 * @param content declares the rows with [TableScope.row]
 */
@Composable
fun Table(
    columns: List<TableColumn>,
    modifier: Modifier = Modifier,
    columnSpacing: Int = DEFAULT_COLUMN_SPACING,
    rowSpacing: Int = DEFAULT_ROW_SPACING,
    content: TableScope.() -> Unit,
) {
    if (columns.isEmpty()) return

    val scope = remember { TableScope() }
    scope.reset()
    scope.content()
    val bodyRows = scope.rows.toList()

    val theme = LocalTheme.current
    val hasHeader = columns.any { it.header != null }

    // The header is just another row of cells, so it takes part in column measurement and cannot
    // drift out of alignment with the body beneath it.
    val allRows: List<List<@Composable () -> Unit>> = buildList {
        if (hasHeader) {
            add(columns.map { column ->
                { column.header?.let { Text(it, dropShadow = false, color = theme.darkTextColor) } ?: Unit }
            })
        }
        addAll(bodyRows)
    }
    if (allRows.isEmpty()) return

    val columnCount = columns.size
    // Not remembered: it closes over the column specs and row count, both of which can change with
    // any recomposition that rebuilds the content lambda.
    val measurePolicy = MeasurePolicy { _, measurables, constraints ->
        val cellConstraints = constraints.copy(minWidth = 0, minHeight = 0, maxWidth = Int.MAX_VALUE, maxHeight = Int.MAX_VALUE)
        val placeables = measurables.map { it.measure(cellConstraints) }
        val rowCount = allRows.size

        fun cellAt(row: Int, column: Int) = placeables.getOrNull(row * columnCount + column)

        val columnWidths = tableTrackSizes(columnCount, rowCount, { column -> columns[column].width }) { row, column ->
            cellAt(row, column)?.width ?: 0
        }
        val rowHeights = tableTrackSizes(rowCount, columnCount, { null }) { row, column ->
            cellAt(row, column)?.height ?: 0
        }

        val totalWidth = tableExtent(columnWidths, columnSpacing)
        val totalHeight = tableExtent(rowHeights, rowSpacing)

        MeasureResult(totalWidth, totalHeight) {
            var y = 0
            for (row in 0 until rowCount) {
                var x = 0
                for (column in 0 until columnCount) {
                    val placeable = cellAt(row, column)
                    if (placeable != null) {
                        val offset = columns[column].alignment.align(placeable.width, columnWidths[column], LayoutDirection.Ltr)
                        placeable.placeAt(x + offset, y)
                    }
                    x += columnWidths[column] + columnSpacing
                }
                y += rowHeights[row] + rowSpacing
            }
        }
    }

    Layout(name = "Table", measurePolicy = measurePolicy, modifier = modifier) {
        for (row in allRows) {
            // Always columnCount cells per row, so that the measure policy can find a cell by its index.
            for (column in 0 until columnCount) {
                val cell = row.getOrNull(column)
                if (cell != null) cell() else Text(Component.empty(), dropShadow = false)
            }
        }
    }
}
