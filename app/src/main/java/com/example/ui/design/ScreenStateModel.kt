package com.example.ui.design

/**
 * Semantic reason for [ScreenState.Empty] so screens share one model without
 * duplicating empty-state branching or inventing new data sources.
 */
enum class EmptyReason {
    NO_SCHOOL_JOINED,
    NO_BUS_LINKED,
    NO_STUDENTS_ON_BUS,
    NO_SEARCH_MATCH,
    NO_TRIPS,
    NO_DIAGNOSTICS
}

/**
 * Unified presentation state for core driver screens.
 * Driven strictly by existing ViewModel state via pure mappers in `ScreenStateMappers.kt`.
 */
sealed interface ScreenState {
    data object Loading : ScreenState
    data object Content : ScreenState
    data class Empty(val reason: EmptyReason) : ScreenState
    data class Offline(val cached: Boolean) : ScreenState
    data class PermissionDenied(val shortCode: String? = null) : ScreenState
    data class WaitingApproval(
        val orgName: String? = null,
        val isBusUnassigned: Boolean = false
    ) : ScreenState
    data class Error(val shortCode: String? = null) : ScreenState
}
