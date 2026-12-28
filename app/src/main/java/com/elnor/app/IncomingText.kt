package com.elnor.app

/** A new note made from text that another app sent to Elnor. See [buildIncomingNote]. */
data class IncomingNote(val title: String, val body: String)

/**
 * Turns the text another app shares (or the text the user selected in another app) into a note.
 *
 * - [subject] is the optional subject of a share (a browser sends the page title). It becomes the
 *   note's title. Spaces and line breaks at the start and the end are removed, like everywhere else.
 * - [text] becomes the body, trimmed the same way. Nothing inside the text is changed.
 * - When the subject is the same as the text, the title is left empty so the text is not saved twice.
 * - Returns null when there is nothing to save (both are missing or blank).
 *
 * No Android classes here, so this is tested with plain unit tests.
 */
fun buildIncomingNote(subject: CharSequence?, text: CharSequence?): IncomingNote? {
    val body = text?.toString()?.trim().orEmpty()
    var title = subject?.toString()?.trim().orEmpty()
    if (title == body) title = ""
    if (title.isEmpty() && body.isEmpty()) return null
    return IncomingNote(title = title, body = body)
}

/** What is said after pictures were shared into Elnor: [added] of the [shared] ones were saved. */
fun sharedImagesMessage(added: Int, shared: Int): String = when {
    added == 0 -> "Could not save the photos"
    added < shared -> "Saved $added of $shared photos to Elnor"
    added == 1 -> "Photo saved to Elnor"
    else -> "$added photos saved to Elnor"
}
