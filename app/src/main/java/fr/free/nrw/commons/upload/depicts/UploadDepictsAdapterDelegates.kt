package fr.free.nrw.commons.upload.depicts

import android.view.View
import com.hannesdorfmann.adapterdelegates4.dsl.adapterDelegateViewBinding
import fr.free.nrw.commons.R
import fr.free.nrw.commons.databinding.LayoutUploadDepictsItemBinding
import fr.free.nrw.commons.explore.depictions.loadSquareThumbnail
import fr.free.nrw.commons.nearby.Place
import fr.free.nrw.commons.upload.structure.depictions.DepictedItem

fun uploadDepictsDelegate(
    onDepictClicked: (DepictedItem) -> Unit,
    nearbyPlace: Place?,
    onDepictLongClicked: ((DepictedItem) -> Unit)? = null,
) = adapterDelegateViewBinding<DepictedItem, DepictedItem, LayoutUploadDepictsItemBinding>({ layoutInflater, parent ->
    LayoutUploadDepictsItemBinding.inflate(layoutInflater, parent, false)
}) {
    val onClickListener = { _: View? ->
        if (item.name != nearbyPlace?.name) {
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
        if (item.name == nearbyPlace?.name) {
            item.isSelected = true
            binding.depictCheckbox.isChecked = true
            binding.depictCheckbox.isEnabled = false
        } else {
            binding.depictCheckbox.isEnabled = true
            binding.depictCheckbox.isChecked = item.isSelected
        }
        binding.depictsLabel.text = item.name
        binding.description.text = item.description
        binding.depictedImage.loadSquareThumbnail(item.thumbnailUrl, R.drawable.ic_wikidata_logo_24dp)
    }
}
