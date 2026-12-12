package com.example.data

import com.example.domain.IstDateClassifier
import com.example.domain.LinkErrorCode
import com.example.domain.LinkErrorMapper
import com.example.domain.LinkFailure
import com.example.domain.LinkTokenParser
import com.example.domain.TimeProvider
import com.example.domain.TokenParseResult
import com.example.model.BusRoute
import com.example.model.BusStatus
import com.example.model.BusStop
import com.example.model.BusStudent
import com.example.model.BusSummary
import com.example.model.RouteShift
import com.example.model.VehicleChecks
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

class DemoBusDataSource(
    private val timeProvider: TimeProvider
) : BusDataSource {

    override val kind: DataSourceKind = DataSourceKind.DEMO

    private val demoBusState = MutableStateFlow<List<BusSummary>?>(null)

    private fun buildSampleBus(driverUid: String): BusSummary {
        val now = timeProvider.nowMs()
        val insuranceDate = IstDateClassifier.epochMsToIstDate(now + 180L * IstDateClassifier.MS_PER_DAY).toIsoString()
        val fitnessDate = IstDateClassifier.epochMsToIstDate(now + 18L * IstDateClassifier.MS_PER_DAY).toIsoString()
        val pucDate = IstDateClassifier.epochMsToIstDate(now - 4L * IstDateClassifier.MS_PER_DAY).toIsoString()
        val permitDate = IstDateClassifier.epochMsToIstDate(now + 95L * IstDateClassifier.MS_PER_DAY).toIsoString()

        return BusSummary(
            schemaVersion = 1,
            orgId = "demo_school_01",
            schoolId = "sch_greenfield",
            schoolDisplayName = "Greenfield Public School",
            busKey = DEMO_BUS_KEY,
            busName = "Bus 07 · Sunrise Express",
            busNumber = "UP16 AB 4092",
            driverUids = listOf(driverUid),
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

    val demoLiveStore: BusLiveStore = object : BusLiveStore {
        private val docs = LinkedHashMap<String, MutableMap<String, Any?>>()

        override suspend fun getLiveDoc(orgId: String, busKey: String): Map<String, Any?>? {
            return docs["$orgId/$busKey"]?.toMap()
        }

        override suspend fun setStartDoc(orgId: String, busKey: String, fields: Map<String, Any>) {
            docs["$orgId/$busKey"] = LinkedHashMap<String, Any?>(fields)
        }

        override suspend fun updatePingDoc(orgId: String, busKey: String, fields: Map<String, Any>) {
            val current = docs.getOrPut("$orgId/$busKey") { LinkedHashMap() }
            for ((k, v) in fields) {
                current[k] = v
            }
        }

        override suspend fun updateEndDoc(orgId: String, busKey: String, fields: Map<String, Any>) {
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

    override fun observeDriverBuses(uid: String): Flow<BusSyncEvent> {
        if (demoBusState.value == null) {
            demoBusState.value = listOf(buildSampleBus(uid))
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
                    demoBusState.value = listOf(sample)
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
        const val DEMO_SAMPLE_TOKEN = "demo_school_01~DEMO2345"
    }
}
