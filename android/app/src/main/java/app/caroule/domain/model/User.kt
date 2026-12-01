package app.caroule.domain.model

import kotlinx.serialization.Serializable

/** The cyclist owning the token. */
@Serializable
data class User(val id: Int, val email: String, val firstName: String)
