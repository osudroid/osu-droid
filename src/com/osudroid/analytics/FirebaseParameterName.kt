package com.osudroid.analytics

/**
 * The names of all event parameters. Every [FirebaseEventLogger] takes its parameter names from here.
 *
 * Prefer generic parameters that [FirebaseEventLogger]s can share. A generic parameter can hold a
 * different meaning based on the event.
 *
 * @property code The name sent to Firebase.
 */
enum class FirebaseParameterName(val code: String) {
    Reason("reason"),
    HttpStatus("http_status")
}
