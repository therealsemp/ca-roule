package app.caroule.adapter.outbound

import app.caroule.domain.model.TrackPoint
import app.caroule.domain.model.TrackPointPacket
import app.caroule.domain.port.TrackPointPacketQueue
import java.io.File
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * [TrackPointPacketQueue] as one JSON file per packet, named after the packet time [TrackPointPacket.t] so that file name
 * order is time order.
 */
class FileTrackPointPacketQueue(private val directory: File) : TrackPointPacketQueue {

    /** A packet as stored in its file; the same short names as the API, so the files of older versions still read. */
    @Serializable
    private data class StoredTrackPointPacket(@SerialName("p") val points: List<StoredTrackPoint>) {
        fun toTrackPointPacket() = TrackPointPacket(points.map { it.toTrackPoint() })
    }

    @Serializable
    private data class StoredTrackPoint(
        @SerialName("t") val time: Long,
        @SerialName("lat") val latitude: Double,
        @SerialName("lon") val longitude: Double,
        @SerialName("acc") val accuracy: Double?,
        @SerialName("alt") val altitude: Double? = null,
    ) {
        fun toTrackPoint() = TrackPoint(time, latitude, longitude, accuracy, altitude)
    }

    init {
        directory.mkdirs()
    }

    override fun add(packet: TrackPointPacket) {
        val tmp = File(directory, "${name(packet.t)}.tmp")
        tmp.writeText(Json.encodeToString(packet.toStored()))
        // Rename is atomic: a crash never leaves a half-written packet in the queue.
        check(tmp.renameTo(file(packet.t))) { "Cannot write packet ${packet.t}" }
    }

    override fun oldest(): TrackPointPacket? =
        files().firstOrNull()?.let { Json.decodeFromString<StoredTrackPointPacket>(it.readText()).toTrackPointPacket() }

    override fun remove(packet: TrackPointPacket) {
        file(packet.t).delete()
    }

    override fun size(): Int = files().size

    override fun clear() {
        directory.listFiles()?.forEach { it.delete() }
    }

    private fun TrackPointPacket.toStored() =
        StoredTrackPointPacket(points.map { StoredTrackPoint(it.t, it.lat, it.lon, it.acc, it.alt) })

    private fun files(): List<File> =
        directory.listFiles { f -> f.name.endsWith(".json") }.orEmpty().sortedBy { it.name }

    private fun file(t: Long) = File(directory, "${name(t)}.json")

    // Zero-padded so that name order is time order.
    private fun name(t: Long) = "%019d".format(t)
}
