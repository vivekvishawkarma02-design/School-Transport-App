package com.example.domain

import com.example.model.BusContractCaps
import com.example.model.BusRoute
import com.example.model.BusStatus
import com.example.model.BusStop
import com.example.model.BusStudent
import com.example.model.BusSummary
import com.example.model.DriverChecks
import com.example.model.MappedBusResult
import com.example.model.RouteShift
import com.example.model.VehicleChecks
import com.google.firebase.Timestamp
import java.net.URI

object BusSummaryMapper {

    private val PLANNED_TIME_REGEX = Regex("""^(\d{1,2}):(\d{2})$""")

    fun map(
        documentId: String,
        raw: Map<String, Any?>?,
        fallbackOrgId: String = "",
        contractV11Enabled: Boolean = false
    ): MappedBusResult {
        val warnings = mutableListOf<String>()
        if (raw == null) {
            warnings += "Document payload missing"
            return MappedBusResult(
                bus = BusSummary(
                    orgId = fallbackOrgId,
                    busKey = documentId
                ),
                warnings = warnings
            )
        }

        val schemaVersion = coerceInt(raw["schemaVersion"])?.takeIf { it > 0 } ?: run {
            if (raw["schemaVersion"] != null) {
                warnings += "Invalid schemaVersion; defaulted to 1"
            }
            1
        }
        if (schemaVersion != BusContractCaps.MAX_SCHEMA_VERSION) {
            warnings += "Unexpected schemaVersion $schemaVersion"
        }

        val orgId = coerceString(raw["orgId"])?.takeIf { it.isNotEmpty() } ?: fallbackOrgId
        val schoolId = coerceString(raw["schoolId"]).orEmpty()
        val schoolDisplayName = coerceString(raw["schoolDisplayName"]).orEmpty()
        val busKey = coerceString(raw["busKey"])?.takeIf { it.isNotEmpty() } ?: documentId
        val busName = coerceString(raw["busName"]).orEmpty()
        val busNumber = coerceString(raw["busNumber"]).orEmpty()

        val rawDrivers = coerceList(raw["driverUids"])
        val cleanedDrivers = rawDrivers.mapNotNull { coerceString(it)?.takeIf { s -> s.isNotBlank() } }
            .distinct()
        val driverUids = if (cleanedDrivers.size > BusContractCaps.MAX_DRIVER_UIDS) {
            warnings += "driverUids exceeded cap (${cleanedDrivers.size} > ${BusContractCaps.MAX_DRIVER_UIDS}); clamped"
            cleanedDrivers.take(BusContractCaps.MAX_DRIVER_UIDS)
        } else {
            cleanedDrivers
        }

        val status = parseStatus(raw["status"], warnings)
        val updatedAtMs = coerceNonNegativeLong(raw["updatedAtMs"], "updatedAtMs", warnings)
        val publishedAtMs = coerceNonNegativeLong(raw["publishedAtMs"], "publishedAtMs", warnings)
        val summaryHash = coerceString(raw["summaryHash"])?.takeIf { it.isNotEmpty() }
        val truncated = coerceBoolean(raw["truncated"]) ?: false
        val rawChildKeysTruncated = coerceBoolean(raw["childKeysTruncated"]) ?: false
        val lastLinkCode = coerceString(raw["lastLinkCode"])?.takeIf { it.isNotEmpty() }
        val maxStudents = BusContractCaps.maxStudentsPerBus(contractV11Enabled)

        val hasExplicitChildKeys = raw.containsKey("childKeys")
        val (childKeys, childKeysClamped) = if (hasExplicitChildKeys) {
            parseChildKeys(raw["childKeys"], warnings, maxStudents)
        } else {
            emptyList<String>() to false
        }
        val childKeysTruncated = contractV11Enabled && (rawChildKeysTruncated || childKeysClamped)

        val routes = parseRoutes(raw["routes"], warnings, maxStudents)
        val vehicleChecks = parseVehicleChecks(raw["vehicleChecks"], warnings)
        val driverChecks = parseDriverChecks(raw["driverChecks"], warnings)
        val vehiclePlan = VehiclePlanResolver.parse(raw, warnings)

        return MappedBusResult(
            bus = BusSummary(
                schemaVersion = schemaVersion,
                orgId = orgId,
                schoolId = schoolId,
                schoolDisplayName = schoolDisplayName,
                busKey = busKey,
                busName = busName,
                busNumber = busNumber,
                driverUids = driverUids,
                childKeys = childKeys,
                hasExplicitChildKeys = hasExplicitChildKeys,
                status = status,
                updatedAtMs = updatedAtMs,
                publishedAtMs = publishedAtMs,
                summaryHash = summaryHash,
                truncated = truncated,
                childKeysTruncated = childKeysTruncated,
                lastLinkCode = lastLinkCode,
                routes = routes,
                vehicleChecks = vehicleChecks,
                driverChecks = driverChecks,
                vehiclePlan = vehiclePlan
            ),
            warnings = warnings
        )
    }

