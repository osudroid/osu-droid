package com.osudroid.analytics

/**
 * A bridge between [FirebaseEventLogger]s and the Firebase SDK.
 */
interface IFirebaseBridge {
    /**
     * Logs an event to Firebase Analytics.
     */
    fun logEvent(name: String, params: Map<String, Any>)

    /**
     * Records a non-fatal exception in Crashlytics.
     */
    fun recordException(e: Throwable)
}
