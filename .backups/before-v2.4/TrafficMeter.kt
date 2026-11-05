package az.radio.app

/** Принимает дельты байтов и монотонное время. Нулевой трафик обнуляет скорость. */
class TrafficMeter {
    data class Sample(val megabytes: Double, val mebibytesPerHour: Double)

    private var totalBytes = 0L
    private var lastTime: Long? = null

    fun record(bytes: Long, now: Long): Sample {
        totalBytes += bytes
        val elapsed = lastTime?.let { now - it } ?: 0L
        lastTime = now
        val rate = if (elapsed > 0) bytes * 3_600_000.0 / elapsed / 1_048_576.0 else 0.0
        return Sample(totalBytes / 1_048_576.0, rate)
    }

    fun reset(now: Long) {
        totalBytes = 0
        lastTime = now
    }
}
