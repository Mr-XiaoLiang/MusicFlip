package com.lollipop.auditory.library

data class QueueRequest(
    val sourceId: String,
    val collectionType: String,
    val collectionId: String? = null,
    val params: Map<String, String> = emptyMap(),
)
