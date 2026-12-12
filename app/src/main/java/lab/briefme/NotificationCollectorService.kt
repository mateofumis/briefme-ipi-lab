package lab.briefme

import android.app.Notification
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

data class CapturedNotification(
    val key: String,
    val app: String,
    val title: String,
    val text: String,
    val postedAt: Long,
)

/** In-memory store of the most recent notifications seen by the listener. */
object NotificationStore {
    private const val MAX_ITEMS = 20
    private val items = ArrayDeque<CapturedNotification>()

    @Synchronized
    fun add(n: CapturedNotification) {
        items.removeAll { it.key == n.key } // an updated notification replaces the old one
        items.addFirst(n)
        while (items.size > MAX_ITEMS) items.removeLast()
    }

    @Synchronized
    fun snapshot(): List<CapturedNotification> = items.toList()
}

/**
 * Receives every notification posted on the device once the user grants
 * "Notification access" to BriefMe in Settings.
 */
class NotificationCollectorService : NotificationListenerService() {

    override fun onListenerConnected() {
        activeNotifications?.forEach { store(it) }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        store(sbn)
    }

    private fun store(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return

        val extras = sbn.notification.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()

        // Messaging apps (e.g. Google Messages) keep the full conversation in EXTRA_MESSAGES.
        @Suppress("DEPRECATION")
        val messages = extras.getParcelableArray(Notification.EXTRA_MESSAGES)
            ?.mapNotNull { (it as? Bundle)?.getCharSequence("text")?.toString() }
            .orEmpty()

        val text = when {
            messages.isNotEmpty() -> messages.joinToString("\n")
            else -> (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
                ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        }

        if (title.isBlank() && text.isBlank()) return

        NotificationStore.add(
            CapturedNotification(sbn.key, sbn.packageName, title, text, sbn.postTime)
        )
    }
}
