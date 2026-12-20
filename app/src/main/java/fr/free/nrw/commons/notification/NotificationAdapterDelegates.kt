package fr.free.nrw.commons.notification

import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import coil3.dispose
import coil3.load
import coil3.request.error
import coil3.request.fallback
import coil3.request.placeholder
import com.hannesdorfmann.adapterdelegates4.dsl.adapterDelegateViewBinding
import fr.free.nrw.commons.R
import fr.free.nrw.commons.databinding.ItemNotificationBinding
import fr.free.nrw.commons.notification.models.Notification
import fr.free.nrw.commons.utils.StringUtil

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
                binding.thumbnail.load(item.iconUrl) {
                    placeholder(R.drawable.image_placeholder_96)
                    error(R.drawable.image_placeholder_96)
                    fallback(R.drawable.image_placeholder_96)
                }
            } else {
                binding.thumbnail.dispose()
                binding.thumbnail.setImageDrawable(null)
            }
        }
    }

private val Notification.processedNotificationText: CharSequence
    get() =
        notificationText
            .trim()
            .replace("(^\\s*)|(\\s*$)".toRegex(), "")
            .let { StringUtil.fromHtml(it).toString() }
            .let { if (it.length > 280) "${it.substring(0, 279)}..." else it } + " "
