package app.phoneinput.protocol

/**
 * How long the phone keeps trying after a working connection drops, before it ends the session.
 * Shared so the rule can be tested without Android.
 */
object ReconnectPolicy {
    /** Choices for "Stop trying after", in minutes; 0 means keep trying until the user stops. */
    val LIMIT_CHOICES = listOf(1, 5, 15, 30, 60, 0)

    const val DEFAULT_LIMIT_MINUTES = 5

    /** With auto-reconnect off, a lost connection ends the session after this long. */
    const val NO_RECONNECT_MS = 5_000L

    /** Milliseconds to keep trying after a session that worked lost its connection. */
    fun giveUpAfterMs(autoReconnect: Boolean, limitMinutes: Int): Long = when {
        !autoReconnect -> NO_RECONNECT_MS
        limitMinutes <= 0 -> Long.MAX_VALUE
        else -> limitMinutes * 60_000L
    }
}
