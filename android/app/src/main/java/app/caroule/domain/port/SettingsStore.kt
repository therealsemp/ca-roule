package app.caroule.domain.port

import app.caroule.domain.model.ServerSettings

/** Keeps the server settings; the token must never be stored in clear text. */
interface SettingsStore {
    /** Null until the app is configured. */
    fun load(): ServerSettings?

    /** First name of the token's owner, checked with the server when the settings were saved. */
    fun loadFirstName(): String?

    /** Saves new settings, which are no longer marked as having a refused token. */
    fun save(settings: ServerSettings, firstName: String)

    /** Whether the server refused the token of the saved settings: sending waits for new settings. */
    fun loadTokenRejected(): Boolean

    fun saveTokenRejected(rejected: Boolean)
}
