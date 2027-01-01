package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PeopleOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.BoardingSyncDiagnostics
import com.example.data.DriverAccessState
import com.example.domain.BoardingConflictNotice
import com.example.domain.BoardingCounters
import com.example.domain.BoardingStateMachine
import com.example.domain.BoardingStopSection
import com.example.domain.BoardingUndoToken
import com.example.model.BoardingStatus
import com.example.model.BusStop
import com.example.model.BusStudent
import com.example.model.ChildBusStatusRecord
import com.example.model.JoinApprovalState
import com.example.model.MarkSyncState
import com.example.model.RouteShift
import com.example.ui.LocalAppStrings
import com.example.ui.components.BoardingSyncStatusPill
import com.example.ui.components.LocalReportProblemOpener
import com.example.ui.components.RosterTruncatedInfoRow
import com.example.ui.components.StatusPill
import com.example.ui.components.TransportCard
import com.example.ui.components.appTestTag
import com.example.ui.design.AppBottomSheet
import com.example.ui.design.AppTopBar
import com.example.ui.design.Avatar
import com.example.ui.design.ConfirmDialog
import com.example.ui.design.DesignRadius
import com.example.ui.design.DesignSpacing
import com.example.ui.design.EmptyReason
import com.example.ui.design.EmptyState
import com.example.ui.design.ErrorState
import com.example.ui.design.FloatingActionBar
import com.example.ui.design.FormField
import com.example.ui.design.LoadingSkeletonGroup
import com.example.ui.design.LocalVibrationEnabled
import com.example.ui.design.OfflineBanner
import com.example.ui.design.PrimaryButton
import com.example.ui.design.ScreenScaffold
import com.example.ui.design.ScreenState
import com.example.ui.design.SecondaryButton
import com.example.ui.design.performLightHapticIfEnabled
import com.example.ui.mapBoardingState
import com.example.ui.theme.LocalTransportColors
import com.example.ui.i18n.transportUiFmt
import com.example.ui.i18n.transportUiStr

data class BoardingScreenState(
    val busName: String = "",
    val shift: RouteShift = RouteShift.MORNING,
    val showShiftToggle: Boolean = false,
    val sections: List<BoardingStopSection> = emptyList(),
    val records: Map<String, ChildBusStatusRecord> = emptyMap(),
    val counters: BoardingCounters = BoardingCounters(),
    val nearestStopOrder: Int? = null,
    val isBlockedByOtherDriver: Boolean = false,
    val isLoading: Boolean = false,
    val isNetworkOnline: Boolean = true,
    val isDemoMode: Boolean = false,
    val syncDiagnostics: BoardingSyncDiagnostics = BoardingSyncDiagnostics(),
    val activeUndo: BoardingUndoToken? = null,
    val conflictNotice: BoardingConflictNotice? = null,
    val isChildKeysTruncated: Boolean = false
)

private enum class BoardingStatusFilter {
    ALL,
    WAITING,
    BOARDED,
    ABSENT
}


