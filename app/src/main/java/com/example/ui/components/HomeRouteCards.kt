package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.PeopleOutline
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.ExpirySeverity
import com.example.domain.VehicleCheckDisplay
import com.example.domain.VehicleCheckType
import com.example.model.BusRoute
import com.example.model.BusStop
import com.example.model.RouteShift
import com.example.ui.LocalAppStrings
import com.example.ui.design.DesignRadius
import com.example.ui.design.DesignSpacing
import com.example.ui.design.DesignTouch
import com.example.ui.design.InfoCard
import com.example.ui.design.SectionHeader
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.i18n.transportUiFmt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VehicleChecksCard(
    checks: List<VehicleCheckDisplay>,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current

    InfoCard(modifier = modifier.appTestTag("vehicle_checks_card")) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
        ) {
            Icon(
                imageVector = Icons.Rounded.VerifiedUser,
                contentDescription = null, // decorative
                tint = MaterialTheme.colorScheme.primary
            )
            Text(
                text = strings.str(R.string.vehicle_checks_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() }
            )
        }

        checks.forEachIndexed { index, check ->
            if (index > 0) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
            }
            val typeLabel = when (check.type) {
                VehicleCheckType.INSURANCE -> strings.str(R.string.doc_insurance)
                VehicleCheckType.FITNESS -> strings.str(R.string.doc_fitness)
                VehicleCheckType.PUC -> strings.str(R.string.doc_puc)
                VehicleCheckType.PERMIT -> strings.str(R.string.doc_permit)
            }
            val (statusText, icon, tone) = when (check.severity) {
                ExpirySeverity.VALID -> Triple(
                    strings.str(R.string.expiry_valid),
                    Icons.Rounded.CheckCircle,
                    StatusTone.SUCCESS
                )
                ExpirySeverity.EXPIRING_SOON -> Triple(
                    if (check.daysDelta == 0) strings.str(R.string.expiry_today)
                    else strings.str(R.string.expiry_soon_days, check.daysDelta),
                    Icons.Rounded.WarningAmber,
                    StatusTone.WARNING
                )
                ExpirySeverity.EXPIRED -> Triple(
                    strings.str(R.string.expiry_expired),
                    Icons.Rounded.ErrorOutline,
                    StatusTone.ERROR
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics(mergeDescendants = true) {},
                verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
            ) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
                ) {
                    Text(
                        text = typeLabel,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = check.formattedDate,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusChip(
                    text = statusText,
                    icon = icon,
                    tone = tone
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RoutesSection(
    routes: List<BusRoute>,
    onOpenStop: (routeIndex: Int, stopOrder: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    var selectedRouteIdx by remember(routes) { mutableIntStateOf(0) }
    val safeIndex = selectedRouteIdx.coerceIn(0, (routes.size - 1).coerceAtLeast(0))

    InfoCard(modifier = modifier.appTestTag("routes_card")) {
        SectionHeader(title = strings.str(R.string.todays_routes_title))

        if (routes.isEmpty()) {
            Text(
                text = strings.str(R.string.no_stops_in_route),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            return@InfoCard
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
        ) {
            routes.forEachIndexed { idx, route ->
                val shiftLabel = when (route.shift) {
                    RouteShift.MORNING -> strings.str(R.string.shift_morning)
                    RouteShift.EVENING -> strings.str(R.string.shift_evening)
                    RouteShift.BOTH -> strings.str(R.string.shift_both)
                }
                val isSelected = safeIndex == idx
                val tabState = strings.str(
                    if (isSelected) R.string.a11y_state_selected else R.string.a11y_state_not_selected
                )
                FilterChip(
                    selected = isSelected,
                    onClick = { selectedRouteIdx = idx },
                    label = {
                        Text(
                            text = shiftLabel,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    modifier = Modifier
                        .heightIn(min = DesignTouch.minTarget)
                        .semantics {
                            role = Role.Tab
                            stateDescription = tabState
                        }
                        .appTestTag("shift_tab_$idx")
                )
            }
        }

        val currentRoute = routes[safeIndex]
        val gpsReadyCount = currentRoute.stops.count { it.hasCoordinates }
        val routeStudentsCount = currentRoute.stops.sumOf { it.students.size }
        Text(
            text = currentRoute.routeName,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(DesignSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
        ) {
            StatusChip(
                text = strings.str(R.string.stops_count_label, currentRoute.stops.size),
                tone = StatusTone.INFO
            )
            StatusChip(
                text = transportUiFmt(strings.isHindi, "GPS मैप्ड: {0}/{1}", "GPS Mapped: {0}/{1}", gpsReadyCount, currentRoute.stops.size),
                tone = if (gpsReadyCount == currentRoute.stops.size && currentRoute.stops.isNotEmpty()) StatusTone.SUCCESS else StatusTone.WARNING
            )
            StatusChip(
                text = strings.str(R.string.students_count_label, routeStudentsCount),
                tone = StatusTone.NEUTRAL
            )
        }

        if (currentRoute.stops.isEmpty()) {
            Text(
                text = strings.str(R.string.no_stops_in_route),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            RouteMapCanvasCard(
                stops = currentRoute.stops,
                isHindi = strings.isHindi
            )
            Column(verticalArrangement = Arrangement.spacedBy(DesignSpacing.sm)) {
                currentRoute.stops.forEach { stop ->
                    StopRowItem(
                        stop = stop,
                        onClick = { onOpenStop(safeIndex, stop.order) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StopRowItem(
    stop: BusStop,
    onClick: () -> Unit
) {
    val strings = LocalAppStrings.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = DesignTouch.minTarget)
            .clip(RoundedCornerShape(DesignRadius.card))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {}
            .appTestTag("stop_row_${stop.order}"),
        shape = RoundedCornerShape(DesignRadius.card),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = DesignSpacing.md, vertical = DesignSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DesignSpacing.md)
        ) {
            Surface(
                modifier = Modifier.size(34.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = stop.order.toString(),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stop.stopName,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
                ) {
                    if (!stop.plannedTime.isNullOrBlank()) {
                        Text(
                            text = stop.plannedTime,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Groups,
                            contentDescription = null, // decorative
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = strings.str(R.string.students_count_label, stop.students.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (stop.hasCoordinates) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GpsFixed,
                                contentDescription = null, // decorative
                                modifier = Modifier.size(13.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "GPS",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    val linkedCount = stop.students.count { (it.guardianCount ?: 0) > 0 }
                    if (stop.students.isNotEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PeopleOutline,
                                contentDescription = null, // decorative
                                modifier = Modifier.size(13.dp),
                                tint = if (linkedCount == stop.students.size) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = transportUiFmt(strings.isHindi, "{0}/{1} लिंक", "{0}/{1} linked", linkedCount, stop.students.size),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (linkedCount == stop.students.size) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = stop.stopName,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
