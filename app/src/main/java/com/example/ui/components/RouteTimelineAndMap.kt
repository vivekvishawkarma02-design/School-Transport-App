package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.BusStop
import com.example.model.BusTripSummary
import com.example.ui.design.DesignSpacing
import com.example.ui.design.StatCard
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.theme.LocalTransportColors
import kotlin.math.roundToInt
import com.example.ui.i18n.transportUiStr
import com.example.ui.i18n.transportUiFmt

data class FleetKpiSummary(
    val tripCount: Int,
    val totalDistanceKm: Double,
    val totalBoarded: Int,
    val dropCompletionPct: Int,
)

object RouteTimelineHelper {
    fun computeFleetKpiSummary(trips: List<BusTripSummary>): FleetKpiSummary {
        if (trips.isEmpty()) {
            return FleetKpiSummary(
                tripCount = 0,
                totalDistanceKm = 0.0,
                totalBoarded = 0,
                dropCompletionPct = 100,
            )
        }
        val dist = trips.sumOf { it.distanceKm.coerceAtLeast(0.0) }
        val boarded = trips.sumOf { it.boardedCount.coerceAtLeast(0) }
        val dropped = trips.sumOf { it.droppedCount.coerceAtLeast(0) }
        val pct = if (boarded > 0) ((dropped * 100.0) / boarded).roundToInt().coerceIn(0, 100) else 100
        return FleetKpiSummary(
            tripCount = trips.size,
            totalDistanceKm = dist,
            totalBoarded = boarded,
            dropCompletionPct = pct,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RouteMapCanvasCard(
    stops: List<BusStop>,
    isHindi: Boolean,
    modifier: Modifier = Modifier,
    nextOrActiveOrder: Int? = null,
    reachedOrders: Set<Int> = emptySet(),
) {
    if (stops.isEmpty()) return
    val orderedStops = remember(stops) { stops.sortedBy { it.order } }
    val geoStops = remember(orderedStops) { orderedStops.filter { it.hasCoordinates } }
    val hasGpsLayout = geoStops.size >= 2
    val transportColors = LocalTransportColors.current
    val lineColor = MaterialTheme.colorScheme.outlineVariant
    val primaryColor = MaterialTheme.colorScheme.primary
    val reachedColor = transportColors.success
    val nodeSurfaceColor = MaterialTheme.colorScheme.surface

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = modifier
            .fillMaxWidth()
            .appTestTag("route_map_canvas_card"),
    ) {
        Column(
            modifier = Modifier.padding(DesignSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(DesignSpacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Route,
                    contentDescription = null, // decorative
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = transportUiStr(isHindi, "रूट मार्ग और स्टॉप मानचित्र", "Live Route Path & Stop Plot"),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            val mapSummaryCd = transportUiFmt(isHindi, "रूट मानचित्र: {0} स्टॉप, {1} पूर्ण", "Route map: {0} stops, {1} reached", orderedStops.size, reachedOrders.size)
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(86.dp)
                    .semantics { contentDescription = mapSummaryCd },
            ) {
                val padX = 22.dp.toPx()
                val padY = 18.dp.toPx()
                val usableW = (size.width - padX * 2f).coerceAtLeast(10f)
                val usableH = (size.height - padY * 2f).coerceAtLeast(10f)

                val minLat = geoStops.minOfOrNull { it.lat ?: 0.0 } ?: 0.0
                val maxLat = geoStops.maxOfOrNull { it.lat ?: 0.0 } ?: 0.0
                val minLng = geoStops.minOfOrNull { it.lng ?: 0.0 } ?: 0.0
                val maxLng = geoStops.maxOfOrNull { it.lng ?: 0.0 } ?: 0.0
                val latSpan = (maxLat - minLat).takeIf { it > 0.0001 } ?: 1.0
                val lngSpan = (maxLng - minLng).takeIf { it > 0.0001 } ?: 1.0

                val count = orderedStops.size
                val points = orderedStops.mapIndexed { idx, stop ->
                    val ratioX = if (hasGpsLayout && stop.hasCoordinates) {
                        (((stop.lng ?: minLng) - minLng) / lngSpan).toFloat().coerceIn(0f, 1f)
                    } else if (count > 1) {
                        idx.toFloat() / (count - 1).toFloat()
                    } else {
                        0.5f
                    }
                    val ratioY = if (hasGpsLayout && stop.hasCoordinates) {
                        (1.0 - (((stop.lat ?: minLat) - minLat) / latSpan)).toFloat().coerceIn(0f, 1f)
                    } else {
                        if (idx % 2 == 0) 0.25f else 0.75f
                    }
                    Offset(padX + ratioX * usableW, padY + ratioY * usableH)
                }

                for (i in 0 until points.lastIndex) {
                    val stop = orderedStops[i]
                    val segPassed = stop.order in reachedOrders
                    drawLine(
                        color = if (segPassed) reachedColor else lineColor,
                        start = points[i],
                        end = points[i + 1],
                        strokeWidth = 3.5.dp.toPx(),
                        cap = StrokeCap.Round,
                        pathEffect = if (segPassed) null else PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f),
                    )
                }

                points.forEachIndexed { idx, center ->
                    val stop = orderedStops[idx]
                    val isActive = nextOrActiveOrder != null && stop.order == nextOrActiveOrder
                    val isDone = stop.order in reachedOrders
                    val dotColor = when {
                        isActive -> primaryColor
                        isDone -> reachedColor
                        else -> lineColor
                    }
                    if (isActive) {
                        drawCircle(
                            color = primaryColor.copy(alpha = 0.22f),
                            radius = 12.dp.toPx(),
                            center = center,
                        )
                    }
                    drawCircle(
                        color = nodeSurfaceColor,
                        radius = 7.dp.toPx(),
                        center = center,
                    )
                    drawCircle(
                        color = dotColor,
                        radius = if (isActive) 5.5.dp.toPx() else 4.5.dp.toPx(),
                        center = center,
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(DesignSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs),
            ) {
                StatusChip(
                    text = transportUiFmt(isHindi, "{0} स्टॉप", "{0} Stops", orderedStops.size),
                    tone = StatusTone.INFO,
                )
                StatusChip(
                    text = transportUiFmt(isHindi, "GPS: {0}/{1}", "GPS: {0}/{1}", geoStops.size, orderedStops.size),
                    icon = Icons.Rounded.GpsFixed,
                    tone = if (geoStops.size == orderedStops.size) StatusTone.SUCCESS else StatusTone.WARNING,
                )
                if (reachedOrders.isNotEmpty()) {
                    StatusChip(
                        text = transportUiFmt(isHindi, "पूर्ण: {0}", "Reached: {0}", reachedOrders.size),
                        icon = Icons.Rounded.DoneAll,
                        tone = StatusTone.SUCCESS,
                    )
                }
            }
        }
    }
}

@Composable
fun DriverFleetStatsBarCard(
    trips: List<BusTripSummary>,
    isHindi: Boolean,
    modifier: Modifier = Modifier,
) {
    val summary = remember(trips) { RouteTimelineHelper.computeFleetKpiSummary(trips) }
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .appTestTag("trip_history_kpi_grid"),
    ) {
        val singleColumn = maxWidth < 280.dp || density.fontScale >= 1.5f
        val distText = "%.1f km".format(summary.totalDistanceKm)
        if (singleColumn) {
            Column(verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)) {
                StatCard(
                    label = transportUiStr(isHindi, "कुल ट्रिप्स", "Total Trips"),
                    value = summary.tripCount.toString(),
                    icon = Icons.Rounded.DirectionsBus,
                    modifier = Modifier.fillMaxWidth(),
                )
                StatCard(
                    label = transportUiStr(isHindi, "कुल दूरी", "Total Distance"),
                    value = distText,
                    icon = Icons.Rounded.Speed,
                    modifier = Modifier.fillMaxWidth(),
                )
                StatCard(
                    label = transportUiStr(isHindi, "कुल बोर्डिंग", "Students Boarded"),
                    value = summary.totalBoarded.toString(),
                    icon = Icons.Rounded.Groups,
                    modifier = Modifier.fillMaxWidth(),
                )
                StatCard(
                    label = transportUiStr(isHindi, "सुरक्षित ड्रॉप दर", "Drop Completion"),
                    value = "${summary.dropCompletionPct}%",
                    icon = Icons.Rounded.DoneAll,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(DesignSpacing.xs),
                ) {
                    StatCard(
                        label = transportUiStr(isHindi, "कुल ट्रिप्स", "Total Trips"),
                        value = summary.tripCount.toString(),
                        icon = Icons.Rounded.DirectionsBus,
                        modifier = Modifier.weight(1f),
                    )
                    StatCard(
                        label = transportUiStr(isHindi, "कुल दूरी", "Total Distance"),
                        value = distText,
                        icon = Icons.Rounded.Speed,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(DesignSpacing.xs),
                ) {
                    StatCard(
                        label = transportUiStr(isHindi, "कुल बोर्डिंग", "Students Boarded"),
                        value = summary.totalBoarded.toString(),
                        icon = Icons.Rounded.Groups,
                        modifier = Modifier.weight(1f),
                    )
                    StatCard(
                        label = transportUiStr(isHindi, "सुरक्षित ड्रॉप दर", "Drop Completion"),
                        value = "${summary.dropCompletionPct}%",
                        icon = Icons.Rounded.DoneAll,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}
