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

    private fun body(z: String) = """{"ok":true,"points":654,"zielrechner":$z}"""
    private fun row(from: Int, to: Int, term: Int, e: String) = """{"pointsFrom":$from,"pointsTo":$to,"termPoints":$term,"subjectAverage":9.5,"abiPoints":$e,"abiGrade":2.0}"""
    private fun subject(name: String, now: String, vararg rows: String) =
        """{"subject":"$name","key":"x","term":"11.I","termPointsNow":$now,"nextGrade":[{"category":"Klausur","categoryWeight":50,"outcomes":[${rows.joinToString(",")}]}]}"""

    @Test
    fun goals_whatToGetPerSubject_passingFirst() {
        val z = """{"computedAt":"2026-11-10T13:00:00.000Z","now":{"E":654,"grade":2.0},"subjects":[""" + listOf(
            subject("Mathe", "10", row(11, 15, 11, "655"), row(5, 10, 10, "654"), row(0, 4, 9, "653")),
            subject("Chemie", "4", row(12, 15, 6, "658"), row(7, 11, 5, "656"), row(0, 6, 4, "654")),
            subject("Physik", "7", row(9, 15, 8, "657"), row(3, 8, 7, "654"), row(0, 2, 4, "650")),
            subject("Ethik", "null", row(0, 4, 4, "null"), row(5, 15, 5, "654")),
            subject("Sport", "15", row(0, 15, 15, "654")),
        ).joinToString(",") + "]}"
        val n = AbiRules.parse(body(z), 1)!!.next!!
        assertEquals(654, n.total)
        val g = AbiRules.goals(n)
        // Under 5 points first, then by what it brings; nothing to gain last.
        assertEquals(listOf("Chemie", "Physik", "Mathe", "Ethik", "Sport"), g.map { it.subject.name })
        assertEquals(listOf(7, 3, 0, 5, 0), g.map { it.pass })
        assertEquals(listOf(7, 9, 11, null, null), g.map { it.up })
        assertEquals(listOf(2, 3, 1, null, null), g.map { it.gain })
        assertEquals(listOf(true, false, false, true, false), g.map { it.passFirst })
    }

    @Test
    fun goals_missingOrBrokenNeverHideTheForecast() {
        for (z in listOf("null", "5", "{}", """{"subjects":[]}""", """{"subjects":[{"subject":"X","nextGrade":[{"outcomes":[{"pointsFrom":1}]}]}]}""")) {
            val f = AbiRules.parse(body(z), 1)!!
            assertEquals(654, f.points)
            assertNull(f.next)
        }
    }
}
