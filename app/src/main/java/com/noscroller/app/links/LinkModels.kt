package com.noscroller.app.links

import com.noscroller.app.data.SocialNetwork

sealed interface LinkResolution {
    val sourceUrl: String

    data class Video(
        override val sourceUrl: String,
        val mediaUrl: String,
        val network: SocialNetwork?,
        val title: String?,
        val author: String?,
        val thumbnail: String?,
        val headers: Map<String, String> = emptyMap(),
        val embedUrl: String? = null,
    ) : LinkResolution

    data class Post(
        override val sourceUrl: String,
        val network: SocialNetwork?,
        val title: String?,
        val text: String?,
        val author: String?,
        val images: List<String>,
        val videoUrl: String? = null,
        val embedUrl: String? = null,
    ) : LinkResolution

    data class Web(
        override val sourceUrl: String,
        val url: String,
        val network: SocialNetwork?,
        val title: String? = null,
        val embed: Boolean = true,
    ) : LinkResolution

    data class Unsupported(
        override val sourceUrl: String,
        val network: SocialNetwork?,
        val reason: String,
    ) : LinkResolution

    data class Failure(
        override val sourceUrl: String,
        val message: String,
    ) : LinkResolution
}

data class ParsedLink(
    val url: String,
    val network: SocialNetwork?,
    val isSinglePost: Boolean,
)