    private fun parseStatus(raw: Any?, warnings: MutableList<String>): BusStatus {
        val rawStr = coerceString(raw)?.uppercase()
        return when (rawStr) {
            null, "" -> BusStatus.UNKNOWN
            "ACTIVE" -> BusStatus.ACTIVE
            "INACTIVE" -> BusStatus.INACTIVE
            else -> {
                warnings += "Unknown bus status '$rawStr'"
                BusStatus.UNKNOWN
            }
        }
    }

    private fun parseRoutes(raw: Any?, warnings: MutableList<String>, maxStudents: Int): List<BusRoute> {
        val rawList = coerceList(raw)
        if (rawList.isEmpty()) return emptyList()

        val cappedRoutes = if (rawList.size > BusContractCaps.MAX_ROUTES) {
            warnings += "routes exceeded cap (${rawList.size} > ${BusContractCaps.MAX_ROUTES}); clamped"
            rawList.take(BusContractCaps.MAX_ROUTES)
        } else {
            rawList
        }

        var remainingStops = BusContractCaps.MAX_STOPS_PER_BUS
        var remainingStudents = maxStudents
        val resultRoutes = mutableListOf<BusRoute>()

        for ((routeIdx, routeAny) in cappedRoutes.withIndex()) {
            val routeMap = coerceMap(routeAny)
            if (routeMap == null) {
                warnings += "Skipped malformed route at index $routeIdx"
                continue
            }
            val routeName = coerceString(routeMap["routeName"])?.takeIf { it.isNotEmpty() }
                ?: "Route ${routeIdx + 1}"
            val shift = parseShift(routeMap["shift"], warnings)

            val rawStops = coerceList(routeMap["stops"])
            val parsedStops = mutableListOf<BusStop>()
            var skippedStopsForCap = 0

            for ((stopIdx, stopAny) in rawStops.withIndex()) {
                if (remainingStops <= 0) {
                    skippedStopsForCap++
                    continue
                }
                val stopMap = coerceMap(stopAny)
                if (stopMap == null) {
                    warnings += "Skipped malformed stop at route $routeIdx index $stopIdx"
                    continue
                }
                val orderRaw = coerceInt(stopMap["order"])
                val order = if (orderRaw == null || orderRaw < 0) {
                    if (orderRaw != null && orderRaw < 0) {
                        warnings += "Negative stop order clamped"
                    }
                    stopIdx + 1
                } else {
                    orderRaw
                }
                val stopName = coerceString(stopMap["stopName"])?.takeIf { it.isNotEmpty() }
                    ?: "Stop $order"
                val plannedTime = sanitizePlannedTime(coerceString(stopMap["plannedTime"]), warnings)
                val rawLat = coerceFiniteDouble(stopMap["lat"])
                val rawLng = coerceFiniteDouble(stopMap["lng"])
                val (stopLat, stopLng) = when {
                    rawLat == null && rawLng == null -> null to null
                    rawLat != null && rawLng != null && rawLat in -90.0..90.0 && rawLng in -180.0..180.0 ->
                        rawLat to rawLng
                    else -> {
                        warnings += "Invalid coordinates on stop $order ignored"
                        null to null
                    }
                }

                val rawStudents = coerceList(stopMap["students"])
                val parsedStudents = mutableListOf<BusStudent>()
                var remainingInStop = BusContractCaps.MAX_STUDENTS_PER_STOP
                var skippedStudentsForCap = 0
                var skippedStudentsForStopCap = 0

                for ((studentIdx, studentAny) in rawStudents.withIndex()) {
                    if (remainingStudents <= 0) {
                        skippedStudentsForCap++
                        continue
                    }
                    if (remainingInStop <= 0) {
                        skippedStudentsForStopCap++
                        continue
                    }
                    val studentMap = coerceMap(studentAny)
                    if (studentMap == null) {
                        warnings += "Skipped malformed student at stop $stopIdx index $studentIdx"
                        continue
                    }
                    val childName = coerceString(studentMap["childName"]).orEmpty()
                    val childKey = coerceString(studentMap["childKey"])?.takeIf { it.isNotEmpty() }
                        ?: "student_${routeIdx}_${stopIdx}_${studentIdx}"
                    if (childName.isEmpty() && coerceString(studentMap["childKey"]).isNullOrEmpty()) {
                        warnings += "Skipped empty student entry at stop $stopIdx"
                        continue
                    }
                    val className = coerceString(studentMap["className"]).orEmpty()
                    val section = coerceString(studentMap["section"]).orEmpty()
                    val rollNo = coerceScalarAsString(studentMap["rollNo"])
                    val photoUrl = sanitizeHttpsUrl(coerceString(studentMap["photoUrl"]), warnings)
                    val guardianCountRaw = coerceInt(studentMap["guardianCount"])
                    val guardianCount = when {
                        guardianCountRaw == null -> null
                        guardianCountRaw < 0 -> {
                            warnings += "Negative guardianCount ignored"
                            null
                        }
                        else -> guardianCountRaw
                    }

                    parsedStudents += BusStudent(
                        childKey = childKey,
                        childName = childName.ifEmpty { "Student" },
                        className = className,
                        section = section,
                        rollNo = rollNo,
                        photoUrl = photoUrl,
                        guardianCount = guardianCount
                    )
                    remainingStudents--
                    remainingInStop--
                }

                if (skippedStudentsForStopCap > 0) {
                    warnings += "stop $order students exceeded cap (${BusContractCaps.MAX_STUDENTS_PER_STOP}); clamped $skippedStudentsForStopCap"
                }
                if (skippedStudentsForCap > 0) {
                    warnings += "students exceeded cap ($maxStudents); clamped $skippedStudentsForCap"
                }

                parsedStops += BusStop(
                    order = order,
                    stopName = stopName,
                    plannedTime = plannedTime,
                    students = parsedStudents,
                    lat = stopLat,
                    lng = stopLng
                )
                remainingStops--
            }

            if (skippedStopsForCap > 0) {
                warnings += "stops exceeded cap (${BusContractCaps.MAX_STOPS_PER_BUS}); clamped $skippedStopsForCap"
            }

            resultRoutes += BusRoute(
                routeName = routeName,
                shift = shift,
                stops = parsedStops.sortedBy { it.order }
            )
        }
        return resultRoutes
    }

