package com.local.swipeclean.domain.model

data class DeletionFailure(
    val file: FileEntry,
    val reason: String
)

data class DeletionReport(
    val requestedCount: Int,
    val deletedCount: Int,
    val freedBytes: Long,
    val failures: List<DeletionFailure>
) {
    val hasFailures: Boolean get() = failures.isNotEmpty()
}
