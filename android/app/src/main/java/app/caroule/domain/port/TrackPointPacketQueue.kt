package app.caroule.domain.port

import app.caroule.domain.model.TrackPointPacket

/** Packets waiting to be sent. Must survive an app restart. */
interface TrackPointPacketQueue {
    fun add(packet: TrackPointPacket)

    /** The packet with the earliest time, which is the next one to send. */
    fun oldest(): TrackPointPacket?

    fun remove(packet: TrackPointPacket)

    fun size(): Int

    fun clear()
}
