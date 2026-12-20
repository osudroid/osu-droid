package com.osudroid

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Environment
import android.os.Looper
import android.text.format.DateFormat
import android.util.DisplayMetrics
import android.util.Log
import android.util.TypedValue
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.osudroid.multiplayer.Multiplayer
import com.osudroid.resources.R
import org.andengine.opengl.exception.GLESVersionUnsupportedException
import org.json.JSONObject
import ru.nsu.ccfit.zuev.osu.Config
import ru.nsu.ccfit.zuev.osu.GlobalManager
import ru.nsu.ccfit.zuev.osu.MainActivity
import ru.nsu.ccfit.zuev.osuplus.BuildConfig
import java.io.File
import java.util.Date
import kotlin.math.roundToInt
import kotlin.system.exitProcess

class CrashHandler private constructor(
    private val previousHandler: Thread.UncaughtExceptionHandler?
) : Thread.UncaughtExceptionHandler {

    override fun uncaughtException(thread: Thread, exception: Throwable) {
        val activity = GlobalManager.getInstance().mainActivity

        // Without a crash dialog the process has to end, or the game would hang.
        if (activity == null || runCatching { showDialog(activity, exception) }.isFailure) {
            previousHandler?.uncaughtException(thread, exception)
            return
        }

        if (thread === Looper.getMainLooper().thread) {
            resumeMainLooper()
        }
    }

    private fun showDialog(activity: MainActivity, exception: Throwable) {
        // The other threads keep running after a crash, and with them the game and its music.
        runCatching { activity.freeze() }

        // The main thread may be the one that crashed, so the dialog gets a thread of its own.
        object : Thread("CrashDialog") {
            override fun run() = runDialog(activity, exception)
        }.start()

        // The logs are optional and must not take the dialog down with them.
        runCatching {
            if (Multiplayer.isMultiplayer) {
                Multiplayer.log(exception)
                Multiplayer.flushLog()
            }

            writeErrorLog(activity, exception)
        }
    }

    private fun runDialog(activity: MainActivity, exception: Throwable) {
        try {
            Looper.prepare()

            val unsupportedDevice = generateSequence(exception) { it.cause }
                .filterIsInstance<GLESVersionUnsupportedException>()
                .firstOrNull()

            if (unsupportedDevice != null) {
                showUnsupportedDeviceDialog(activity, unsupportedDevice)
                Looper.loop()
                return
            }

            val dialog = AlertDialog.Builder(activity)
                .setTitle(R.string.crash)
                .setMessage(Log.getStackTraceString(exception))
                .setPositiveButton("Restart game") { _, _ ->
                    activity.startActivity(
                        Intent(activity, MainActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    )

                    exitProcess(0)
                }
                .setCancelable(false)
                .show()

            dialog.findViewById<TextView>(android.R.id.message)?.apply {
                typeface = Typeface.MONOSPACE
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                setTextIsSelectable(true)
            }

            Looper.loop()
        } catch (e: Throwable) {
            Log.e(TAG, "Failed to show the crash dialog", e)

            // An exception that leaves this thread ends up in this handler again and opens another dialog.
            previousHandler?.uncaughtException(Thread.currentThread(), exception)
        }
    }

    // A stack trace does not tell a player that the device cannot create the required OpenGL ES context.
    private fun showUnsupportedDeviceDialog(activity: Activity, exception: GLESVersionUnsupportedException) {
        val diagnostics = """
            Device: ${exception.device}
            Chipset: ${exception.chipset}
            Detected: ${exception.detectedVersion}
            Required: ${exception.requiredVersion}
            Android: ${exception.androidVersion}
        """.trimIndent()

        val density = activity.resources.displayMetrics.density

        fun dp(value: Int) = (value * density).roundToInt()

        val explanationView = TextView(activity).apply {
            text = "osu!droid requires OpenGL ES 3.0 or higher, which your device does not support. " +
                "The game cannot start on this device."
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        }

        val diagnosticsView = TextView(activity).apply {
            text = diagnostics
            typeface = Typeface.MONOSPACE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextIsSelectable(true)
            setPadding(dp(16), dp(16), dp(16), dp(16))

            background = GradientDrawable().apply {
                setColor(Color.argb(30, 128, 128, 128))
                setStroke(dp(1), Color.argb(60, 128, 128, 128))
                cornerRadius = dp(8).toFloat()
            }
        }

        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(4), dp(20), dp(4))
            addView(explanationView)

            addView(
                diagnosticsView,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(16) }
            )
        }

        val dialog = AlertDialog.Builder(activity)
            .setTitle("Unsupported Device")
            .setView(root)
            .setNegativeButton("Copy Info", null)
            .setPositiveButton("Exit") { _, _ -> exitProcess(0) }
            .setCancelable(false)
            .show()

        // A listener passed to the builder would close the dialog.
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener {
            val clipboard = activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager

            clipboard.setPrimaryClip(ClipData.newPlainText("osu!droid Diagnostics", diagnostics))
            Toast.makeText(activity, "Copied to clipboard", Toast.LENGTH_SHORT).show()
        }
    }

    // Android reports the app as not responding when the main thread ends while the crash dialog is open.
    private fun resumeMainLooper() {
        while (true) {
            try {
                Looper.loop()
                return
            } catch (e: Throwable) {
                Log.e(TAG, "The main thread failed again after a crash", e)
            }
        }
    }

    private fun writeErrorLog(activity: Activity, exception: Throwable) {
        val report = createReport(activity, exception)

        if (Environment.getExternalStorageState() != Environment.MEDIA_MOUNTED) {
            return
        }

        val corePath = Config.getCorePath() ?: return
        val directory = File(corePath, "Log")
        directory.mkdirs()

        val timestamp = DateFormat.format("yyyy-MM-dd hh:mm:ss", Date())

        File(directory, "errorlog.txt").appendText("--------------------$timestamp---------------------\n$report\n")
    }

    private fun createReport(activity: Activity, exception: Throwable) = buildString {
        val version = JSONObject()
            .put("versionName", BuildConfig.VERSION_NAME)
            .put("versionCode", BuildConfig.VERSION_CODE.toString())

        append("Version: ${BuildConfig.VERSION_NAME}(${BuildConfig.VERSION_CODE})\n\n")
        append("Android: ${Build.VERSION.RELEASE}(${Build.MODEL})\n\n")
        append("System Package Info:[active Package]$version\n\n")
        append("System Screen Info:${describeFields(DisplayMetrics::class.java, activity.resources.displayMetrics)}\n\n")
        append("System OS Info:${describeFields(Build::class.java, null)}\n\n")
        append("Exception: ${exception.message}\n\n")
        append("Exception stack: ${describeStackTrace(exception)}\n\n")
    }

    private fun describeFields(type: Class<*>, instance: Any?): String {
        val json = JSONObject()

        for (field in type.declaredFields) {
            try {
                field.isAccessible = true
                val value = field.get(instance)?.toString() ?: continue

                json.put(field.name, value)
                Log.d(TAG, "${field.name} : $value")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to read the field ${field.name}", e)
            }
        }

        return json.toString(4)
    }

    private fun describeStackTrace(exception: Throwable): String {
        val source = exception.cause ?: exception

        return source.stackTrace.joinToString("") {
            "class: ${it.className}; method: ${it.methodName}; line: ${it.lineNumber};  Exception: $source\n"
        }
    }

    companion object {

        private const val TAG = "CrashHandler"

        @JvmStatic
        fun install() {
            Thread.setDefaultUncaughtExceptionHandler(CrashHandler(Thread.getDefaultUncaughtExceptionHandler()))
        }
    }
}
