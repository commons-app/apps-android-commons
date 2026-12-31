package fr.free.nrw.commons.upload

import android.net.Uri
import android.os.Parcelable
import fr.free.nrw.commons.location.LatLng
import fr.free.nrw.commons.nearby.Place
import kotlinx.parcelize.Parcelize

@Parcelize
data class WikidataPlace(
    override val id: String,
    override val name: String,
    val imageValue: String?,
    val wikipediaArticle: String?,
    val location: LatLng? = null,
    var isMonumentUpload: Boolean = false,
) : WikidataItem,
    Parcelable {
    constructor(place: Place) : this(
        place.wikiDataEntityId!!,
        place.name,
        place.pic.takeIf { it.isNotBlank() },
        place.siteLinks.wikipediaLink?.toString() ?: "",
        place.location,
        isMonumentUpload = place.isMonument,
    )

    companion object {
        @JvmStatic
        fun from(place: Place?): WikidataPlace? = place?.let { WikidataPlace(it) }
    }

    /**
     * The title of the Wikipedia article, taken from its URL. The title is everything after
     * "/wiki/", because titles can contain "/" (e.g. "Gary/Chicago_International_Airport").
     * Wikidata gives the URL percent-encoded, so the title is decoded.
     */
    fun getWikipediaPageTitle(): String? =
        wikipediaArticle?.let { article ->
            Uri.decode(article.substringAfter("/wiki/", article.substringAfterLast("/")))
        }
}
