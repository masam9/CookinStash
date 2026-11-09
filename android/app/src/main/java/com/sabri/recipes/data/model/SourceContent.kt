package com.sabri.recipes.data.model

/** What we know about a shared post before asking the AI (port of `SourceContent` in the old backend). */
data class SourceContent(
    val platform: String,
    val url: String,
    val title: String?,
    val description: String,
    val author: String?,
    val thumbnail: String?,
)
