package de.mm20.launcher2.schoolbrief

import de.mm20.launcher2.schoolbrief.live.ChatParser
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** talk.list in the shape of the live answer (27 December 2026), with invented people. */
class ChatParserTest {
    private fun parse(s: String) = ChatParser.parse(Json.parseToJsonElement(s).jsonObject)

    @Test
    fun unreadFirstThenNewestWithoutMuted() {
        val list = parse(
            """{"result":{"chats":[
            {"id":"klasse","with":null,"unread":0,"group":false,"name":null,"muted":false,"last":{"id":"1","from":"anna","at":"2026-11-10T20:41:21","text":"zajtra\n 8:00"},"title":"Klasse"},
            {"id":"grp-1","with":null,"unread":2,"group":true,"name":"Projekt","muted":false,"last":{"id":"2","from":"ben","at":"2026-11-08T10:00:00","text":"ok"},"title":"Projekt"},
            {"id":"grp-2","with":null,"unread":9,"group":true,"name":"Hluk","muted":true,"last":null,"title":"Hluk"},
            {"id":"dm-a--b","with":"cyril","unread":0,"group":false,"name":null,"muted":false,"last":null,"title":"cyril"}
            ],"next_offset":3}}"""
        )!!
        assertEquals(listOf("Projekt", "Klasse", "cyril"), list.map { it.title })
        assertEquals(2, list.sumOf { it.unread })
        assertEquals("zajtra 8:00", list[1].text)
        assertNull(list[2].at)
    }

    @Test
    fun anotherAnswerChangesNothing() = assertNull(parse("""{"error":"x"}"""))
}
