package com.osudroid.analytics

import android.os.Bundle
import com.google.firebase.Firebase
import com.google.firebase.analytics.analytics
import com.google.firebase.crashlytics.FirebaseCrashlytics

/**
 * The [IFirebaseBridge] backed by the Firebase SDK.
 */
object FirebaseBridge : IFirebaseBridge {
    override fun logEvent(name: String, params: Map<String, Any>) {
        val bundle = Bundle()

        for ((key, value) in params) {
            when (value) {
                is Int -> bundle.putLong(key, value.toLong())
                is Long -> bundle.putLong(key, value)
                is Float -> bundle.putDouble(key, value.toDouble())
                is Double -> bundle.putDouble(key, value)
                else -> bundle.putString(key, value.toString())
            }
        }

        Firebase.analytics.logEvent(name, bundle)
    }

    override fun recordException(e: Throwable) {
        FirebaseCrashlytics.getInstance().recordException(e)
    }
}
