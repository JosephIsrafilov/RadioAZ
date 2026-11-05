package az.radio.app

/** Четыре повтора одного и того же URL. Дальше требуется явное нажатие Play. */
object RetryPolicy {
    fun delayMs(attempt: Int): Long? = when (attempt) {
        0 -> 2_000L
        1 -> 5_000L
        2 -> 15_000L
        3 -> 30_000L
        else -> null
    }
}