@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StopBoardingCard(
    section: BoardingStopSection,
    shift: RouteShift,
    isNearest: Boolean,
    waitingCount: Int,
    records: Map<String, ChildBusStatusRecord>,
    isBlocked: Boolean,
    primaryActionChildKey: String?,
    onOneTapStudent: (BusStudent, BoardingStatus) -> Unit,
    onOpenSheet: (BusStudent) -> Unit,
    onBulkMarkStopBoarded: () -> Unit
) {
    val strings = LocalAppStrings.current
    val stopHandledCount = remember(section.students, records) {
        section.students.count { s ->
            val st = records[s.childKey]?.status ?: BoardingStatus.WAITING
            st != BoardingStatus.WAITING
        }
    }
    val stopLinkedCount = remember(section.students) {
        section.students.count { (it.guardianCount ?: 0) > 0 }
    }
    TransportCard(modifier = Modifier.appTestTag("boarding_stop_card_${section.stop.order}")) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    modifier = Modifier.size(32.dp),
                    shape = CircleShape,
                    color = if (isNearest) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = section.stop.order.toString(),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = if (isNearest) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
                Column {
                    Text(
                        text = section.stop.stopName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() }
                    )
                    val stopMeta = listOfNotNull(
                        section.stop.plannedTime?.takeIf { it.isNotBlank() },
                        transportUiFmt(strings.isHindi, "{0}/{1} · {2} जुड़े", "{0}/{1} · {2} linked", stopHandledCount, section.students.size, stopLinkedCount)
                    ).joinToString(" · ")
                    Text(
                        text = stopMeta,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            if (isNearest) {
                StatusPill(
                    text = strings.str(R.string.trip_nearest_stop_badge),
                    icon = Icons.Rounded.GpsFixed,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            }
        }

        if (waitingCount > 0 && !isBlocked) {
            OutlinedButton(
                onClick = onBulkMarkStopBoarded,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .appTestTag("boarding_bulk_stop_${section.stop.order}")
            ) {
                Icon(Icons.Rounded.DoneAll, contentDescription = null /* decorative */)
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = strings.str(R.string.boarding_bulk_stop_button, waitingCount),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        section.students.forEachIndexed { idx, student ->
            if (idx > 0) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
            }
            val rec = records[student.childKey]
            val currentStatus = rec?.status ?: BoardingStatus.WAITING
            val nextStatus = BoardingStateMachine.primaryNextStatus(currentStatus, shift)
            BoardingStudentRow(
                student = student,
                status = currentStatus,
                syncState = rec?.syncState ?: MarkSyncState.SYNCED,
                nextOneTapStatus = nextStatus,
                isBlocked = isBlocked,
                isFirstPrimaryAction = student.childKey == primaryActionChildKey,
                onOneTap = {
                    if (nextStatus != null) {
                        onOneTapStudent(student, nextStatus)
                    } else {
                        onOpenSheet(student)
                    }
                },
                onOpenSheet = { onOpenSheet(student) }
            )
        }
    }
}

@Composable
private fun BoardingStudentRow(
    student: BusStudent,
    status: BoardingStatus,
    syncState: MarkSyncState,
    nextOneTapStatus: BoardingStatus?,
    isBlocked: Boolean,
    isFirstPrimaryAction: Boolean = false,
    onOneTap: () -> Unit,
    onOpenSheet: () -> Unit
) {
    val strings = LocalAppStrings.current
    val transportColors = LocalTransportColors.current
    val stackAction = LocalDensity.current.fontScale >= 1.3f
    val statusLabel = boardingStatusLabel(strings, status)
    val pendingDesc = strings.str(R.string.cd_sync_pending)
    val failedDesc = strings.str(R.string.cd_sync_failed)

    val (pillBg, pillFg) = when (status) {
        BoardingStatus.WAITING -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
        BoardingStatus.BOARDED -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        BoardingStatus.DROPPED -> transportColors.successContainer to transportColors.onSuccessContainer
        BoardingStatus.ABSENT -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        BoardingStatus.NOT_BOARDED -> transportColors.warningContainer to transportColors.onWarningContainer
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(com.example.ui.theme.transportShapeFor(com.example.ui.theme.LocalTransportArchSpec.current, 12))
            .clickable(enabled = !isBlocked, role = Role.Button, onClick = onOpenSheet)
            .appTestTag("boarding_student_row_${student.childKey}"),
        color = Color.Transparent,
        shape = com.example.ui.theme.transportShapeFor(com.example.ui.theme.LocalTransportArchSpec.current, 12),
        border = if (syncState == MarkSyncState.FAILED) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f))
        } else {
            null
        }
    ) {
        val actionControl: @Composable (Modifier) -> Unit = { btnModifier ->
            val orderedMod = if (isFirstPrimaryAction) {
                btnModifier.semantics { traversalIndex = -1f }
            } else {
                btnModifier
            }
            if (nextOneTapStatus != null) {
                val actionLabel = when (nextOneTapStatus) {
                    BoardingStatus.BOARDED -> strings.str(R.string.boarding_action_board)
                    BoardingStatus.DROPPED -> strings.str(R.string.boarding_action_drop)
                    else -> strings.str(R.string.boarding_action_edit)
                }
                Button(
                    onClick = onOneTap,
                    enabled = !isBlocked,
                    colors = if (nextOneTapStatus == BoardingStatus.DROPPED) {
                        ButtonDefaults.buttonColors(
                            containerColor = transportColors.successContainer,
                            contentColor = transportColors.onSuccessContainer
                        )
                    } else {
                        ButtonDefaults.buttonColors()
                    },
                    shape = com.example.ui.theme.transportShapeFor(com.example.ui.theme.LocalTransportArchSpec.current, 12),
                    modifier = orderedMod
                        .heightIn(min = 48.dp)
                        .appTestTag("boarding_primary_btn_${student.childKey}")
                ) {
                    Text(
                        text = actionLabel,
                        maxLines = 2,
                        softWrap = true,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                SecondaryButton(
                    text = strings.str(R.string.boarding_action_edit),
                    onClick = onOpenSheet,
                    enabled = !isBlocked,
                    leadingIcon = Icons.Rounded.Edit,
                    modifier = orderedMod.appTestTag("boarding_edit_btn_${student.childKey}")
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp, horizontal = 4.dp),
            verticalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Avatar(
                    name = student.childName,
                    photoUrl = student.photoUrl
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = student.childName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    val classSection = listOf(student.className, student.section)
                        .filter { it.isNotBlank() }
                        .joinToString("-")
                    val rollPart = student.rollNo?.takeIf { it.isNotBlank() }?.let {
                        strings.str(R.string.roll_no_prefix, it)
                    }
                    val guardians = student.guardianCount ?: 0
                    val linkHint = if (guardians == 0) {
                        transportUiStr(strings.isHindi, "लिंक लंबित", "Link pending")
                    } else null
                    val metaLine = listOfNotNull(
                        classSection.takeIf { it.isNotBlank() },
                        rollPart,
                        linkHint
                    ).joinToString(" · ")
                    if (metaLine.isNotBlank()) {
                        Text(
                            text = metaLine,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (guardians > 0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PeopleOutline,
                                contentDescription = null, // decorative
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = strings.str(R.string.boarding_guardian_linked_count, guardians),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StatusPill(
                            text = statusLabel,
                            icon = if (status == BoardingStatus.DROPPED) Icons.Rounded.CheckCircle else Icons.Rounded.DirectionsBus,
                            containerColor = pillBg,
                            contentColor = pillFg,
                            stateDescription = statusLabel,
                            modifier = Modifier.appTestTag("boarding_status_pill_${student.childKey}")
                        )
                        if (syncState == MarkSyncState.PENDING) {
                            Icon(
                                imageVector = Icons.Rounded.Schedule,
                                contentDescription = pendingDesc,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        } else if (syncState == MarkSyncState.FAILED) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = failedDesc,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
                if (!stackAction) {
                    actionControl(Modifier.widthIn(max = 132.dp))
                }
            }
            if (stackAction) {
                actionControl(Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
internal fun SheetActionButton(
    label: String,
    tag: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    SecondaryButton(
        text = label,
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .fillMaxWidth()
            .appTestTag(tag)
    )
}

fun boardingStatusLabel(strings: com.example.ui.LocalizedResources, status: BoardingStatus): String = when (status) {
    BoardingStatus.WAITING -> strings.str(R.string.boarding_status_waiting)
    BoardingStatus.BOARDED -> strings.str(R.string.boarding_status_boarded)
    BoardingStatus.DROPPED -> strings.str(R.string.boarding_status_dropped)
    BoardingStatus.ABSENT -> strings.str(R.string.boarding_status_absent)
    BoardingStatus.NOT_BOARDED -> strings.str(R.string.boarding_status_not_boarded)
}
