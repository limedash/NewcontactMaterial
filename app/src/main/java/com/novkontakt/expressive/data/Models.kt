package com.novkontakt.expressive.data

import android.net.Uri

data class User(
    val id: String,
    val name: String,
    val city: String,
    val status: String,
    val avatarFrom: Long,
    val avatarTo: Long,
    val online: Boolean = false,
    val friends: Int = 0,
    val postsCount: Int = 0,
    val mutual: Int = 0,
    val avatarUrl: String? = null,
    val verified: Boolean = false,
    val isDeveloper: Boolean = false,
)

data class PostComment(
    val id: String,
    val author: User,
    val text: String,
    val time: String,
    val imageUrls: List<String> = emptyList(),
)

data class Post(
    val id: String,
    val author: User,
    val time: String,
    val text: String,
    val comments: Int,
    val imageUrl: String? = null,
    val audioUrl: String? = null,
    val videoId: String? = null,
    val videoTitle: String? = null,
    val videoThumbnailUrl: String? = null,
    val commentList: List<PostComment> = emptyList(),
)

/** A new post and its optional real dashboard attachments. */
data class PostDraft(
    val text: String = "",
    val image: Uri? = null,
    val audio: Uri? = null,
    val video: Uri? = null,
)

data class Chat(
    val id: String,
    val user: User,
    val preview: String,
    val time: String,
    val unread: Int = 0,
    val outgoing: Boolean = false,
)

data class ChatMessage(
    val id: String,
    val text: String,
    val fromMe: Boolean,
    val time: String,
    val reaction: String? = null,
)

data class FriendRequest(val user: User, val mutual: Int)

data class ProfileEdit(
    val firstName: String,
    val lastName: String,
    val status: String,
    val favoriteMusic: String,
)

data class UserProfile(
    val user: User,
    val username: String,
    val registered: String,
    val lastSeen: String,
)

data class Video(
    val id: String,
    val title: String,
    val author: String,
    val authorId: String = "",
    val views: Int = 0,
    val likes: Int = 0,
    val isLiked: Boolean = false,
    val thumbnailUrl: String? = null,
    val videoUrl: String? = null,
    val description: String = "",
)

enum class VideoSort(val value: String, val label: String) {
    Popular("popular", "Popular"),
    New("date", "New"),
}

enum class FriendTab(val label: String) {
    All("All friends"),
    Requests("Requests"),
}

enum class ThemeMode(val label: String) {
    System("System"),
    Light("Light"),
    Dark("Dark"),
}
