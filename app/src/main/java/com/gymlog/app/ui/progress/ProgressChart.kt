package com.gymlog.app.ui.progress

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gymlog.app.R
import com.gymlog.app.ui.calendar.rememberDateFormatter
import com.gymlog.app.ui.common.formatKg
import com.gymlog.app.ui.common.formatMMSS
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.Zoom
import com.patrykandpatrick.vico.compose.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianLayerRangeProvider
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.compose.cartesian.layer.LineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLine
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoScrollState
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoZoomState
import com.patrykandpatrick.vico.compose.common.Fill
import com.patrykandpatrick.vico.compose.common.ProvideVicoTheme
import com.patrykandpatrick.vico.compose.common.component.rememberShapeComponent
import com.patrykandpatrick.vico.compose.m3.common.rememberM3VicoTheme
import java.time.LocalDate
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt

/** What a progress chart plots, which decides its caption and how its numbers read. */
enum class ProgressMetric(@param:StringRes val caption: Int, val isTime: Boolean) {
    WEIGHT(R.string.progress_chart_weight, false),
    HOLD(R.string.progress_chart_hold, true),
    TIME(R.string.progress_chart_time, true),
    DISTANCE(R.string.progress_chart_distance, false);

    fun format(value: Double): String = when {
        isTime -> formatMMSS(value.roundToInt())
        this == WEIGHT -> formatKg(value)
        else -> value.roundToInt().toString()
    }
}

data class ProgressChartData(val metric: ProgressMetric, val values: List<Double>, val dates: List<LocalDate>)

/** The value axis: bounds on whole steps, with room so no point sits right on an edge. */
data class ChartScale(val minY: Double, val maxY: Double, val step: Double)

private val NUMBER_STEPS = listOf(0.5, 1.0, 2.0, 5.0, 10.0, 20.0, 50.0, 100.0, 200.0, 500.0, 1000.0, 2000.0, 5000.0, 10000.0)
private val TIME_STEPS = listOf(5.0, 10.0, 15.0, 30.0, 60.0, 120.0, 300.0, 600.0, 900.0, 1800.0, 3600.0)

/** The most gaps between axis labels that the spread of values may take up. */
private const val MAX_AXIS_GAPS = 4

// Starting the axis at the lowest value rather than 0: progress in strength is small steps, and
// from 0 a move from 60 to 62.5 kg would look like a flat line.
fun chartScale(values: List<Double>, isTime: Boolean): ChartScale {
    val low = values.min()
    val high = values.max()
    val steps = if (isTime) TIME_STEPS else NUMBER_STEPS
    // A single value or a flat line has no spread of its own, so scale it to about 10% of itself.
    val spread = if (high > low) high - low else max(high * 0.1, steps.first())
    val step = steps.firstOrNull { spread / it <= MAX_AXIS_GAPS } ?: steps.last()

    var minY = floor(low / step) * step
    if (minY == low) minY -= step
    var maxY = ceil(high / step) * step
    if (maxY == high) maxY += step
    return ChartScale(max(minY, 0.0), maxY, step)
}

/** How many data points apart the date labels go, so they stay readable however many there are. */
fun dateLabelSpacing(pointCount: Int): Int = ((pointCount + 4) / 6).coerceAtLeast(1)

private val POINT_SIZE: Dp = 8.dp

/** The whole history at a glance: all points fit the width, so there's nothing to scroll or zoom. */
@Composable
fun ProgressChart(
    data: ProgressChartData,
    modelProducer: CartesianChartModelProducer,
    modifier: Modifier = Modifier
) {
    val scale = remember(data) { chartScale(data.values, data.metric.isTime) }
    val spacing = remember(data) { dateLabelSpacing(data.values.size) }
    val dateFormat = rememberDateFormatter(R.string.pattern_axis_date)
    val color = MaterialTheme.colorScheme.primary

    Column(modifier) {
        Text(
            stringResource(data.metric.caption),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))
        ProvideVicoTheme(rememberM3VicoTheme()) {
            CartesianChartHost(
                rememberCartesianChart(
                    rememberLineCartesianLayer(
                        lineProvider = LineCartesianLayer.LineProvider.series(
                            LineCartesianLayer.rememberLine(
                                fill = LineCartesianLayer.LineFill.single(Fill(color)),
                                // A line needs two points; the dots are what a single session shows.
                                pointProvider = LineCartesianLayer.PointProvider.single(
                                    LineCartesianLayer.Point(rememberShapeComponent(Fill(color), CircleShape), POINT_SIZE)
                                ),
                                pointConnector = LineCartesianLayer.PointConnector.Sharp
                            )
                        ),
                        rangeProvider = remember(scale) {
                            CartesianLayerRangeProvider.fixed(minY = scale.minY, maxY = scale.maxY)
                        }
                    ),
                    startAxis = VerticalAxis.rememberStart(
                        valueFormatter = remember(data) {
                            CartesianValueFormatter { _, y, _ -> data.metric.format(y) }
                        },
                        itemPlacer = remember(scale) { VerticalAxis.ItemPlacer.step({ scale.step }) }
                    ),
                    bottomAxis = HorizontalAxis.rememberBottom(
                        valueFormatter = remember(data, dateFormat) {
                            // The chart's x values are the points' positions; labels can't be empty.
                            CartesianValueFormatter { _, x, _ ->
                                data.dates.getOrNull(x.roundToInt())?.format(dateFormat) ?: " "
                            }
                        },
                        itemPlacer = remember(spacing) { HorizontalAxis.ItemPlacer.aligned(spacing = { spacing }) }
                    )
                ),
                modelProducer,
                Modifier
                    .fillMaxWidth()
                    .height(250.dp),
                scrollState = rememberVicoScrollState(scrollEnabled = false),
                zoomState = rememberVicoZoomState(zoomEnabled = false, initialZoom = Zoom.Content)
            )
        }
    }
}
