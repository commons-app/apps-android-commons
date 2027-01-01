package fr.free.nrw.commons.notification

import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import com.hannesdorfmann.adapterdelegates4.dsl.adapterDelegateViewBinding
import fr.free.nrw.commons.databinding.ItemNotificationBinding
import fr.free.nrw.commons.notification.models.Notification
import fr.free.nrw.commons.utils.StringUtil

private const val MAX_NOTIFICATION_TEXT_LENGTH = 280
private const val NOTIFICATION_TEXT_TRUNCATION_LENGTH = 279

fun notificationDelegate(onNotificationClicked: (Notification) -> Unit) =
    adapterDelegateViewBinding<Notification, Notification, ItemNotificationBinding>({ layoutInflater, parent ->
        ItemNotificationBinding.inflate(layoutInflater, parent, false)
    }) {
        binding.root.setOnClickListener { onNotificationClicked(item) }
        bind {
            binding.title.text = item.processedNotificationText
            binding.time.text = item.date
            val hasThumbnail = item.iconUrl.isNotEmpty()
            binding.icon.isInvisible = hasThumbnail
            binding.thumbnail.isVisible = hasThumbnail
            if (hasThumbnail) {
                binding.thumbnail.setImageURI(item.iconUrl)
            }
        }
    }

private val Notification.processedNotificationText: CharSequence
    get() =
        notificationText
            .trim()
            .replace("(^\\s*)|(\\s*$)".toRegex(), "")
            .let { StringUtil.fromHtml(it).toString() }
            .let {
                if (it.length > MAX_NOTIFICATION_TEXT_LENGTH) {
                    "${it.substring(0, NOTIFICATION_TEXT_TRUNCATION_LENGTH)}..."
                } else {
                    it
                }
            } + " "
