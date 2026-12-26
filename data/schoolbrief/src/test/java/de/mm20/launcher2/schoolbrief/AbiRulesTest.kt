package de.mm20.launcher2.schoolbrief

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Round 42: the forecast's numbers; all values here are invented. */
class AbiRulesTest {
    @Test
    fun officialSteps() {
        // The official table: 823 to 900 = 1,0; 822 to 805 = 1,1; ... 300 = 4,0.
        assertEquals(1.0, AbiRules.grade(900), 0.0)
        assertEquals(1.0, AbiRules.grade(823), 0.0)
        assertEquals(1.1, AbiRules.grade(822), 0.0)
        assertEquals(1.1, AbiRules.grade(805), 0.0)
        assertEquals(1.2, AbiRules.grade(804), 0.0)
        assertEquals(2.0, AbiRules.grade(654), 0.0)
        assertEquals(1.9, AbiRules.grade(661), 0.0)
        assertEquals(4.0, AbiRules.grade(300), 0.0)
    }

    @Test
    fun pointsToTheNextTenth() {
        assertEquals(7, AbiRules.toNext(654))
        assertEquals(1, AbiRules.toNext(822))
        assertNull(AbiRules.toNext(823))
        assertNull(AbiRules.toNext(900))
    }

    @Test
    fun linkOutOfPastedText() {
        assertEquals("abc_DEF-123", AbiRules.token("Tvoj link: https://abi-stand.pages.dev/api/forecast/abc_DEF-123 (JSON)"))
        assertNull(AbiRules.token("https://abi-stand.pages.dev/mcp/abc_DEF-123"))
        assertNull(AbiRules.token("https://example.com/api/forecast/abc_DEF-123"))
        assertNull(AbiRules.token("http://abi-stand.pages.dev/api/forecast/abc_DEF-123"))
    }

    @Test
    fun parsesWhatItNeedsAndIgnoresTheRest() {
        val f = AbiRules.parse("""{"ok":true,"name":"X","grade":2.0,"points":654,"maxPoints":900,"eI":441,"maxEI":600,"eII":213,"maxEII":300,"passed":true,"exams":[{"a":1}],"examAssumption":{"b":2}}""", 5)!!
        assertEquals(654, f.points)
        assertEquals(441 to 600, f.courses)
        assertEquals(213 to 300, f.exams)
        assertEquals(5, f.at)
        assertNull(AbiRules.parse("""{"ok":false}""", 1))
        assertNull(AbiRules.parse("""{"ok":true}""", 1))
        assertNull(AbiRules.parse("<html>", 1))
    }
}
