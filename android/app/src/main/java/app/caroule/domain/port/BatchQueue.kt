package app.caroule.domain.port

import app.caroule.domain.model.Batch

/** Batches waiting to be sent. Must survive an app restart. */
interface BatchQueue {
    fun add(batch: Batch)

    /** The batch with the earliest time, which is the next one to send. */
    fun oldest(): Batch?

    fun remove(batch: Batch)

    fun size(): Int

    fun clear()
}
