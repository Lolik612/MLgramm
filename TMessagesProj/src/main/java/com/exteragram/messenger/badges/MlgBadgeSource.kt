/*

 MLgramm: supporter badges granted by the MLgramm admin.

 MLgramm is based on exteraGram (https://github.com/exteraSquad/exteraGram).
 Licensed under the GNU GPL v. 3 or later.

*/

package com.exteragram.messenger.badges

import android.content.Context
import com.exteragram.messenger.api.dto.BadgeDTO
import com.exteragram.messenger.utils.network.ExteraHttpClient
import okhttp3.Request
import org.json.JSONObject
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.FileLog

/**
 * Badges for users and channels that the MLgramm admin gives out (see tools/badge-bot).
 *
 * The list is a small JSON file:
 * {"users": {"123": {"emoji": 5391059537102927631, "text": "**{name}** supports MLgramm"}},
 *  "chats": {"456": {"emoji": 5391059537102927631}}}
 * "emoji" is the id of a custom emoji (the MLG icon), "text" is optional.
 */
object MlgBadgeSource {

    // Address of the badge-bot (tools/badge-bot). Change it to your own host, e.g. https://badges.example.com/badges.json
    const val URL = "https://YOUR-HOST/badges.json"

    private const val PREFS = "mlgramm_badges"
    private const val KEY_JSON = "json"

    @Volatile
    private var users: Map<Long, BadgeDTO> = emptyMap()

    @Volatile
    private var chats: Map<Long, BadgeDTO> = emptyMap()

    init {
        try {
            val cached = prefs().getString(KEY_JSON, null)
            if (cached != null) apply(cached)
        } catch (t: Throwable) {
            FileLog.e(t)
        }
    }

    private fun prefs() = ApplicationLoader.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    @JvmStatic
    fun getBadge(id: Long, isUser: Boolean): BadgeDTO? = if (isUser) users[id] else chats[id]

    @JvmStatic
    fun has(id: Long, isUser: Boolean): Boolean = getBadge(id, isUser) != null

    /** Downloads the list. Blocking, call from a background thread. Returns true if the list changed. */
    fun refresh(): Boolean {
        val request = Request.Builder().url(URL).build()
        ExteraHttpClient.client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return false
            val body = response.body?.string() ?: return false
            val before = users to chats
            if (!apply(body)) return false
            prefs().edit().putString(KEY_JSON, body).apply()
            return before != (users to chats)
        }
    }

    private fun apply(json: String): Boolean {
        return try {
            val root = JSONObject(json)
            val newUsers = parseSection(root.optJSONObject("users"))
            val newChats = parseSection(root.optJSONObject("chats"))
            users = newUsers
            chats = newChats
            true
        } catch (t: Throwable) {
            FileLog.e(t)
            false
        }
    }

    private fun parseSection(section: JSONObject?): Map<Long, BadgeDTO> {
        if (section == null) return emptyMap()
        val result = HashMap<Long, BadgeDTO>()
        val keys = section.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val id = key.toLongOrNull() ?: continue
            val entry = section.optJSONObject(key) ?: continue
            val emoji = entry.optLong("emoji", 0L)
            if (emoji <= 0L) continue
            val text = entry.optString("text", "").takeIf { it.isNotBlank() }
            result[id] = BadgeDTO(emoji, text)
        }
        return result
    }
}
