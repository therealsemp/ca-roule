package app.caroule.update.adapter.outbound

import app.caroule.shared.adapter.outbound.CaRouleHttpClient
import app.caroule.shared.adapter.outbound.HttpException
import app.caroule.update.model.AppVersion
import app.caroule.update.port.AppVersionApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** [AppVersionApi] over HTTP. */
class HttpAppVersionApi(private val caRouleHttpClient: CaRouleHttpClient) : AppVersionApi {

    /** `GET /app/version.json`, written by each deployment (docs/api.md). */
    @Serializable
    private data class PublishedVersion(
        @SerialName("versionCode") val versionCode: Int,
        @SerialName("versionName") val versionName: String,
        @SerialName("apkUrl") val apkUrl: String,
    )

    override suspend fun latestAppVersion(): AppVersion? =
        try {
            caRouleHttpClient.call("GET", "/app/version.json", authenticated = false) { caRouleHttpClient.decode<PublishedVersion>(it) }
                // The APK address is relative to the server, which the app knows.
                .let { AppVersion(it.versionCode, it.versionName, caRouleHttpClient.url(it.apkUrl)) }
        } catch (e: HttpException) {
            // No version published: a local server, or an instance deployed before US19.
            if (e.status == 404) null else throw e
        }
}
