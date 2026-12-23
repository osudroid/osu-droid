package com.osudroid.analytics

class FakeFirebaseBridge : IFirebaseBridge {
    val events: List<Pair<String, Map<String, Any>>>
        field = mutableListOf<Pair<String, Map<String, Any>>>()

    val exceptions: List<Throwable>
        field = mutableListOf<Throwable>()

    override fun logEvent(name: String, params: Map<String, Any>) {
        events += name to params
    }

    override fun recordException(e: Throwable) {
        exceptions += e
    }
}
