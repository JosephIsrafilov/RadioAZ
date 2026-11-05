package az.radio.app

/** Принимает дельты байтов и монотонное время. Нулевой трафик обнуляет скорость. */
class TrafficMeter {
    data class Sample(val megabytes: Double, val mebibytesPerHour: Double)

    private var totalBytes = 0L
    private var lastTime: Long? = null
    private data class Window(val bytes: Long, val elapsed: Long)
    private val windows = ArrayDeque<Window>()

    fun record(bytes: Long, now: Long): Sample {
        totalBytes += bytes
        val elapsed = lastTime?.let { now - it } ?: 0L
        lastTime = now
        if (bytes == 0L) windows.clear()
        if (elapsed > 0 && bytes > 0) {
            windows.addLast(Window(bytes, elapsed))
            // Около 24 секунд: сглаживаем порционную загрузку, сохраняя быстрый сброс на паузе.
            while (windows.size > 6) windows.removeFirst()
        }
        val duration = windows.sumOf { it.elapsed }
        val rate = if (duration > 0) windows.sumOf { it.bytes } * 3_600_000.0 / duration / 1_048_576.0 else 0.0
        return Sample(totalBytes / 1_048_576.0, rate)
    }

    fun reset(now: Long) {
        totalBytes = 0
        windows.clear()
        lastTime = now
    }
}