    private fun parseShift(raw: Any?, warnings: MutableList<String>): RouteShift {
        val shiftStr = coerceString(raw)?.uppercase()
        return when (shiftStr) {
            null, "" -> RouteShift.BOTH
            "MORNING" -> RouteShift.MORNING
            "EVENING" -> RouteShift.EVENING
            "BOTH" -> RouteShift.BOTH
            else -> {
                warnings += "Unknown shift '$shiftStr'; defaulted to BOTH"
                RouteShift.BOTH
            }
        }
    }

    private fun parseVehicleChecks(raw: Any?, warnings: MutableList<String>): VehicleChecks? {
        val map = coerceMap(raw) ?: return null
        val insurance = sanitizeIsoDate(coerceString(map["insuranceExpiry"]), "insuranceExpiry", warnings)
        val fitness = sanitizeIsoDate(coerceString(map["fitnessExpiry"]), "fitnessExpiry", warnings)
        val puc = sanitizeIsoDate(coerceString(map["pucExpiry"]), "pucExpiry", warnings)
        val permit = sanitizeIsoDate(coerceString(map["permitExpiry"]), "permitExpiry", warnings)
        if (insurance == null && fitness == null && puc == null && permit == null) {
            return null
        }
        return VehicleChecks(
            insuranceExpiry = insurance,
            fitnessExpiry = fitness,
            pucExpiry = puc,
            permitExpiry = permit
        )
    }

    private fun parseChildKeys(
        raw: Any?,
        warnings: MutableList<String>,
        maxStudents: Int
    ): Pair<List<String>, Boolean> {
        val rawList = coerceList(raw)
        val cleaned = rawList.mapNotNull { coerceString(it)?.takeIf { s -> s.isNotBlank() } }.distinct()
        return if (cleaned.size > maxStudents) {
            warnings += "childKeys exceeded cap (${cleaned.size} > $maxStudents); clamped"
            cleaned.take(maxStudents) to true
        } else {
            cleaned to false
        }
    }

