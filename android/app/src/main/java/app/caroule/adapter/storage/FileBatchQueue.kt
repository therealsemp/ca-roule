package app.caroule.adapter.storage

import app.caroule.domain.model.Batch
import app.caroule.domain.port.BatchQueue
import java.io.File
import kotlinx.serialization.json.Json

/**
 * [BatchQueue] as one JSON file per batch, named after the batch time [Batch.t] so that file name
 * order is time order.
 */
class FileBatchQueue(private val dir: File) : BatchQueue {

    init {
        dir.mkdirs()
    }

    override fun add(batch: Batch) {
        val tmp = File(dir, "${name(batch.t)}.tmp")
        tmp.writeText(Json.encodeToString(batch))
        // Rename is atomic: a crash never leaves a half-written batch in the queue.
        check(tmp.renameTo(file(batch.t))) { "Cannot write batch ${batch.t}" }
    }

    override fun oldest(): Batch? = files().firstOrNull()?.let { Json.decodeFromString<Batch>(it.readText()) }

    override fun remove(batch: Batch) {
        file(batch.t).delete()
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
