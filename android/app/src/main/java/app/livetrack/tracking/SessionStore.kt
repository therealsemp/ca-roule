package app.livetrack.tracking

import android.content.Context
import androidx.core.content.edit

/** The ride in progress, persisted so tracking can resume if the app process is restarted. */
data class ActiveSession(val id: String, val shareUrl: String, val nextSeq: Int)

interface SessionStore {
    fun load(): ActiveSession?
    fun save(session: ActiveSession)
    fun clear()
}

class PrefsSessionStore(context: Context) : SessionStore {
    private val prefs = context.getSharedPreferences("session", Context.MODE_PRIVATE)

    override fun load(): ActiveSession? {
        val id = prefs.getString(KEY_ID, null) ?: return null
        val shareUrl = prefs.getString(KEY_SHARE_URL, null) ?: return null
        return ActiveSession(id, shareUrl, prefs.getInt(KEY_NEXT_SEQ, 0))
    }

    override fun save(session: ActiveSession) {
        prefs.edit(commit = true) {
            putString(KEY_ID, session.id)
            putString(KEY_SHARE_URL, session.shareUrl)
            putInt(KEY_NEXT_SEQ, session.nextSeq)
        }
    }

    override fun clear() {
        prefs.edit(commit = true) { clear() }
    }

    private companion object {
        const val KEY_ID = "id"
        const val KEY_SHARE_URL = "share_url"
        const val KEY_NEXT_SEQ = "next_seq"
    }
}
