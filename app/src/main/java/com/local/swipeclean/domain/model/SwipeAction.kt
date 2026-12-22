package com.local.swipeclean.domain.model

enum class SwipeDecision {
    KEEP,
    QUEUE_DELETE
}

data class SwipeHistoryEntry(
    val file: FileEntry,
    val decision: SwipeDecision
)
