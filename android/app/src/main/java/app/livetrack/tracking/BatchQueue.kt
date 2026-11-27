package app.livetrack.tracking

import java.io.File

/**
 * Batches waiting to be sent, persisted as one JSON file per batch so they survive an app restart.
 * Batches are returned in `seq` order, which is the order they must be sent in.
 */
class BatchQueue(private val dir: File) {

    init {
        dir.mkdirs()
    }

    fun add(batch: Batch) {
        val tmp = File(dir, "${name(batch.seq)}.tmp")
        tmp.writeText(batch.toJson())
        // Rename is atomic: a crash never leaves a half-written batch in the queue.
        check(tmp.renameTo(file(batch.seq))) { "Cannot write batch ${batch.seq}" }
    }

    fun oldest(): Batch? = files().firstOrNull()?.let { Batch.fromJson(it.readText()) }

    fun remove(seq: Int) {
        file(seq).delete()
    }

    fun size(): Int = files().size

    fun clear() {
        dir.listFiles()?.forEach { it.delete() }
    }

    private fun files(): List<File> =
        dir.listFiles { f -> f.name.endsWith(".json") }.orEmpty().sortedBy { it.name }

    private fun file(seq: Int) = File(dir, "${name(seq)}.json")

    // Zero-padded so that name order is seq order.
    private fun name(seq: Int) = "%010d".format(seq)
}
