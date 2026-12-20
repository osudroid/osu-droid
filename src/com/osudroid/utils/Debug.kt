package com.osudroid.utils

import android.util.Log

/**
 * The game's log, with the calls of AndEngine's `Debug` the game used.
 */
object Debug {

    private const val TAG = "osu!droid"

    @JvmStatic
    fun i(message: String?) {
        Log.i(TAG, message.toString())
    }

    @JvmStatic
    fun e(message: String?) {
        Log.e(TAG, message.toString())
    }

    @JvmStatic
    fun e(throwable: Throwable?) {
        Log.e(TAG, throwable?.message.toString(), throwable)
    }

    @JvmStatic
    fun e(message: String?, throwable: Throwable?) {
        Log.e(TAG, message.toString(), throwable)
    }
}
