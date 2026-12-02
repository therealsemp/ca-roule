package app.caroule.domain.usecase

import app.caroule.domain.model.RideStatus
import app.caroule.domain.model.ServerSettings
import app.caroule.domain.model.User
import app.caroule.domain.port.CaRouleApi
import app.caroule.domain.port.SettingsStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** Configures the server and the token of the app (US4): settings are saved only once checked with the server. */
class ConfigureServerUseCase(
    private val settingsStore: SettingsStore,
    /** The API of the server described by settings not saved yet. */
    private val caRouleApiFor: (ServerSettings) -> CaRouleApi,
    private val rideStatusFlow: MutableStateFlow<RideStatus>,
) {
    /** The saved settings; null until the app is configured. */
    fun load(): ServerSettings? = settingsStore.load()

    /** The first name of the token's owner, given by the server when the settings were saved. */
    fun loadFirstName(): String? = settingsStore.loadFirstName()

    /** Asks the server whose token [settings] holds; throws an IOException when it cannot be reached or refuses it. */
    suspend fun check(settings: ServerSettings): User = caRouleApiFor(settings).me()

    /** Saves checked settings; if the token had been refused during a ride, sending resumes at the next send. */
    fun save(settings: ServerSettings, firstName: String) {
        settingsStore.save(settings, firstName)
        rideStatusFlow.update { it.settingsChanged() }
    }
}
