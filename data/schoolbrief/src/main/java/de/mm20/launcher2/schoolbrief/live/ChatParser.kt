package de.mm20.launcher2.schoolbrief.live

import de.mm20.launcher2.schoolbrief.ChatLine
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import java.time.LocalDateTime

/** talk.list as the home screen shows it. */
internal object ChatParser {
    /** Null = the answer is not a chat list (what was shown before stays). Muted chats are left out. */
    fun parse(answer: JsonObject): List<ChatLine>? {
        val chats = ((answer["result"] as? JsonObject) ?: answer)["chats"] as? JsonArray ?: return null
        return chats.mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            if ((o["muted"] as? JsonPrimitive)?.booleanOrNull == true) return@mapNotNull null
            val last = o["last"] as? JsonObject
            ChatLine(
                title = o.text("title") ?: o.text("name") ?: o.text("with") ?: return@mapNotNull null,
                from = last?.text("from"),
                text = last?.text("text")?.replace(Regex("\\s+"), " ")?.trim().orEmpty(),
                at = last?.text("at")?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() },
                unread = (o["unread"] as? JsonPrimitive)?.intOrNull ?: 0,
            )
        }.sortedWith(compareByDescending<ChatLine> { it.unread > 0 }.thenByDescending { it.at ?: LocalDateTime.MIN })
    }

    private fun JsonObject.text(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
}
