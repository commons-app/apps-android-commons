package fr.free.nrw.commons.actions

import fr.free.nrw.commons.wikidata.mwapi.MwException
import fr.free.nrw.commons.wikidata.mwapi.MwQueryResponse

private const val EDIT_CONFLICT = "editconflict"

/**
 * The wikitext of a page, and the revision it comes from. Saving a change with that revision lets
 * MediaWiki keep the edits made to the page in the meantime.
 */
data class PageWikiText(
    val text: String,
    val revisionId: Long,
)

/** The text is empty and the revision is 0 when the response has no page content. */
internal fun MwQueryResponse.toPageWikiText(): PageWikiText {
    val revision =
        query()
            ?.pages()
            ?.getOrNull(0)
            ?.revisions()
            ?.getOrNull(0)
    return PageWikiText(revision?.content().orEmpty(), revision?.revisionId() ?: 0)
}

/** Whether MediaWiki refused an edit because the same part of the page was changed in the meantime. */
fun Throwable.isEditConflict(): Boolean = (this as? MwException)?.errorCode == EDIT_CONFLICT
