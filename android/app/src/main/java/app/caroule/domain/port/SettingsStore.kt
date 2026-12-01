package app.caroule.domain.port

import app.caroule.domain.model.ServerSettings

/** Keeps the server settings; the token must never be stored in clear text. */
interface SettingsStore {
    /** Null until the app is configured. */
    fun load(): ServerSettings?
    fun save(settings: ServerSettings)
}
