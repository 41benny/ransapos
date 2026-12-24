package id.ransapos.pos

import java.util.concurrent.Callable
import java.util.concurrent.Executors

data class PrinterTask(val role: String, val jobId: String, val address: String, val bytes: ByteArray)
data class PrinterResult(val task: PrinterTask, val error: Throwable?, val elapsedMs: Long)

/** Separate physical printers run concurrently; one socket writer per physical printer. */
class PrintBatchRunner {
    fun run(
        tasks: List<PrinterTask>,
        send: (PrinterTask) -> Unit,
        onCompleted: (PrinterResult) -> Unit = {}
    ): List<PrinterResult> {
        if (tasks.isEmpty()) return emptyList()
        val groups = tasks.groupBy { it.address.uppercase() }.values
        val workers = Executors.newFixedThreadPool(minOf(groups.size, 2))
        try {
            val futures = groups.map { group ->
                workers.submit(Callable {
                    group.map { task ->
                        val start = System.nanoTime()
                        val error = runCatching { send(task) }.exceptionOrNull()
                        PrinterResult(task, error, (System.nanoTime() - start) / 1_000_000).also(onCompleted)
                    }
                })
            }
            return futures.flatMap { it.get() }
        } finally {
            workers.shutdown()
        }
    }
}
