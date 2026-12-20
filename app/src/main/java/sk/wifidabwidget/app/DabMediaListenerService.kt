package sk.wifidabwidget.app

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class DabMediaListenerService : NotificationListenerService() {

    private var activeController: MediaController? = null
    private lateinit var sessionManager: MediaSessionManager

    private val sessionListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        attachToDabZ(controllers)
    }

    private val mediaCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) {
            extractMetadata(metadata)
        }

        override fun onPlaybackStateChanged(state: PlaybackState?) {
            if (state?.state == PlaybackState.STATE_STOPPED || state?.state == PlaybackState.STATE_NONE) {
                DabNowPlayingWidgetProvider.isDabPlaying = false
                DabNowPlayingWidgetProvider.currentStation = ""
                DabNowPlayingWidgetProvider.currentTitle = ""
                DabNowPlayingWidgetProvider.currentLogo = null
                DabNowPlayingWidgetProvider.updateAllWidgets(applicationContext)
            } else if (state?.state == PlaybackState.STATE_PLAYING) {
                DabNowPlayingWidgetProvider.isDabPlaying = true
                DabNowPlayingWidgetProvider.updateAllWidgets(applicationContext)
            }
        }

    override fun onListenerConnected() {
        super.onListenerConnected()
        sessionManager = getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
        val componentName = ComponentName(this, DabMediaListenerService::class.java)

        try {
            sessionManager.addOnActiveSessionsChangedListener(sessionListener, componentName)
            attachToDabZ(sessionManager.getActiveSessions(componentName))
        } catch (e: SecurityException) {
            e.printStackTrace()
        }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        activeController?.unregisterCallback(mediaCallback)
        try {
            sessionManager.removeOnActiveSessionsChangedListener(sessionListener)
        } catch (_: Exception) {}
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn?.packageName == "com.zoulou.dab" && activeController == null) {
            val componentName = ComponentName(this, DabMediaListenerService::class.java)
            try {
                attachToDabZ(sessionManager.getActiveSessions(componentName))
            } catch (_: SecurityException) {}
        }
    }

    private fun attachToDabZ(controllers: List<MediaController>?) {
        val dabController = controllers?.firstOrNull { it.packageName == "com.zoulou.dab" }
        if (dabController != null) {
            if (activeController?.sessionToken != dabController.sessionToken) {
                activeController?.unregisterCallback(mediaCallback)
                activeController = dabController
                activeController?.registerCallback(mediaCallback)
            }
            extractMetadata(dabController.metadata)
        }
    }

    private fun extractMetadata(metadata: MediaMetadata?) {
        if (metadata == null) return

        // DAB-Z puts station name in ALBUM or ARTIST depending on settings
        val station = metadata.getString(MediaMetadata.METADATA_KEY_ALBUM)
            ?: metadata.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: "DAB-Z"

        // DLS / Song title is in TITLE
        val title = metadata.getString(MediaMetadata.METADATA_KEY_TITLE) ?: ""

        // Station logo / slideshow bitmap
        val rawBitmap = metadata.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_ART)

        DabNowPlayingWidgetProvider.isDabPlaying = true
        DabNowPlayingWidgetProvider.currentStation = station
        DabNowPlayingWidgetProvider.currentTitle = if (title == station) "" else title
        DabNowPlayingWidgetProvider.currentLogo = rawBitmap?.let { scaleBitmapSafely(it, 320) }

        DabNowPlayingWidgetProvider.updateAllWidgets(applicationContext)
    }

    // Prevents TransactionTooLargeException in Android RemoteViews
    private fun scaleBitmapSafely(bitmap: Bitmap, maxSize: Int): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= maxSize && height <= maxSize) return bitmap

        val ratio = width.toFloat() / height.toFloat()
        val newWidth: Int
        val newHeight: Int
        if (ratio > 1) {
            newWidth = maxSize
            newHeight = (maxSize / ratio).toInt()
        } else {
            newHeight = maxSize
            newWidth = (maxSize * ratio).toInt()
        }
        return Bitmap.createScaledBitmap(bitmap, newWidth, newHeight, true)
    }
}
