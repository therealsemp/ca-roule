package app.caroule.tracking

import java.io.File

/**
 * Batches waiting to be sent, persisted as one JSON file per batch so they survive an app restart.
 * Files are named after the batch time [Batch.t], so they come back in chronological order, which is
 * the order they must be sent in.
 */
class BatchQueue(private val dir: File) {

    init {
        dir.mkdirs()
    }

    fun add(batch: Batch) {
        val tmp = File(dir, "${name(batch.t)}.tmp")
        tmp.writeText(batch.toJson())
        // Rename is atomic: a crash never leaves a half-written batch in the queue.
        check(tmp.renameTo(file(batch.t))) { "Cannot write batch ${batch.t}" }
    }

    fun oldest(): Batch? = files().firstOrNull()?.let { Batch.fromJson(it.readText()) }

    fun remove(batch: Batch) {
        file(batch.t).delete()
    }

    fun size(): Int = files().size

    fun clear() {
        dir.listFiles()?.forEach { it.delete() }
    }

    private fun files(): List<File> =
        dir.listFiles { f -> f.name.endsWith(".json") }.orEmpty().sortedBy { it.name }

    private fun file(t: Long) = File(dir, "${name(t)}.json")

    // Zero-padded so that name order is time order.
    private fun name(t: Long) = "%019d".format(t)
}
