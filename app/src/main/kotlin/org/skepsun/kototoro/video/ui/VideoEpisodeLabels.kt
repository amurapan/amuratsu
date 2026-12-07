package org.skepsun.kototoro.video.ui

// Only skip entries explicitly labelled as extras. Unlabelled numbered episodes stay in the queue.
private val extraLabel = Regex(
    """(?:^|[\s:()/\[—–-])(ova|oad|recap|trailer|teaser|special|трейлер|рекап|спецвыпуск)(?=$|[\s:()/\]—–-]|\d)""",
    RegexOption.IGNORE_CASE,
)

internal fun isMarkedExtra(label: String): Boolean = extraLabel.containsMatchIn(label)
