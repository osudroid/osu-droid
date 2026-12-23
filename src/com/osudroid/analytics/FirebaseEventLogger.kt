package com.osudroid.analytics

import android.util.Log

/**
 * Base class for Firebase event loggers.
 *
 * Logging never throws, and events are trimmed to Firebase's limits.
 */
abstract class FirebaseEventLogger(private val bridge: IFirebaseBridge) {
    /**
     * Logs an event. The event is dropped if its name is invalid.
     *
     * Parameters with invalid names and parameters past the 25th are dropped, and string values
     * are cut to 100 characters.
     */
    @JvmOverloads
    protected fun log(name: String, params: Map<String, Any> = emptyMap()) {
        runCatching {
            if (!name.isValidName) {
                Log.w(TAG, "Invalid event name: $name")
                return
            }

            val trimmedParams = params.entries
                .filter { it.key.isValidName }
                .take(MAX_PARAMETERS)
                .associate { (key, value) ->
                    key to if (value is String) value.take(MAX_VALUE_LENGTH) else value
                }

            bridge.logEvent(name, trimmedParams)
        }.onFailure { Log.w(TAG, "Failed to log event $name", it) }
    }

    /**
     * Records a non-fatal exception.
     */
    protected fun recordException(e: Throwable) {
        runCatching { bridge.recordException(e) }.onFailure { Log.w(TAG, "Failed to record an exception", it) }
    }

    private val String.isValidName
        get() = NAME_REGEX.matches(this) && RESERVED_PREFIXES.none(::startsWith)

    private companion object {
        const val TAG = "FirebaseEventLogger"
        const val MAX_PARAMETERS = 25
        const val MAX_VALUE_LENGTH = 100

        val NAME_REGEX = Regex("[a-zA-Z][a-zA-Z0-9_]{0,39}")
        val RESERVED_PREFIXES = listOf("firebase_", "google_", "ga_")
    }
}
