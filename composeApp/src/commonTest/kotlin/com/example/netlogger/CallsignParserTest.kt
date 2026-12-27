package com.example.netlogger

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CallsignParserTest {

    @Test
    fun phonetics() {
        assertEquals(listOf("K1FFK"), CallsignParser.callsigns("this is kilo one foxtrot foxtrot kilo"))
    }

    @Test
    fun twoLetterPrefix() {
        assertEquals(listOf("W1ABC"), CallsignParser.callsigns("whiskey one alpha bravo charlie"))
        assertEquals(listOf("KB1XYZ"), CallsignParser.callsigns("kilo bravo one x-ray yankee zulu"))
    }

    @Test
    fun spelledOut() {
        assertEquals(listOf("K1FFK"), CallsignParser.callsigns("k 1 f f k"))
    }

    @Test
    fun alreadyWritten() {
        assertEquals(listOf("N1ABC"), CallsignParser.callsigns("N1ABC checking in on battery"))
    }

    @Test
    fun noCallsign() {
        assertEquals(emptyList(), CallsignParser.callsigns("good morning everyone"))
        assertNull(CallsignParser.firstCallsign(listOf("good morning", "hello there")))
    }

    @Test
    fun usesAlternatives() {
        assertEquals("K1FFK", CallsignParser.firstCallsign(listOf("hello", "kilo one foxtrot foxtrot kilo")))
    }

    @Test
    fun power() {
        assertEquals(Power.BATTERY, CallsignParser.power("kilo one foxtrot foxtrot kilo battery"))
        assertEquals(Power.COMMERCIAL, CallsignParser.power("commercial power"))
        assertEquals(Power.UNSPECIFIED, CallsignParser.power("kilo one foxtrot foxtrot kilo"))
    }

    @Test
    fun locatesWordPositions() {
        val tokens = CallsignParser.tokenize("this is kilo one foxtrot foxtrot kilo matt")
        val hit = CallsignParser.locate(tokens).single()
        assertEquals("K1FFK", hit.callsign)
        assertEquals(2..6, hit.tokens)
    }

    @Test
    fun titleCase() {
        assertEquals("North Adams Massachusetts", CallsignParser.titleCase("north adams massachusetts"))
    }

    @Test
    fun xRaySpokenAsTwoWords() {
        assertEquals(listOf("N1XWS"), CallsignParser.callsigns("november one x ray whiskey sierra"))
        assertEquals(listOf("N1XWS"), CallsignParser.callsigns("november one x-ray whiskey sierra"))
    }
}
