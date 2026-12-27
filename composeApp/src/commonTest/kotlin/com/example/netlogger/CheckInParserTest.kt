package com.example.netlogger

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class CheckInParserTest {

    private fun parse(text: String, ignore: Set<String> = emptySet()): HeardCheckIn {
        val r = CheckInParser.parse(listOf(text), ignore)
        assertNotNull(r, "expected a call sign in: $text")
        return r
    }

    @Test
    fun nameLocationPower() {
        val r = parse("kilo one alpha bravo charlie matt north adams battery")
        assertEquals(listOf("K1ABC"), r.callsigns)
        assertEquals("Matt", r.name)
        assertEquals("North Adams", r.location)
        assertEquals(Power.BATTERY, r.power)
        assertEquals("", r.notes)
    }

    @Test
    fun markerWords() {
        val r = parse("this is w one x y z my name is john in pittsfield commercial power")
        assertEquals(listOf("W1XYZ"), r.callsigns)
        assertEquals("John", r.name)
        assertEquals("Pittsfield", r.location)
        assertEquals(Power.COMMERCIAL, r.power)
    }

    @Test
    fun ignoresNetControlsOwnCall() {
        val r = parse("K1VN this is KB1XYZ steve lanesborough on battery power", setOf("K1VN"))
        assertEquals(listOf("KB1XYZ"), r.callsigns)
        assertEquals("Steve", r.name)
        assertEquals("Lanesborough", r.location)
        assertEquals(Power.BATTERY, r.power)
    }

    @Test
    fun noTraffic() {
        val r = parse("n1abc checking in no traffic")
        assertEquals("", r.name)
        assertEquals("", r.location)
        assertEquals("no traffic", r.notes)
    }

    @Test
    fun withTraffic() {
        val r = parse("k1abc matt in north adams with traffic")
        assertEquals("Matt", r.name)
        assertEquals("North Adams", r.location)
        assertEquals("traffic", r.notes)
    }

    @Test
    fun callsignOnly() {
        val r = parse("kilo one alpha bravo charlie")
        assertEquals(listOf("K1ABC"), r.callsigns)
        assertEquals("", r.name)
        assertEquals(Power.UNSPECIFIED, r.power)
    }

    @Test
    fun noCallsignOrOnlyIgnoredOne() {
        assertNull(CheckInParser.parse(listOf("good morning everyone")))
        assertNull(CheckInParser.parse(listOf("this is k1vn net control"), setOf("K1VN")))
    }

    @Test
    fun usesAlternativeThatHasACallsign() {
        val r = CheckInParser.parse(listOf("hello there", "kilo one alpha bravo charlie matt"))
        assertEquals(listOf("K1ABC"), r?.callsigns)
    }

    @Test
    fun twoStations() {
        val r = parse("k1abc and w1xyz checking in")
        assertEquals(listOf("K1ABC", "W1XYZ"), r.callsigns)
    }

    @Test
    fun letterNamesAreUsedWhenNothingElseMatches() {
        assertEquals(listOf("K1VN"), CheckInParser.parse(listOf("kay one vee en"))?.callsigns)
        assertEquals(listOf("W1CT"), CheckInParser.parse(listOf("double you one see tee"))?.callsigns)
        assertEquals(listOf("K1VN"), CheckInParser.parse(listOf("k one v n"))?.callsigns)
    }
}
