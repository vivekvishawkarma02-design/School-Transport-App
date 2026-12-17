package com.example.data

import com.example.domain.IstDateClassifier
import com.example.domain.LinkErrorCode
import com.example.domain.LinkErrorMapper
import com.example.domain.LinkFailure
import com.example.domain.LinkTokenParser
import com.example.domain.TimeProvider
import com.example.domain.TokenParseResult
import com.example.domain.VehiclePlan
import com.example.model.BusRoute
import com.example.model.BusStatus
import com.example.model.BusStop
import com.example.model.BusStudent
import com.example.model.BusSummary
import com.example.model.DriverChecks
import com.example.model.RouteShift
import com.example.model.VehicleChecks
import com.example.model.VehicleTier
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

class DemoBusDataSource(
    private val timeProvider: TimeProvider,
    private val isMembershipRemovedProvider: () -> Boolean = { DemoAccessSimulation.isRemoved() }
) : BusDataSource {

    private fun throwIfDemoAccessRemoved() {
        if (isMembershipRemovedProvider()) {
            throw FirebaseFirestoreException(
                "Demo simulated PERMISSION_DENIED",
                FirebaseFirestoreException.Code.PERMISSION_DENIED
            )
        }
    }

    override val kind: DataSourceKind = DataSourceKind.DEMO

    private val demoBusState = MutableStateFlow<List<BusSummary>?>(null)

    private fun buildSampleBus(driverUid: String): BusSummary {
        val now = timeProvider.nowMs()
        val insuranceDate = IstDateClassifier.epochMsToIstDate(now + 180L * IstDateClassifier.MS_PER_DAY).toIsoString()
        val fitnessDate = IstDateClassifier.epochMsToIstDate(now + 18L * IstDateClassifier.MS_PER_DAY).toIsoString()
        val pucDate = IstDateClassifier.epochMsToIstDate(now - 4L * IstDateClassifier.MS_PER_DAY).toIsoString()
        val permitDate = IstDateClassifier.epochMsToIstDate(now + 95L * IstDateClassifier.MS_PER_DAY).toIsoString()

        val licenseDate = IstDateClassifier.epochMsToIstDate(now + 240L * IstDateClassifier.MS_PER_DAY).toIsoString()
        val medicalDate = IstDateClassifier.epochMsToIstDate(now + 12L * IstDateClassifier.MS_PER_DAY).toIsoString()
        val policeDate = IstDateClassifier.epochMsToIstDate(now + 110L * IstDateClassifier.MS_PER_DAY).toIsoString()
        val trainingDate = IstDateClassifier.epochMsToIstDate(now + 150L * IstDateClassifier.MS_PER_DAY).toIsoString()

        val allChildKeys = listOf(
            "st_01", "st_02", "st_03", "st_04", "st_05",
            "st_06", "st_07", "st_08", "st_09", "st_10"
        )

        return BusSummary(
            schemaVersion = 1,
            orgId = "demo_school_01",
            schoolId = "sch_greenfield",
            schoolDisplayName = "Greenfield Public School",
            busKey = DEMO_BUS_KEY,
            busName = "Bus 07 · Sunrise Express",
            busNumber = "UP16 AB 4092",
            driverUids = listOf(driverUid),
            childKeys = allChildKeys,
            hasExplicitChildKeys = true,
            status = BusStatus.ACTIVE,
            updatedAtMs = now - 25 * 60_000L,
            publishedAtMs = now - 30 * 60_000L,
            summaryHash = "demo_v1_4092",
            truncated = false,
            lastLinkCode = "DEMO2026",
            vehicleChecks = VehicleChecks(
                insuranceExpiry = insuranceDate,
                fitnessExpiry = fitnessDate,
                pucExpiry = pucDate,
                permitExpiry = permitDate
            ),
            driverChecks = DriverChecks(
                licenseExpiry = licenseDate,
                medicalExpiry = medicalDate,
                policeVerificationExpiry = policeDate,
                trainingExpiry = trainingDate
            ),
            vehiclePlan = VehiclePlan(
                tier = VehicleTier.PAID,
                hasExplicitTier = true,
                planSource = "PAID",
                validUntilMs = now + 30L * IstDateClassifier.MS_PER_DAY,
                graceUntilMs = now + 33L * IstDateClassifier.MS_PER_DAY,
                maxVehicles = 1,
                activePaidVehicles = 1,
                vehicleRank = 1,
                planUpdatedAtMs = now - 60_000L
            ),
            routes = listOf(
                BusRoute(
                    routeName = "Sector 62 → School Gate",
                    shift = RouteShift.MORNING,
                    stops = listOf(
                        BusStop(
                            order = 1,
                            stopName = "Sector 62 Metro Chowk",
                            plannedTime = "07:10",
                            students = listOf(
                                BusStudent("st_01", "Aarav Sharma", "Class 4", "A", "12"),
                                BusStudent("st_02", "Ananya Verma", "Class 6", "B", "04"),
                                BusStudent("st_03", "Kabir Nair", "Class 2", "A", "19")
                            ),
                            lat = 28.6279,
                            lng = 77.3649
                        ),
                        BusStop(
                            order = 2,
                            stopName = "Indirapuram Shakti Khand 2",
                            plannedTime = "07:22",
                            students = listOf(
                                BusStudent("st_04", "Diya Gupta", "Class 5", "C", "08"),
                                BusStudent("st_05", "Rohan Yadav", "Class 8", "A", "21"),
                                BusStudent("st_06", "Meera Joshi", "Class 3", "B", "15")
                            ),
                            lat = 28.6422,
                            lng = 77.3595
                        ),
                        BusStop(
                            order = 3,
                            stopName = "Vasundhara Sector 11 Gate",
                            plannedTime = "07:35",
                            students = listOf(
                                BusStudent("st_07", "Vihaan Mishra", "Class 7", "A", "11"),
                                BusStudent("st_08", "Saanvi Patel", "Class 1", "B", "02")
                            ),
                            lat = 28.6594,
                            lng = 77.3632
                        ),
                        BusStop(
                            order = 4,
                            stopName = "Vaishali Main Market",
                            plannedTime = "07:48",
                            students = listOf(
                                BusStudent("st_09", "Aditya Singh", "Class 9", "B", "27"),
                                BusStudent("st_10", "Priya Chauhan", "Class 6", "A", "14")
                            ),
                            lat = 28.6499,
                            lng = 77.3398
                        ),
                        BusStop(
                            order = 5,
                            stopName = "Greenfield School Gate",
                            plannedTime = "08:05",
                            students = emptyList(),
                            lat = 28.6368,
                            lng = 77.3320
                        )
                    )
                ),
                BusRoute(
                    routeName = "School Gate → Sector 62",
                    shift = RouteShift.EVENING,
                    stops = listOf(
                        BusStop(
                            order = 1,
                            stopName = "Greenfield School Gate",
                            plannedTime = "14:15",
                            students = listOf(
                                BusStudent("st_01", "Aarav Sharma", "Class 4", "A", "12"),
                                BusStudent("st_02", "Ananya Verma", "Class 6", "B", "04"),
                                BusStudent("st_04", "Diya Gupta", "Class 5", "C", "08")
                            ),
                            lat = 28.6368,
                            lng = 77.3320
                        ),
                        BusStop(
                            order = 2,
                            stopName = "Vaishali Main Market",
                            plannedTime = "14:32",
                            students = listOf(
                                BusStudent("st_09", "Aditya Singh", "Class 9", "B", "27"),
                                BusStudent("st_10", "Priya Chauhan", "Class 6", "A", "14")
                            ),
                            lat = 28.6499,
                            lng = 77.3398
                        ),
                        BusStop(
                            order = 3,
                            stopName = "Sector 62 Metro Chowk",
                            plannedTime = "14:55",
                            students = listOf(
                                BusStudent("st_03", "Kabir Nair", "Class 2", "A", "19")
                            ),
                            lat = 28.6279,
                            lng = 77.3649
                        )
                    )
                )
            )
        )
    }

    private fun buildDemoBusFleet(driverUid: String): List<BusSummary> {
        val now = timeProvider.nowMs()
        val paidBus = buildSampleBus(driverUid)
        val morningStops = paidBus.routes.first().stops
        val freeBus = paidBus.copy(
            busKey = DEMO_FREE_BUS_KEY,
            busName = "Bus 08 · Horizon Shuttle",
            busNumber = "UP16 CD 2104",
            lastLinkCode = "DEMOFR08",
            vehiclePlan = VehiclePlan(
                tier = VehicleTier.FREE,
                hasExplicitTier = true,
                planSource = "FREE",
                maxVehicles = 1,
                activePaidVehicles = 1,
                vehicleRank = 1,
                planUpdatedAtMs = now - 60_000L
            ),
            routes = listOf(
                BusRoute(
                    routeName = "Noida Ext → School Gate",
                    shift = RouteShift.MORNING,
                    stops = morningStops.take(4)
                )
            )
        )
        val overLimitBus = paidBus.copy(
            busKey = DEMO_OVER_LIMIT_BUS_KEY,
            busName = "Bus 09 · Valley Cruiser",
            busNumber = "UP16 EF 7781",
            lastLinkCode = "DEMOOL09",
            vehiclePlan = VehiclePlan(
                tier = VehicleTier.OVER_LIMIT,
                hasExplicitTier = true,
                planSource = "PAID",
                validUntilMs = now + 20L * IstDateClassifier.MS_PER_DAY,
                graceUntilMs = now + 23L * IstDateClassifier.MS_PER_DAY,
                maxVehicles = 1,
                activePaidVehicles = 1,
                vehicleRank = 2,
                planUpdatedAtMs = now - 60_000L
            ),
            routes = listOf(
                BusRoute(
                    routeName = "Kaushambi → School Gate",
                    shift = RouteShift.MORNING,
                    stops = morningStops.take(3)
                )
            )
        )
        val expiredBus = paidBus.copy(
            busKey = DEMO_EXPIRED_BUS_KEY,
            busName = "Bus 10 · Meadow Van",
            busNumber = "UP16 GH 5520",
            lastLinkCode = "DEMOEX10",
            vehiclePlan = VehiclePlan(
                tier = VehicleTier.PAID,
                hasExplicitTier = true,
                planSource = "TRIAL",
                validUntilMs = now - 4L * IstDateClassifier.MS_PER_DAY,
                graceUntilMs = now - 1L * IstDateClassifier.MS_PER_DAY,
                maxVehicles = 2,
                activePaidVehicles = 2,
                vehicleRank = 1,
                planUpdatedAtMs = now - 60_000L
            ),
            routes = listOf(
                BusRoute(
                    routeName = "Crossings → School Gate",
                    shift = RouteShift.MORNING,
                    stops = morningStops.take(3)
                )
            )
        )
        return listOf(paidBus, freeBus, overLimitBus, expiredBus)
    }

    val demoLiveStore: BusLiveStore = object : BusLiveStore {
        private val docs = LinkedHashMap<String, MutableMap<String, Any?>>()

        override suspend fun getLiveDoc(orgId: String, busKey: String): Map<String, Any?>? {
            return docs["$orgId/$busKey"]?.toMap()
        }

        override suspend fun setStartDoc(orgId: String, busKey: String, fields: Map<String, Any>) {
            throwIfDemoAccessRemoved()
            docs["$orgId/$busKey"] = LinkedHashMap<String, Any?>(fields)
        }

        override suspend fun updatePingDoc(orgId: String, busKey: String, fields: Map<String, Any>) {
            throwIfDemoAccessRemoved()
            val current = docs.getOrPut("$orgId/$busKey") { LinkedHashMap() }
            for ((k, v) in fields) {
                if (v is String || v is Number || v is Boolean || k == "serverTime") {
                    current[k] = v
                } else {
                    current.remove(k)
                }
            }
        }

        override suspend fun updateEndDoc(orgId: String, busKey: String, fields: Map<String, Any>) {
            throwIfDemoAccessRemoved()
            val current = docs.getOrPut("$orgId/$busKey") { LinkedHashMap() }
            for ((k, v) in fields) {
                if (v is String || v is Number || v is Boolean) {
                    current[k] = v
                } else {
                    current.remove(k)
                }
            }
        }
    }

    val demoChildBusStatusStore: ChildBusStatusStore = object : ChildBusStatusStore {
        private val docs = LinkedHashMap<String, MutableMap<String, Any?>>()

        override suspend fun fetchBusDateRecords(
            orgId: String,
            busKey: String,
            dateIso: String
        ): List<Pair<String, Map<String, Any?>>> {
            val prefix = "$orgId/"
            return docs.entries
                .filter { (key, data) ->
                    key.startsWith(prefix) &&
                        data["busKey"] == busKey &&
                        data["date"] == dateIso
                }
                .map { (key, data) -> key.removePrefix(prefix) to data.toMap() }
        }

        override suspend fun getSingleDoc(orgId: String, docId: String): Map<String, Any?>? =
            docs["$orgId/$docId"]?.toMap()

        override suspend fun createDoc(orgId: String, docId: String, fields: Map<String, Any>) {
            throwIfDemoAccessRemoved()
            docs["$orgId/$docId"] = LinkedHashMap<String, Any?>(fields)
        }

        override suspend fun updateDoc(orgId: String, docId: String, fields: Map<String, Any>) {
            throwIfDemoAccessRemoved()
            val current = docs.getOrPut("$orgId/$docId") { LinkedHashMap() }
            for ((k, v) in fields) {
                if (v is String || v is Number || v is Boolean) {
                    current[k] = v
                } else {
                    current.remove(k)
                }
            }
        }
    }

    val demoBusTripStore: BusTripStore = object : BusTripStore {
        private val docs = LinkedHashMap<String, MutableMap<String, Any?>>()
        private var seeded = false

        private fun ensureSeeded(orgId: String, busKey: String) {
            if (seeded) return
            seeded = true
            val now = timeProvider.nowMs()
            val yesterdayMs = now - IstDateClassifier.MS_PER_DAY
            val twoDaysAgoMs = now - 2L * IstDateClassifier.MS_PER_DAY
            val yesterdayIso = IstDateClassifier.epochMsToIstDate(yesterdayMs).toIsoString()
            val twoDaysAgoIso = IstDateClassifier.epochMsToIstDate(twoDaysAgoMs).toIsoString()

            val trip1Id = "DEMO9012ABCD"
            docs["$orgId/${busKey}_$trip1Id"] = linkedMapOf(
                "schemaVersion" to 1,
                "orgId" to orgId,
                "busKey" to busKey,
                "tripId" to trip1Id,
                "driverUid" to "demo_driver_01",
                "shift" to "MORNING",
                "date" to yesterdayIso,
                "startedAtMs" to (yesterdayMs - 52 * 60_000L),
                "endedAtMs" to (yesterdayMs - 4 * 60_000L),
                "endedBy" to "DRIVER",
                "distanceKm" to 14.2,
                "pingsSent" to 38,
                "stopsReached" to listOf(
                    mapOf("order" to 1, "arrivedAtMs" to (yesterdayMs - 50 * 60_000L), "departedAtMs" to (yesterdayMs - 48 * 60_000L)),
                    mapOf("order" to 2, "arrivedAtMs" to (yesterdayMs - 39 * 60_000L), "departedAtMs" to (yesterdayMs - 37 * 60_000L)),
                    mapOf("order" to 3, "arrivedAtMs" to (yesterdayMs - 28 * 60_000L), "departedAtMs" to (yesterdayMs - 26 * 60_000L)),
                    mapOf("order" to 5, "arrivedAtMs" to (yesterdayMs - 6 * 60_000L))
                ),
                "boardedCount" to 9,
                "droppedCount" to 9,
                "absentCount" to 1,
                "expireAtMs" to IstDateClassifier.expireAtMsFromEpochPlusDays(yesterdayMs, 8)
            )

            val trip2Id = "DEMO7788EFGH"
            docs["$orgId/${busKey}_$trip2Id"] = linkedMapOf(
                "schemaVersion" to 1,
                "orgId" to orgId,
                "busKey" to busKey,
                "tripId" to trip2Id,
                "driverUid" to "demo_driver_01",
                "shift" to "EVENING",
                "date" to twoDaysAgoIso,
                "startedAtMs" to (twoDaysAgoMs - 44 * 60_000L),
                "endedAtMs" to (twoDaysAgoMs - 3 * 60_000L),
                "endedBy" to "DRIVER",
                "distanceKm" to 12.8,
                "pingsSent" to 31,
                "stopsReached" to listOf(
                    mapOf("order" to 1, "arrivedAtMs" to (twoDaysAgoMs - 42 * 60_000L), "departedAtMs" to (twoDaysAgoMs - 39 * 60_000L)),
                    mapOf("order" to 2, "arrivedAtMs" to (twoDaysAgoMs - 24 * 60_000L), "departedAtMs" to (twoDaysAgoMs - 21 * 60_000L)),
                    mapOf("order" to 3, "arrivedAtMs" to (twoDaysAgoMs - 5 * 60_000L))
                ),
                "boardedCount" to 6,
                "droppedCount" to 6,
                "absentCount" to 0,
                "expireAtMs" to IstDateClassifier.expireAtMsFromEpochPlusDays(twoDaysAgoMs, 8)
            )
        }

        override suspend fun createTripSummary(orgId: String, docId: String, fields: Map<String, Any>) {
            throwIfDemoAccessRemoved()
            ensureSeeded(orgId, (fields["busKey"] as? String) ?: DEMO_BUS_KEY)
            docs["$orgId/$docId"] = LinkedHashMap<String, Any?>(fields)
        }

        override suspend fun fetchRecentTrips(
            orgId: String,
            busKey: String,
            cutoffDateIso: String
        ): List<Pair<String, Map<String, Any?>>> {
            ensureSeeded(orgId, busKey)
            val prefix = "$orgId/"
            return docs.entries
                .filter { (key, data) ->
                    key.startsWith(prefix) &&
                        data["busKey"] == busKey &&
                        ((data["date"] as? String) ?: "") >= cutoffDateIso
                }
                .map { (key, data) -> key.removePrefix(prefix) to data.toMap() }
        }
    }

    override fun observeDriverBuses(uid: String): Flow<BusSyncEvent> {
        if (demoBusState.value == null) {
            demoBusState.value = buildDemoBusFleet(uid)
        }
        return demoBusState.map { list ->
            val active = (list ?: emptyList()).filter { uid in it.driverUids }
            BusSyncEvent(
                buses = active,
                isFromCache = false,
                approxPayloadBytes = active.size * 2480,
                parseWarnings = emptyList(),
                receivedAtMs = timeProvider.nowMs()
            )
        }
    }

    fun demoLink(rawInput: String, uid: String): Result<String> {
        if (isMembershipRemovedProvider()) {
            return Result.failure(DemoLinkException(LinkErrorMapper.fromLinkStatus(LinkErrorCode.NO_ACTIVE_DRIVER_MEMBERSHIP)))
        }
        return when (val parsed = LinkTokenParser.parse(rawInput)) {
            is TokenParseResult.Valid -> {
                val current = demoBusState.value.orEmpty()
                val alreadyLinked = current.any { it.busKey == DEMO_BUS_KEY && uid in it.driverUids }
                if (alreadyLinked && parsed.orgId == "demo_school_01") {
                    Result.failure(DemoLinkException(LinkErrorMapper.fromLinkStatus(LinkErrorCode.ALREADY_LINKED)))
                } else {
                    val sample = buildSampleBus(uid).copy(
                        orgId = parsed.orgId,
                        lastLinkCode = parsed.code
                    )
                    demoBusState.value = buildDemoBusFleet(uid).map {
                        if (it.busKey == DEMO_BUS_KEY) sample else it.copy(orgId = parsed.orgId)
                    }
                    Result.success(sample.busKey)
                }
            }
            else -> Result.failure(DemoLinkException(LinkErrorMapper.fromTokenError(parsed)))
        }
    }

    fun demoUnlink(busKey: String) {
        demoBusState.value = demoBusState.value.orEmpty().filterNot { it.busKey == busKey }
    }

    fun resetDemo() {
        demoBusState.value = null
    }

    class DemoLinkException(val failure: LinkFailure) : Exception(failure.messageEn)

    companion object {
        const val DEMO_BUS_KEY = "bus_07_sunrise"
        const val DEMO_FREE_BUS_KEY = "bus_08_horizon"
        const val DEMO_OVER_LIMIT_BUS_KEY = "bus_09_valley"
        const val DEMO_EXPIRED_BUS_KEY = "bus_10_meadow"
        const val DEMO_SAMPLE_TOKEN = "demo_school_01~DEMO2345"
    }
}
