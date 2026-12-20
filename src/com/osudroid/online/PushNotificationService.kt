package com.osudroid.online

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.RingtoneManager
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.getSystemService
import androidx.core.net.toUri
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.reco1l.framework.net.WebRequest
import ru.nsu.ccfit.zuev.osu.MainActivity
import ru.nsu.ccfit.zuev.osuplus.R

class PushNotificationService : FirebaseMessagingService() {

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        val data = remoteMessage.data
        val title = data["title"]
        val message = data["message"]

        if (title.isNullOrEmpty() && message.isNullOrEmpty()) {
            return
        }

        // Android replaces a shown notification when a new one has the same id.
        val notificationId = remoteMessage.messageId?.hashCode() ?: System.currentTimeMillis().toInt()

        val url = data["url"]

        val intent = if (url.isNullOrEmpty()) {
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } else {
            Intent(Intent.ACTION_VIEW, url.toUri())
        }

        // Equal intents share one pending intent, which is used up by the first tap.
        val pendingIntent = PendingIntent.getActivity(
            this,
            notificationId,
            intent,
            PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.notify_inso)
            .setContentTitle(if (title.isNullOrEmpty()) "osu!droid" else title)
            .setContentText(message)
            .setAutoCancel(true)
            .setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))
            .setContentIntent(pendingIntent)

        loadImage(data["imageUrl"])?.let {
            builder
                .setLargeIcon(it)
                .setStyle(NotificationCompat.BigPictureStyle().bigPicture(it).bigLargeIcon(null as Bitmap?))
        }

        createChannel(this)

        getSystemService<NotificationManager>()!!.notify(notificationId, builder.build())
    }

    private fun loadImage(url: String?): Bitmap? {
        if (url.isNullOrEmpty()) {
            return null
        }

        // The notification is still worth showing when its image cannot be loaded.
        return runCatching {
            WebRequest(url).use {
                it.execute()
                BitmapFactory.decodeStream(it.responseBody.byteStream())
            }
        }.getOrNull()
    }

    companion object {

        // The notification settings of a player are tied to this id.
        private const val CHANNEL_ID = "ru.nsu.ccfit.zuev.push"

        private const val CHANNEL_NAME = "osu!droid Push Notifications"

        private const val TOPIC = "announcements"

        private var areAnnouncementsEnabled: Boolean? = null

        @JvmStatic
        fun setAnnouncementsEnabled(context: Context, isEnabled: Boolean) {
            // The settings are loaded again every time their screen closes.
            if (isEnabled == areAnnouncementsEnabled) {
                return
            }

            areAnnouncementsEnabled = isEnabled

            if (!isEnabled) {
                FirebaseMessaging.getInstance().unsubscribeFromTopic(TOPIC)
                return
            }

            FirebaseMessaging.getInstance().subscribeToTopic(TOPIC)

            // Android 13 and newer only ask to allow notifications once a channel exists while the game is open.
            createChannel(context)
        }

        private fun createChannel(context: Context) {
            val channel = NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                .setName(CHANNEL_NAME)
                .setDescription(CHANNEL_NAME)
                .build()

            NotificationManagerCompat.from(context).createNotificationChannel(channel)
        }
    }
}