    private fun parseDriverChecks(raw: Any?, warnings: MutableList<String>): DriverChecks? {
        val map = coerceMap(raw) ?: return null
        val license = sanitizeIsoDate(coerceString(map["licenseExpiry"]), "licenseExpiry", warnings)
        val medical = sanitizeIsoDate(coerceString(map["medicalExpiry"]), "medicalExpiry", warnings)
        val police = sanitizeIsoDate(
            coerceString(map["policeVerificationExpiry"]),
            "policeVerificationExpiry",
            warnings
        )
        val training = sanitizeIsoDate(coerceString(map["trainingExpiry"]), "trainingExpiry", warnings)
        if (license == null && medical == null && police == null && training == null) {
            return null
        }
        return DriverChecks(
            licenseExpiry = license,
            medicalExpiry = medical,
            policeVerificationExpiry = police,
            trainingExpiry = training
        )
    }

    private fun sanitizeIsoDate(
        raw: String?,
        fieldName: String,
        warnings: MutableList<String>
    ): String? {
        if (raw.isNullOrBlank()) return null
        val parsed = IstDateClassifier.parseIsoDateOrNull(raw)
        if (parsed == null) {
            warnings += "Invalid ISO date for $fieldName"
            return null
        }
        return parsed.toIsoString()
    }

    private fun sanitizePlannedTime(raw: String?, warnings: MutableList<String>): String? {
        if (raw.isNullOrBlank()) return null
        val match = PLANNED_TIME_REGEX.matchEntire(raw.trim()) ?: run {
            warnings += "Invalid plannedTime '$raw'"
            return null
        }
        val hour = match.groupValues[1].toIntOrNull()
        val minute = match.groupValues[2].toIntOrNull()
        if (hour == null || minute == null || hour !in 0..23 || minute !in 0..59) {
            warnings += "Out-of-range plannedTime '$raw'"
            return null
        }
        return "${hour.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')}"
    }

    fun sanitizeHttpsUrl(raw: String?, warnings: MutableList<String>? = null): String? {
        val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return try {
            val uri = URI(trimmed)
            if (uri.scheme?.equals("https", ignoreCase = true) == true && !uri.host.isNullOrBlank()) {
                trimmed
            } else {
                warnings?.let { it += "Rejected non-https photoUrl" }
                null
            }
        } catch (_: Exception) {
            warnings?.let { it += "Malformed photoUrl ignored" }
            null
        }
    }

    private fun coerceString(value: Any?): String? = when (value) {
        is String -> value.trim()
        else -> null
    }

    private fun coerceScalarAsString(value: Any?): String? = when (value) {
        is String -> value.trim().takeIf { it.isNotEmpty() }
        is Number -> {
            val d = value.toDouble()
            if (d.isFinite() && d == d.toLong().toDouble()) value.toLong().toString()
            else value.toString()
        }
        else -> null
    }

    private fun coerceInt(value: Any?): Int? = when (value) {
        is Number -> {
            val d = value.toDouble()
            if (d.isFinite() && d >= Int.MIN_VALUE && d <= Int.MAX_VALUE) value.toInt() else null
        }
        is String -> value.trim().toIntOrNull()
        else -> null
    }

    private fun coerceFiniteDouble(value: Any?): Double? = when (value) {
        is Number -> value.toDouble().takeIf { it.isFinite() }
        is String -> value.trim().toDoubleOrNull()?.takeIf { it.isFinite() }
        else -> null
    }

    private fun coerceNonNegativeLong(
        value: Any?,
        fieldName: String,
        warnings: MutableList<String>
    ): Long? {
        val raw = when (value) {
            is Number -> {
                val d = value.toDouble()
                if (d.isFinite()) value.toLong() else null
            }
            is Timestamp -> value.toDate().time
            is String -> value.trim().toLongOrNull()
            else -> null
        } ?: run {
            if (value != null) warnings += "Invalid $fieldName ignored"
            return null
        }
        if (raw < 0L) {
            warnings += "Negative $fieldName ignored"
            return null
        }
        return raw
    }

    private fun coerceBoolean(value: Any?): Boolean? = when (value) {
        is Boolean -> value
        is String -> when (value.trim().lowercase()) {
            "true" -> true
            "false" -> false
            else -> null
        }
        else -> null
    }

    @Suppress("UNCHECKED_CAST")
    private fun coerceList(value: Any?): List<Any?> = when (value) {
        is List<*> -> value
        else -> emptyList()
    }

    @Suppress("UNCHECKED_CAST")
    private fun coerceMap(value: Any?): Map<String, Any?>? = when (value) {
        is Map<*, *> -> {
            val result = LinkedHashMap<String, Any?>()
            for ((k, v) in value) {
                if (k is String) result[k] = v
            }
            result
        }
        else -> null
    }
}
