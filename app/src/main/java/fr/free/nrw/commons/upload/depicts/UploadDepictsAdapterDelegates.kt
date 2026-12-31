package fr.free.nrw.commons.upload.depicts

import android.net.Uri
import android.text.TextUtils
import android.view.View
import com.hannesdorfmann.adapterdelegates4.dsl.adapterDelegateViewBinding
import fr.free.nrw.commons.R
import fr.free.nrw.commons.databinding.LayoutUploadDepictsItemBinding
import fr.free.nrw.commons.nearby.Place
import fr.free.nrw.commons.upload.structure.depictions.DepictedItem
import fr.free.nrw.commons.wikidata.WikidataConstants.PENDING_WIKIDATA_PLACE_ID

fun uploadDepictsDelegate(
    onDepictClicked: (DepictedItem) -> Unit,
    nearbyPlace: Place?,
    onDepictLongClicked: ((DepictedItem) -> Unit)? = null,
) = adapterDelegateViewBinding<DepictedItem, DepictedItem, LayoutUploadDepictsItemBinding>({ layoutInflater, parent ->
    LayoutUploadDepictsItemBinding.inflate(layoutInflater, parent, false)
}) {
    val isLockedPlace = { depictedItem: DepictedItem ->
        depictedItem.id == PENDING_WIKIDATA_PLACE_ID || depictedItem.name == nearbyPlace?.name
    }
    val onClickListener = { _: View? ->
        if (!isLockedPlace(item)) {
            item.isSelected = !item.isSelected
            binding.depictCheckbox.isChecked = item.isSelected
            onDepictClicked(item)
        }
    }
    binding.root.setOnClickListener(onClickListener)
    binding.depictCheckbox.setOnClickListener(onClickListener)
    if (onDepictLongClicked != null) {
        binding.root.setOnLongClickListener {
            onDepictLongClicked(item)
            true
        }
    }
    bind {
        if (isLockedPlace(item)) {
            item.isSelected = true
            binding.depictCheckbox.isChecked = true
            binding.depictCheckbox.isEnabled = false
        } else {
            binding.depictCheckbox.isEnabled = true
            binding.depictCheckbox.isChecked = item.isSelected
        }
        binding.depictsLabel.text = item.name
        binding.description.text = item.description
        val thumbnailUrl = item.thumbnailUrl
        if (TextUtils.isEmpty(thumbnailUrl)) {
            binding.depictedImage.setActualImageResource(R.drawable.ic_wikidata_logo_24dp)
        } else {
            binding.depictedImage.setImageURI(Uri.parse(thumbnailUrl))
        }
    }
}
