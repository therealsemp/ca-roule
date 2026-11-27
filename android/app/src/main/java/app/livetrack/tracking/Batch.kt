package app.livetrack.tracking

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.double
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.Json

/** A GPS point. [accuracy] is in metres, null when unknown. */
data class Point(val timestamp: Long, val lat: Double, val lon: Double, val accuracy: Double?)

/** A numbered batch of points, as sent to `POST /api/sessions/:id/batches` (see docs/api.md). */
data class Batch(val seq: Int, val points: List<Point>) {

    /** JSON body: `{"seq": 0, "points": [[ts, lat, lon, accuracy|null], …]}`. */
    fun toJson(): String = JsonObject(
        mapOf(
            "seq" to JsonPrimitive(seq),
            "points" to JsonArray(
                points.map {
                    JsonArray(
                        listOf(
                            JsonPrimitive(it.timestamp),
                            JsonPrimitive(it.lat),
                            JsonPrimitive(it.lon),
                            it.accuracy?.let(::JsonPrimitive) ?: JsonNull,
                        ),
                    )
                },
            ),
        ),
    ).toString()

    companion object {
        fun fromJson(json: String): Batch {
            val obj = Json.parseToJsonElement(json).jsonObject
            val points = obj.getValue("points").jsonArray.map { element ->
                val p = element.jsonArray
                Point(
                    timestamp = p[0].jsonPrimitive.long,
                    lat = p[1].jsonPrimitive.double,
                    lon = p[2].jsonPrimitive.double,
                    accuracy = p[3].jsonPrimitive.doubleOrNull,
                )
            }
            return Batch(obj.getValue("seq").jsonPrimitive.int, points)
        }
    }
}
