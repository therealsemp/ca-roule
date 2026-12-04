package app.caroule.shared.port

import java.io.IOException

/**
 * The server refused the token of the signed-in account (missing, unknown or revoked): the cyclist has to sign in
 * again. Thrown by every server port, whatever the domain.
 */
class TokenRejectedException(message: String) : IOException(message)
