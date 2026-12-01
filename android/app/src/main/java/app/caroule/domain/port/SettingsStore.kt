package app.caroule.domain.port

import app.caroule.domain.model.ServerSettings

/** Keeps the server settings; the token must never be stored in clear text. */
interface SettingsStore {
    /** Null until the app is configured. */
    fun load(): ServerSettings?

    /** First name of the token's owner, checked with the server when the settings were saved. */
    fun loadFirstName(): String?

    fun save(settings: ServerSettings, firstName: String)
}
