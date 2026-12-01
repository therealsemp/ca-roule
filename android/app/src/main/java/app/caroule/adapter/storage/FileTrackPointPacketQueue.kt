package app.caroule.adapter.storage

import app.caroule.domain.model.TrackPointPacket
import app.caroule.domain.port.TrackPointPacketQueue
import java.io.File
import kotlinx.serialization.json.Json

/**
 * [TrackPointPacketQueue] as one JSON file per packet, named after the packet time [TrackPointPacket.t] so that file name
 * order is time order.
 */
class FileTrackPointPacketQueue(private val dir: File) : TrackPointPacketQueue {

    init {
        dir.mkdirs()
    }

    override fun add(packet: TrackPointPacket) {
        val tmp = File(dir, "${name(packet.t)}.tmp")
        tmp.writeText(Json.encodeToString(packet))
        // Rename is atomic: a crash never leaves a half-written packet in the queue.
        check(tmp.renameTo(file(packet.t))) { "Cannot write packet ${packet.t}" }
    }

    override fun oldest(): TrackPointPacket? = files().firstOrNull()?.let { Json.decodeFromString<TrackPointPacket>(it.readText()) }

    override fun remove(packet: TrackPointPacket) {
        file(packet.t).delete()
    }

    override fun size(): Int = files().size

    override fun clear() {
        dir.listFiles()?.forEach { it.delete() }
    }

    private fun files(): List<File> =
        dir.listFiles { f -> f.name.endsWith(".json") }.orEmpty().sortedBy { it.name }

    private fun file(t: Long) = File(dir, "${name(t)}.json")

    // Zero-padded so that name order is time order.
    private fun name(t: Long) = "%019d".format(t)
}
