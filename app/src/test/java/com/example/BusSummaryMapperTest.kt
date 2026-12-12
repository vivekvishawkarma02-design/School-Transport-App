package com.example

import com.example.domain.BusSummaryMapper
import com.example.model.BusContractCaps
import com.example.model.BusStatus
import com.example.model.RouteShift
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BusSummaryMapperTest {

    @Suppress("UNCHECKED_CAST")
    private fun loadFixtureAsMap(name: String): Map<String, Any?> {
        val stream = javaClass.classLoader!!.getResourceAsStream("fixtures/$name")
            ?: error("Missing fixture: fixtures/$name")
        val jsonText = stream.bufferedReader().use { it.readText() }
        return PureJsonParser(jsonText).parseValue() as Map<String, Any?>
    }

    private class PureJsonParser(private val src: String) {
        private var pos = 0

        fun parseValue(): Any? {
            skipWs()
            if (pos >= src.length) error("Unexpected EOF")
            return when (val ch = src[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't' -> expectLiteral("true", true)
                'f' -> expectLiteral("false", false)
                'n' -> expectLiteral("null", null)
                '-', in '0'..'9' -> parseNumber()
                else -> error("Unexpected char '$ch' at $pos")
            }
        }

        private fun parseObject(): Map<String, Any?> {
            pos++ // {
            val map = LinkedHashMap<String, Any?>()
            skipWs()
            if (pos < src.length && src[pos] == '}') {
                pos++
                return map
            }
            while (true) {
                skipWs()
                val key = parseString()
                skipWs()
                require(pos < src.length && src[pos] == ':') { "Expected ':' at $pos" }
                pos++
                map[key] = parseValue()
                skipWs()
                if (pos < src.length && src[pos] == ',') {
                    pos++
                } else {
                    require(pos < src.length && src[pos] == '}') { "Expected '}' at $pos" }
                    pos++
                    return map
                }
            }
        }

        private fun parseArray(): List<Any?> {
            pos++ // [
            val list = ArrayList<Any?>()
            skipWs()
            if (pos < src.length && src[pos] == ']') {
                pos++
                return list
            }
            while (true) {
                list.add(parseValue())
                skipWs()
                if (pos < src.length && src[pos] == ',') {
                    pos++
                } else {
                    require(pos < src.length && src[pos] == ']') { "Expected ']' at $pos" }
                    pos++
                    return list
                }
            }
        }

        private fun parseString(): String {
            require(src[pos] == '"')
            pos++
            val sb = StringBuilder()
            while (pos < src.length) {
                val c = src[pos++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        val esc = src[pos++]
                        when (esc) {
                            '"', '\\', '/' -> sb.append(esc)
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                val hex = src.substring(pos, pos + 4)
                                sb.append(hex.toInt(16).toChar())
                                pos += 4
                            }
                            else -> sb.append(esc)
                        }
                    }
                    else -> sb.append(c)
                }
            }
            error("Unterminated string")
        }

        private fun parseNumber(): Number {
            val start = pos
            if (src[pos] == '-') pos++
            while (pos < src.length && src[pos] in '0'..'9') pos++
            var isFloat = false
            if (pos < src.length && src[pos] == '.') {
                isFloat = true
                pos++
                while (pos < src.length && src[pos] in '0'..'9') pos++
            }
            if (pos < src.length && (src[pos] == 'e' || src[pos] == 'E')) {
                isFloat = true
                pos++
                if (pos < src.length && (src[pos] == '+' || src[pos] == '-')) pos++
                while (pos < src.length && src[pos] in '0'..'9') pos++
            }
            val raw = src.substring(start, pos)
            return if (isFloat) raw.toDouble() else raw.toLong()
        }

        private fun <T> expectLiteral(lit: String, value: T): T {
            require(src.startsWith(lit, pos)) { "Expected $lit at $pos" }
            pos += lit.length
            return value
        }

        private fun skipWs() {
            while (pos < src.length && src[pos] in charArrayOf(' ', '\t', '\n', '\r')) pos++
        }
    }

    @Test
    fun `maps minimal fixture cleanly with no warnings`() {
        val raw = loadFixtureAsMap("bus_summary_minimal.json")
        val res = BusSummaryMapper.map("bus_min_1", raw)
        assertTrue("Expected no warnings, got ${res.warnings}", res.warnings.isEmpty())
        assertEquals("org_minimal_01", res.bus.orgId)
        assertEquals("Sunrise Academy", res.bus.schoolDisplayName)
        assertEquals(BusStatus.ACTIVE, res.bus.status)
        assertEquals(1, res.bus.routes.size)
        assertEquals(1, res.bus.totalStops)
        assertEquals(1, res.bus.totalStudents)
        assertNull(res.bus.vehicleChecks)
    }

    @Test
    fun `maps full caps fixture exactly at 2 routes 40 stops 60 students`() {
        val raw = loadFixtureAsMap("bus_summary_full_caps.json")
        val res = BusSummaryMapper.map("bus_caps_09", raw)
        assertTrue("Expected no warnings, got ${res.warnings}", res.warnings.isEmpty())
        assertEquals(BusContractCaps.MAX_DRIVER_UIDS, res.bus.driverUids.size)
        assertEquals(BusContractCaps.MAX_ROUTES, res.bus.routes.size)
        assertEquals(BusContractCaps.MAX_STOPS_PER_BUS, res.bus.totalStops)
        assertEquals(BusContractCaps.MAX_STUDENTS_PER_BUS, res.bus.totalStudents)
        assertEquals("https://cdn.example.com/p1.jpg", res.bus.routes[0].stops[0].students[0].photoUrl)
        assertEquals("2027-06-15", res.bus.vehicleChecks?.insuranceExpiry)
    }

    @Test
    fun `maps hostile garbage fixture safely without throwing and enforces caps and sanitization`() {
        val raw = loadFixtureAsMap("bus_summary_garbage.json")
        val res = BusSummaryMapper.map("fallback_doc_id", raw, fallbackOrgId = "fallback_org")
        val bus = res.bus
        assertEquals("fallback_doc_id", bus.busKey)
        assertEquals("fallback_org", bus.orgId)
        assertEquals(BusContractCaps.MAX_DRIVER_UIDS, bus.driverUids.size)
        assertEquals(BusContractCaps.MAX_ROUTES, bus.routes.size)
        assertEquals(BusStatus.UNKNOWN, bus.status)
        assertNull(bus.updatedAtMs)
        assertNull(bus.publishedAtMs)
        assertEquals(RouteShift.BOTH, bus.routes[0].shift)
        // Bad plannedTime and bad dates rejected
        assertNull(bus.routes[0].stops[0].plannedTime)
        assertNull(bus.vehicleChecks?.insuranceExpiry)
        assertNull(bus.vehicleChecks?.fitnessExpiry)
        assertEquals("2027-01-15", bus.vehicleChecks?.pucExpiry)
        // Non-https photoUrl rejected
        assertNull(bus.routes[0].stops[0].students[0].photoUrl)
        assertNull(bus.routes[0].stops[0].students[1].photoUrl)
        assertNull(bus.routes[0].stops[0].students[0].guardianCount)
        assertEquals("42", bus.routes[0].stops[0].students[0].rollNo)
        assertTrue(res.warnings.isNotEmpty())
    }

    @Test
    fun `clamps oversized stops and students across routes to contract caps`() {
        val manyStudents = (1..45).map { idx ->
            mapOf("childKey" to "c_$idx", "childName" to "Child $idx", "className" to "1", "section" to "A")
        }
        val manyStops1 = (1..25).map { idx ->
            mapOf("order" to idx, "stopName" to "S1_$idx", "students" to if (idx == 1) manyStudents else emptyList())
        }
        val manyStops2 = (1..25).map { idx ->
            mapOf("order" to idx, "stopName" to "S2_$idx", "students" to if (idx == 1) manyStudents else emptyList())
        }
        val raw = mapOf(
            "routes" to listOf(
                mapOf("routeName" to "R1", "shift" to "MORNING", "stops" to manyStops1),
                mapOf("routeName" to "R2", "shift" to "EVENING", "stops" to manyStops2),
                mapOf("routeName" to "R3", "shift" to "BOTH", "stops" to manyStops2)
            )
        )
        val res = BusSummaryMapper.map("bus_oversize", raw)
        assertEquals(BusContractCaps.MAX_ROUTES, res.bus.routes.size)
        assertEquals(BusContractCaps.MAX_STOPS_PER_BUS, res.bus.totalStops)
        assertEquals(BusContractCaps.MAX_STUDENTS_PER_BUS, res.bus.totalStudents)
        assertTrue(res.warnings.isNotEmpty())
    }
}
