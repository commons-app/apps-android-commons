package fr.free.nrw.commons.bookmarks.locations

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import fr.free.nrw.commons.location.LatLng
import fr.free.nrw.commons.nearby.Label
import fr.free.nrw.commons.nearby.Place
import fr.free.nrw.commons.nearby.Sitelinks

@Entity(tableName = "bookmarks_locations")
data class BookmarksLocations(
    @PrimaryKey @ColumnInfo(name = "location_key") val locationKey: String,
    @ColumnInfo(name = "location_name") val locationName: String,
    @ColumnInfo(name = "location_language") val locationLanguage: String,
    @ColumnInfo(name = "location_description") val locationDescription: String,
    @ColumnInfo(name = "location_lat") val locationLat: Double,
    @ColumnInfo(name = "location_long") val locationLong: Double,
    @ColumnInfo(name = "location_category") val locationCategory: String,
    @ColumnInfo(name = "location_label_text") val locationLabelText: String,
    @ColumnInfo(name = "location_label_icon") val locationLabelIcon: Int?,
    @ColumnInfo(name = "location_image_url") val locationImageUrl: String,
    @ColumnInfo(name = "location_wikipedia_link") val locationWikipediaLink: String,
    @ColumnInfo(name = "location_wikidata_link") val locationWikidataLink: String,
    @ColumnInfo(name = "location_commons_link") val locationCommonsLink: String,
    @ColumnInfo(name = "location_pic") val locationPic: String,
    @ColumnInfo(name = "location_exists") val locationExists: Boolean,
)

fun BookmarksLocations.toPlace(): Place {
    val location =
        LatLng(
            locationLat,
            locationLong,
            1F,
        )

    val builder =
        Sitelinks.Builder().apply {
            setWikipediaLink(locationWikipediaLink)
            setWikidataLink(locationWikidataLink)
            setCommonsLink(locationCommonsLink)
        }

    return Place(
        locationLanguage,
        locationName,
        Label.fromText(locationLabelText),
        locationDescription,
        location,
        locationCategory,
        builder.build(),
        locationPic,
        locationExists,
        wikidataIdFrom(locationKey),
    )
}

fun Place.toBookmarksLocations(): BookmarksLocations {
    val key = requireNotNull(bookmarkKey())
    val wikidataLink = siteLinks.wikidataLink.toString()
    return BookmarksLocations(
        locationKey = key,
        locationName = name,
        locationLanguage = language,
        locationDescription = longDescription,
        locationCategory = category,
        locationLat = location.latitude,
        locationLong = location.longitude,
        locationLabelText = label?.text ?: "",
        locationLabelIcon = label?.icon,
        locationImageUrl = pic,
        locationWikipediaLink = siteLinks.wikipediaLink.toString(),
        locationWikidataLink =
            if (wikidataIdFrom(key) != null && wikidataIdFrom(wikidataLink) != key) {
                "http://www.wikidata.org/entity/$key"
            } else {
                wikidataLink
            },
        locationCommonsLink = siteLinks.commonsLink.toString(),
        locationPic = pic,
        locationExists = exists,
    )
}

private val wikidataIdPattern = Regex("Q[1-9][0-9]*")

private fun wikidataIdFrom(idOrLink: String?): String? =
    idOrLink
        ?.trim()
        ?.substringBefore('?')
        ?.substringBefore('#')
        ?.trimEnd('/')
        ?.substringAfterLast('/')
        ?.takeIf(wikidataIdPattern::matches)

/**
 * Identifies a location by its Wikidata ID, or by name and coordinates for legacy bookmarks
 * without a Wikidata ID.
 */
internal fun bookmarkLocationKey(
    wikidataIdOrLink: String?,
    name: String,
    latitude: Double,
    longitude: Double,
): String = wikidataIdFrom(wikidataIdOrLink) ?: "legacy:$name:$latitude:$longitude"

/** Returns the same key for a place regardless of its current display label. */
fun Place.bookmarkKey(): String? =
    wikidataIdFrom(entityID) ?: wikidataIdFrom(siteLinks?.wikidataLink?.toString())
        ?: location?.let { coordinates ->
            name?.let { bookmarkLocationKey(null, it, coordinates.latitude, coordinates.longitude) }
        }
