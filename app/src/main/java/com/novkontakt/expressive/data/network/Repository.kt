package com.novkontakt.expressive.data.network

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.text.Html
import com.novkontakt.expressive.data.Chat
import com.novkontakt.expressive.data.ChatMessage
import com.novkontakt.expressive.data.FriendRequest
import com.novkontakt.expressive.data.Post
import com.novkontakt.expressive.data.PostComment
import com.novkontakt.expressive.data.PostDraft
import com.novkontakt.expressive.data.ProfileEdit
import com.novkontakt.expressive.data.User
import com.novkontakt.expressive.data.UserProfile
import com.novkontakt.expressive.data.Video
import com.novkontakt.expressive.data.VideoSort
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Maps the legacy NovKontakt PHP API onto the Compose app's domain models. */
object Repository {

    data class Counters(val messages: Int = 0, val friends: Int = 0)

    data class Snapshot(
        val profile: User?,
        val profileStatus: String,
        val posts: List<Post>,
        val chats: List<Chat>,
        val friends: List<User>,
        val requests: List<FriendRequest>,
        val counters: Counters,
        val videos: List<Video> = emptyList(),
        val videoSort: VideoSort = VideoSort.Popular,
    )

    @Volatile
    private var snapshot: Snapshot? = null
    private val messageCache = mutableMapOf<Int, List<ChatMessage>>()
    private val searchCache = mutableMapOf<String, List<User>>()
    private val videoListCache = mutableMapOf<VideoSort, List<Video>>()
    private val videoDetailCache = mutableMapOf<String, Video>()

    @Volatile
    private var profileEditCache: ProfileEdit? = null
    private val userProfileCache = mutableMapOf<String, UserProfile>()
    private val commentAvatarCache = mutableMapOf<Int, String>()
    private val badgeCache = mutableMapOf<Int, Pair<Boolean, Boolean>>()
    private val postVideoCache = mutableMapOf<String, Pair<String, String?>>()
    private var badgesLoaded = false

    /** Last complete response set, kept only in process memory for rotation. */
    fun cached(): Snapshot? = snapshot

    fun cache(snapshot: Snapshot) {
        this.snapshot = snapshot
    }

    fun cachedMessages(userId: Int): List<ChatMessage>? = synchronized(messageCache) {
        messageCache[userId]
    }

    fun cacheMessages(userId: Int, messages: List<ChatMessage>) {
        synchronized(messageCache) { messageCache[userId] = messages }
    }

    fun cachedSearch(query: String): List<User>? = synchronized(searchCache) {
        searchCache[query]
    }

    fun cacheSearch(query: String, users: List<User>) {
        synchronized(searchCache) { searchCache[query] = users }
    }

    fun cachedVideos(sort: VideoSort): List<Video>? = synchronized(videoListCache) {
        videoListCache[sort]
    }

    fun cacheVideos(sort: VideoSort, videos: List<Video>) {
        synchronized(videoListCache) { videoListCache[sort] = videos }
    }

    fun cachedVideo(id: String): Video? = synchronized(videoDetailCache) {
        videoDetailCache[id]
    }

    fun cacheVideo(video: Video) {
        synchronized(videoDetailCache) { videoDetailCache[video.id] = video }
    }

    fun cachedProfileEdit(): ProfileEdit? = profileEditCache

    fun cacheProfileEdit(edit: ProfileEdit) {
        profileEditCache = edit
    }

    fun cachedUserProfile(id: String): UserProfile? = synchronized(userProfileCache) {
        userProfileCache[id]
    }

    fun cacheUserProfile(profile: UserProfile) {
        synchronized(userProfileCache) { userProfileCache[profile.user.id] = profile }
    }

    /** Forces the next refresh to resolve this person's avatar from the server again. */
    fun invalidateAvatar(userId: Int) {
        synchronized(userProfileCache) { userProfileCache.remove(userId.toString()) }
        synchronized(commentAvatarCache) { commentAvatarCache.remove(userId) }
    }

    fun cachedBadges(userId: Int): Pair<Boolean, Boolean>? = synchronized(badgeCache) {
        badgeCache[userId]
    }

    /** Reads the verified/developer markers shown beside names on the PHP dashboard. */
    suspend fun refreshDashboardBadges() {
        listOf("", "friends.php", "messages.php").forEach { path ->
            runCatching { ApiClient.dashboardHtml(path) }
                .getOrNull()?.let { html ->
                    parseDashboardBadges(html)
                    parsePostVideoPreviews(html)
                }
        }
        badgesLoaded = true
    }

    private suspend fun ensureDashboardBadges() {
        if (!badgesLoaded) refreshDashboardBadges()
    }

    private val dashboardBadgeRegex = Regex(
        """<a\s+href="(?:profile\.php\?id=|messages\.php\?to=)(\d+)"[^>]*>(.*?)</a>""",
        RegexOption.DOT_MATCHES_ALL,
    )
    private val postVideoPreviewRegex = Regex(
        """<div class="video-preview">\s*<a href="video\.php\?id=(\d+)"[^>]*>(.*?)</a>""",
        RegexOption.DOT_MATCHES_ALL,
    )

    private fun parsePostVideoPreviews(html: String) {
        postVideoPreviewRegex.findAll(html).forEach { match ->
            val id = match.groupValues[1]
            val body = match.groupValues[2]
            val title = Regex("""<div class="video-preview-title">(.*?)</div>""", RegexOption.DOT_MATCHES_ALL)
                .first(body)?.let(::oneLine)?.ifBlank { "Video" } ?: "Video"
            val thumb = Regex("<img src=\"([^\"]+)\"").first(body)
            synchronized(postVideoCache) {
                postVideoCache[id] = title to dashboardMediaUrl(thumb)
            }
        }
    }

    private fun parseDashboardBadges(html: String) {
        dashboardBadgeRegex.findAll(html).forEach { match ->
            val id = match.groupValues[1].toIntOrNull() ?: return@forEach
            val body = match.groupValues[2]
            val badges = body.contains("img/verified.png") to body.contains("img/dev.png")
            synchronized(badgeCache) { badgeCache[id] = badges }
        }
    }

    private suspend fun badgesForUser(userId: Int): Pair<Boolean, Boolean> {
        if (userId <= 0) return false to false
        cachedBadges(userId)?.let { return it }
        val html = runCatching { ApiClient.dashboardHtml("profile.php?id=$userId") }
            .getOrNull().orEmpty()
        val badges = headerBadges(html)
        synchronized(badgeCache) { badgeCache[userId] = badges }
        return badges
    }

    fun clearCache() {
        snapshot = null
        profileEditCache = null
        synchronized(messageCache) { messageCache.clear() }
        synchronized(searchCache) { searchCache.clear() }
        synchronized(videoListCache) { videoListCache.clear() }
        synchronized(videoDetailCache) { videoDetailCache.clear() }
        synchronized(userProfileCache) { userProfileCache.clear() }
        synchronized(commentAvatarCache) { commentAvatarCache.clear() }
        synchronized(badgeCache) { badgeCache.clear() }
        synchronized(postVideoCache) { postVideoCache.clear() }
        badgesLoaded = false
    }

    suspend fun profile(): Result<User> = runCatching {
        val json = ApiClient.ajax("get_profile")
        val p = json.optJSONObject("profile") ?: json
        ApiClient.rememberUserId(p.optInt("id", ApiClient.currentUserId))
        val ownId = p.optInt("id", ApiClient.currentUserId)
        val badges = runCatching { ApiClient.dashboardHtml("profile.php") }
            .getOrNull()?.let(::headerBadges)
        badges?.let { found -> synchronized(badgeCache) { badgeCache[ownId] = found } }
        apiUser(
            id = ownId,
            first = p.optString("first_name", ""),
            last = p.optString("last_name", ""),
            avatar = p.optString("avatar", ""),
            status = p.optString("status", ""),
            friends = p.optInt("friends_count", 0),
            posts = p.optInt("posts_count", 0),
            verified = badges?.first ?: false,
            isDeveloper = badges?.second ?: false,
        )
    }

    suspend fun posts(limit: Int = 20, offset: Int = 0): Result<List<Post>> = runCatching {
        val json = ApiClient.ajax(
            "get_posts",
            mapOf(
                "limit" to limit.toString(),
                "offset" to offset.toString(),
                "sort" to "date",
            ),
        )
        json.optJSONArray("posts").objects().map { p ->
            val id = p.optInt("id")
            val authorId = p.optInt("user_id")
            val avatar = p.optString("avatar", "")
            val image = p.optString("image", "")
            val audio = p.optString("audio", "")
            val videoId = p.optString("video_id", "")
                .toIntOrNull()
                ?.takeIf { it > 0 }
                ?.toString()
            val videoInfo = videoId?.let { synchronized(postVideoCache) { postVideoCache[it] } }
            Post(
                id = id.toString(),
                author = apiUser(
                    id = authorId,
                    first = p.optString("first_name", ""),
                    last = p.optString("last_name", ""),
                    avatar = avatar,
                    verified = p.optInt("verified", 0) == 1,
                    isDeveloper = p.optInt("is_dev", 0) == 1,
                ),
                time = prettyTime(p.optString("date", "")),
                text = p.optString("message", ""),
                comments = p.optInt("comment_count", 0),
                imageUrl = ApiClient.uploadUrl(image).ifBlank { null },
                audioUrl = ApiClient.uploadUrl(audio).ifBlank { null },
                videoId = videoId,
                videoTitle = videoInfo?.first,
                videoThumbnailUrl = videoInfo?.second,
                commentList = p.optJSONArray("comments").comments(),
            )
        }
    }

    suspend fun dialogs(): Result<List<Chat>> = runCatching {
        ensureDashboardBadges()
        val json = ApiClient.ajax("get_dialogs")
        json.optJSONArray("dialogs").objects().map { d ->
            val id = d.optInt("id")
            val badges = cachedBadges(id) ?: badgesForUser(id)
            Chat(
                id = id.toString(),
                user = apiUser(
                    id = id,
                    first = d.optString("first_name", ""),
                    last = d.optString("last_name", ""),
                    avatar = d.optString("avatar", ""),
                    online = false,
                    verified = badges.first,
                    isDeveloper = badges.second,
                ),
                preview = d.optString("last_message", ""),
                time = prettyTime(d.optString("last_message_time", "")),
                unread = d.optInt("unread_count", 0),
            )
        }
    }

    suspend fun messages(userId: Int): Result<List<ChatMessage>> = runCatching {
        val json = ApiClient.ajax(
            "get_messages",
            mapOf("with_user_id" to userId.toString(), "limit" to "200"),
        )
        val loaded = json.optJSONArray("messages").objects().map { m ->
            ChatMessage(
                id = m.optInt("id").toString(),
                text = m.optString("message", ""),
                fromMe = m.optInt("from_user_id") == ApiClient.currentUserId,
                time = prettyTime(m.optString("created_at", "")),
            )
        }
        cacheMessages(userId, loaded)
        loaded
    }

    suspend fun friends(): Result<List<User>> = runCatching {
        ensureDashboardBadges()
        val json = ApiClient.ajax("get_friends")
        json.optJSONArray("friends").objects().map { f ->
            val id = f.optInt("id")
            val badges = cachedBadges(id) ?: badgesForUser(id)
            apiUser(
                id = id,
                first = f.optString("first_name", ""),
                last = f.optString("last_name", ""),
                avatar = f.optString("avatar", ""),
                verified = badges.first,
                isDeveloper = badges.second,
            )
        }
    }

    suspend fun requests(): Result<List<FriendRequest>> = runCatching {
        ensureDashboardBadges()
        val json = ApiClient.router(
            "friends.getRequests",
            mapOf("direction" to "incoming"),
        )
        val items = json.optJSONObject("response")?.optJSONArray("items") ?: json.optJSONArray("items")
        items.objects().map { r ->
            val id = r.optInt("id")
            val badges = cachedBadges(id) ?: badgesForUser(id)
            FriendRequest(
                user = apiUser(
                    id = id,
                    first = r.optString("first_name", ""),
                    last = r.optString("last_name", ""),
                    avatar = r.optString("avatar", ""),
                    verified = badges.first,
                    isDeveloper = badges.second,
                ),
                mutual = r.optInt("mutual", 0),
            )
        }
    }

    suspend fun search(query: String): Result<List<User>> = runCatching {
        ensureDashboardBadges()
        val json = ApiClient.ajax("search_users", mapOf("query" to query))
        val results = json.optJSONArray("users").objects().map { u ->
            val id = u.optInt("id")
            val badges = cachedBadges(id) ?: badgesForUser(id)
            apiUser(
                id = id,
                first = u.optString("first_name", ""),
                last = u.optString("last_name", ""),
                avatar = u.optString("avatar", ""),
                verified = badges.first,
                isDeveloper = badges.second,
            )
        }
        cacheSearch(query.trim(), results)
        results
    }

    suspend fun counters(): Result<Counters> = runCatching {
        val json = ApiClient.counters()
        Counters(
            messages = json.optInt("messages", 0),
            friends = json.optInt("friends", 0),
        )
    }

    private val profileFirstNameRegex = Regex("""name="first_name"[^>]*value="([^"]*)"""")
    private val profileLastNameRegex = Regex("""name="last_name"[^>]*value="([^"]*)"""")
    private val profileStatusRegex = Regex(
        """<textarea name="status"[^>]*>(.*?)</textarea>""",
        RegexOption.DOT_MATCHES_ALL,
    )
    private val favoriteMusicRegex = Regex(
        """<textarea name="favorite_music"[^>]*>(.*?)</textarea>""",
        RegexOption.DOT_MATCHES_ALL,
    )
    private val profileHeaderRegex = Regex("""<h2>(.*?)</h2>""", RegexOption.DOT_MATCHES_ALL)
    private val uploadCsrfRegex = Regex("""name="csrf_token" value="([^"]+)"""")
    private val uploadErrorRegex = Regex(
        """<div[^>]*class="[^"]*announcement-error[^"]*"[^>]*>(.*?)</div>""",
        RegexOption.DOT_MATCHES_ALL,
    )
    private val uploadedVideoIdRegex = Regex(
        """<meta property="og:url" content="[^"]*video\.php\?id=(\d+)"""",
    )
    private val uploadedTitleRegex = Regex("""<meta property="og:title" content="([^"]*)"""")

    private fun headerBadges(html: String): Pair<Boolean, Boolean> {
        val header = profileHeaderRegex.first(html).orEmpty()
        return header.contains("img/verified.png") to header.contains("img/dev.png")
    }

    suspend fun profileEdit(): Result<ProfileEdit> = runCatching {
        val loaded = parseProfileEdit(ApiClient.dashboardHtml("profile.php"))
        cacheProfileEdit(loaded)
        loaded
    }

    suspend fun userProfile(id: String): Result<UserProfile> = runCatching {
        val response = ApiClient.ajax("get_profile", mapOf("id" to id))
        val p = response.optJSONObject("profile")
            ?: throw ApiClient.ApiException("The server did not return that profile")
        val badges = runCatching { ApiClient.dashboardHtml("profile.php?id=${Uri.encode(id)}") }
            .getOrNull()?.let(::headerBadges)
        badges?.let { found ->
            synchronized(badgeCache) { badgeCache[p.optInt("id", id.toIntOrNull() ?: 0)] = found }
        }
        val loaded = UserProfile(
            user = apiUser(
                id = p.optInt("id", id.toIntOrNull() ?: 0),
                first = p.optString("first_name", ""),
                last = p.optString("last_name", ""),
                avatar = p.optString("avatar", ""),
                status = p.optString("status", ""),
                friends = p.optInt("friends_count", 0),
                posts = p.optInt("posts_count", 0),
                verified = badges?.first ?: false,
                isDeveloper = badges?.second ?: false,
            ),
            username = p.optString("username", ""),
            registered = p.optString("registered", ""),
            lastSeen = p.optString("last_seen", ""),
        )
        cacheUserProfile(loaded)
        loaded
    }

    suspend fun updateProfile(edit: ProfileEdit): Result<ProfileEdit> = runCatching {
        ApiClient.dashboardPost(
            "profile.php",
            mapOf(
                "update_profile" to "1",
                "first_name" to edit.firstName.trim(),
                "last_name" to edit.lastName.trim(),
                "status" to edit.status.trim(),
            ),
        )
        val saved = profileEdit().getOrThrow()
        if (!sameText(saved.firstName, edit.firstName) ||
            !sameText(saved.lastName, edit.lastName) ||
            !sameText(saved.status, edit.status)
        ) {
            throw ApiClient.ApiException("The server did not save those profile changes")
        }
        saved
    }

    suspend fun updateFavoriteMusic(value: String): Result<ProfileEdit> = runCatching {
        ApiClient.dashboardPost(
            "profile.php",
            mapOf("update_music" to "1", "favorite_music" to value.trim()),
        )
        val saved = profileEdit().getOrThrow()
        if (!sameText(saved.favoriteMusic, value)) {
            throw ApiClient.ApiException("The server did not save the favorite music")
        }
        saved
    }

    /** Uploads the selected image to the real multipart `update_avatar` form. */
    suspend fun updateAvatar(context: Context, uri: Uri): Result<User> = runCatching {
        val mime = context.contentResolver.getType(uri)?.lowercase().orEmpty()
        if (mime !in setOf("image/jpeg", "image/png", "image/webp", "image/gif")) {
            throw ApiClient.ApiException("Choose a JPEG, PNG, WebP or GIF image")
        }
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw ApiClient.ApiException("Could not read that image")
        if (bytes.isEmpty()) throw ApiClient.ApiException("That image is empty")
        if (bytes.size > 10 * 1024 * 1024) {
            throw ApiClient.ApiException("Choose an image smaller than 10 MB")
        }

        val previous = currentAvatarFile()
        ApiClient.dashboardUpload(
            path = "profile.php",
            fields = mapOf("update_avatar" to "1"),
            filePart = "avatar",
            fileName = uploadFileName(displayName(context, uri), mime),
            mimeType = mime,
            bytes = bytes,
        )

        val response = ApiClient.ajax("get_profile")
        val p = response.optJSONObject("profile")
            ?: throw ApiClient.ApiException("The server did not return your profile")
        val userId = p.optInt("id", ApiClient.currentUserId)
        ApiClient.rememberUserId(userId)
        val updated = p.optString("avatar", "").takeIf { it.isNotBlank() && it != "null" }
            ?: throw ApiClient.ApiException("The server did not return a profile photo")
        if (previous.isNotBlank() && previous == updated) {
            throw ApiClient.ApiException("The server did not change the profile photo")
        }
        invalidateAvatar(userId)
        apiUser(
            id = userId,
            first = p.optString("first_name", ""),
            last = p.optString("last_name", ""),
            avatar = updated,
            status = p.optString("status", ""),
            friends = p.optInt("friends_count", 0),
            posts = p.optInt("posts_count", 0),
        )
    }

    /** Uploads a real MP4/WebM/OGG through the dashboard's CSRF-protected form. */
    suspend fun uploadVideo(
        context: Context,
        uri: Uri,
        title: String,
        description: String,
    ): Result<Video> = runCatching {
        val mime = context.contentResolver.getType(uri)?.lowercase().orEmpty()
        val allowed = setOf("video/mp4", "video/webm", "video/ogg", "application/ogg")
        if (mime !in allowed) {
            throw ApiClient.ApiException("Choose an MP4, WebM or OGG video")
        }
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw ApiClient.ApiException("Could not read that video")
        if (bytes.isEmpty()) throw ApiClient.ApiException("That video is empty")
        if (bytes.size > 100 * 1024 * 1024) {
            throw ApiClient.ApiException("Choose a video smaller than 100 MB")
        }
        if (title.isBlank()) throw ApiClient.ApiException("Enter a title for the video")

        val form = ApiClient.dashboardHtml("upload_video.php")
        val csrf = uploadCsrfRegex.first(form)
            ?: throw ApiClient.ApiException("Could not get the upload token from the server")
        val response = ApiClient.dashboardUpload(
            path = "upload_video.php",
            fields = mapOf(
                "csrf_token" to csrf,
                "title" to title.trim(),
                "description" to description.trim(),
            ),
            filePart = "video",
            fileName = videoFileName(displayName(context, uri), mime),
            mimeType = mime,
            bytes = bytes,
        )
        val error = uploadErrorRegex.first(response)?.let(::plainHtml).orEmpty()
        if (error.isNotBlank()) throw ApiClient.ApiException(error)
        val id = uploadedVideoIdRegex.first(response)
            ?: throw ApiClient.ApiException("The server did not return the new video")
        val savedTitle = uploadedTitleRegex.first(response)?.let(::plainHtml).orEmpty()
        if (savedTitle.isNotBlank() && !sameText(savedTitle, title)) {
            throw ApiClient.ApiException("The server did not save that title")
        }
        val loaded = video(id).getOrThrow()
        synchronized(videoListCache) { videoListCache.clear() }
        loaded
    }

    private suspend fun currentAvatarFile(): String {
        val p = ApiClient.ajax("get_profile").optJSONObject("profile") ?: return ""
        return p.optString("avatar", "").takeIf { it != "null" }.orEmpty()
    }

    private fun displayName(context: Context, uri: Uri): String? {
        if (uri.scheme != "content") return uri.lastPathSegment
        return context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null,
        )?.use { cursor ->
            val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
        }
    }

    private fun videoFileName(name: String?, mime: String): String {
        val original = name?.substringAfterLast('/').orEmpty()
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .take(120)
        val extension = original.substringAfterLast('.', "").lowercase()
        if (extension in setOf("mp4", "webm", "ogg")) return original
        val fallback = when (mime) {
            "video/webm" -> "webm"
            "video/ogg", "application/ogg" -> "ogg"
            else -> "mp4"
        }
        return "video.$fallback"
    }

    private fun attachmentFileName(name: String?, mime: String, fallback: String): String {
        val original = name?.substringAfterLast('/').orEmpty()
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .take(120)
        if (original.substringAfterLast('.', "").isNotBlank()) return original
        return "$fallback.${extensionForMime(mime)}"
    }

    /** The dashboard derives video titles from the uploaded file name. */
    private fun randomVideoFileName(mime: String): String {
        val id = UUID.randomUUID().toString().replace("-", "").take(12)
        return "video_$id.${extensionForMime(mime)}"
    }

    private fun extensionForMime(mime: String): String = when (mime) {
        "image/png" -> "png"
        "image/webp" -> "webp"
        "image/gif" -> "gif"
        "image/jpeg", "image/jpg" -> "jpg"
        "audio/mpeg", "audio/mp3" -> "mp3"
        "audio/x-wav", "audio/wav" -> "wav"
        "audio/ogg" -> "ogg"
        "audio/mp4", "audio/x-m4a" -> "m4a"
        "video/webm" -> "webm"
        "video/ogg", "application/ogg" -> "ogg"
        "video/quicktime" -> "mov"
        "video/mp4" -> "mp4"
        else -> "bin"
    }

    private fun readAttachment(
        context: Context,
        uri: Uri,
        maxBytes: Int,
        label: String,
    ): ByteArray {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw ApiClient.ApiException("Could not read that $label")
        if (bytes.isEmpty()) throw ApiClient.ApiException("That $label is empty")
        if (bytes.size > maxBytes) {
            throw ApiClient.ApiException("The $label is too large (max ${maxBytes / 1024 / 1024} MB)")
        }
        return bytes
    }

    private fun uploadFileName(name: String?, mime: String): String {
        val original = name?.substringAfterLast('/').orEmpty()
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .take(120)
        val extension = original.substringAfterLast('.', "").lowercase()
        if (extension in setOf("jpg", "jpeg", "png", "webp", "gif")) return original
        val fallback = when (mime) {
            "image/png" -> "png"
            "image/webp" -> "webp"
            "image/gif" -> "gif"
            else -> "jpg"
        }
        return "avatar.$fallback"
    }

    private fun parseProfileEdit(html: String): ProfileEdit = ProfileEdit(
        firstName = profileFirstNameRegex.first(html)?.let(::oneLine).orEmpty(),
        lastName = profileLastNameRegex.first(html)?.let(::oneLine).orEmpty(),
        status = profileStatusRegex.first(html)?.let(::plainHtml).orEmpty(),
        favoriteMusic = favoriteMusicRegex.first(html)?.let(::plainHtml).orEmpty(),
    )

    suspend fun videos(sort: VideoSort): Result<List<Video>> = runCatching {
        val html = ApiClient.dashboardHtml("my_videos.php?sort=${sort.value}")
        val loaded = parseVideoCards(html)
        cacheVideos(sort, loaded)
        loaded
    }

    suspend fun video(id: String): Result<Video> = runCatching {
        val html = ApiClient.dashboardHtml("video.php?id=$id&v=2")
        val loaded = parseVideoDetail(id, html)
        cacheVideo(loaded)
        loaded
    }

    /** The dashboard video page toggles its like with a form POST and redirects back. */
    suspend fun toggleVideoLike(id: String): Result<Video> = runCatching {
        ApiClient.dashboardPost(
            "video.php?id=$id&v=2",
            mapOf("like" to "1", "timestamp" to "0"),
        )
        video(id).getOrThrow()
    }

    private val videoCardRegex = Regex(
        """<div class="vdcrd"[^>]*video\.php\?id=(\d+)[^>]*>(.*?)<div class="views">([^<]*)</div>""",
        RegexOption.DOT_MATCHES_ALL,
    )
    private val videoTitleRegex = Regex("""<div class="video-title">(.*?)</div>""", RegexOption.DOT_MATCHES_ALL)
    private val ogTitleRegex = Regex("""<meta property="og:title" content="([^"]*)"""")
    private val videoSrcRegex = Regex("""<video[^>]*data-src="([^"]+)"""")
    private val videoPosterRegex = Regex("""<video[^>]*poster="([^"]+)"""")
    private val uploaderRegex = Regex("""Загрузил:\s*<a href="profile\.php\?id=(\d+)">([^<]+)</a>""", RegexOption.DOT_MATCHES_ALL)
    private val viewsDetailRegex = Regex("""<span class="video-views">•\s*(\d+)\s*просмотров""")
    private val likesRegex = Regex("""Лайк\s*(\d+)""")
    private val videoLikeButtonRegex = Regex("""<button[^>]*class="([^"]*like-btn[^"]*)"[^>]*>\s*Лайк""")
    private val descriptionRegex = Regex("""<div class="video-description">(.*?)</div>""", RegexOption.DOT_MATCHES_ALL)

    private fun Regex.first(source: String): String? = find(source)?.groupValues?.get(1)

    private fun plainHtml(value: String): String =
        Html.fromHtml(value, Html.FROM_HTML_MODE_LEGACY).toString().trim()

    private fun oneLine(value: String): String =
        plainHtml(value).replace(Regex("""\s+"""), " ").trim()

    private fun sameText(saved: String, sent: String): Boolean =
        saved.trim().replace("\r\n", "\n") == sent.trim().replace("\r\n", "\n")

    private fun dashboardMediaUrl(path: String?): String? {
        if (path.isNullOrBlank()) return null
        if (path.startsWith("http://") || path.startsWith("https://")) return path
        return "${ApiClient.baseUrl}/dashboard/${Uri.encode(path, "/-._~")}"
    }

    private fun parseVideoCards(html: String): List<Video> = videoCardRegex.findAll(html).map { card ->
        val body = card.groupValues[2]
        val thumb = Regex("""<img src="([^"]+)"""").first(body)
        val title = Regex("""<div class="title">(.*?)</div>""", RegexOption.DOT_MATCHES_ALL).first(body)
        val author = Regex("""avatars/[^"]+"[^>]*>\s*([^<]+?)\s*</div>""", RegexOption.DOT_MATCHES_ALL).first(body)
        val authorId = Regex("""avatars/avatar_(\d+)_""").first(body)
        val views = Regex("""(\d+)""").first(card.groupValues[3])?.toIntOrNull() ?: 0
        Video(
            id = card.groupValues[1],
            title = title?.let(::oneLine).orEmpty().ifBlank { "Untitled video" },
            author = author?.let(::oneLine).orEmpty().ifBlank { "Unknown author" },
            authorId = authorId.orEmpty(),
            views = views,
            thumbnailUrl = dashboardMediaUrl(thumb),
        )
    }.toList()

    private fun parseVideoDetail(id: String, html: String): Video {
        val uploader = uploaderRegex.find(html)
        val description = descriptionRegex.first(html)?.let(::plainHtml).orEmpty()
        val base = cachedVideos(VideoSort.Popular)?.firstOrNull { it.id == id }
            ?: cachedVideos(VideoSort.New)?.firstOrNull { it.id == id }
        val title = (videoTitleRegex.first(html) ?: ogTitleRegex.first(html))
            ?.let(::oneLine)
            .orEmpty()
            .ifBlank { base?.title ?: "Video $id" }
        val author = uploader?.groupValues?.get(2)?.let(::oneLine)
            .orEmpty()
            .ifBlank { base?.author ?: "Unknown author" }
        val authorId = uploader?.groupValues?.get(1).orEmpty().ifBlank { base?.authorId.orEmpty() }
        return Video(
            id = id,
            title = title,
            author = author,
            authorId = authorId,
            views = viewsDetailRegex.first(html)?.toIntOrNull() ?: base?.views ?: 0,
            likes = likesRegex.first(html)?.toIntOrNull() ?: base?.likes ?: 0,
            isLiked = videoLikeButtonRegex.first(html)?.contains("liked") ?: base?.isLiked ?: false,
            thumbnailUrl = videoPosterRegex.first(html)?.let(::dashboardMediaUrl) ?: base?.thumbnailUrl,
            videoUrl = videoSrcRegex.first(html)?.let(::dashboardMediaUrl),
            description = description,
        )
    }

    /** Publishes through the real multipart post composer, including optional media. */
    suspend fun createPost(
        context: Context,
        draft: PostDraft,
    ): Result<Boolean> = runCatching {
        val text = draft.text.trim()
        val hasMedia = draft.image != null || draft.audio != null || draft.video != null
        if (text.isBlank() && !hasMedia) {
            throw ApiClient.ApiException("Write something or attach a file")
        }
        if (text.length > 2000) throw ApiClient.ApiException("Posts are limited to 2000 characters")

        val files = mutableListOf<ApiClient.UploadFile>()
        draft.image?.let { uri ->
            val mime = context.contentResolver.getType(uri)?.lowercase().orEmpty()
            if (!mime.startsWith("image/")) {
                throw ApiClient.ApiException("Choose a photo for the image attachment")
            }
            files += ApiClient.UploadFile(
                part = "image",
                fileName = attachmentFileName(displayName(context, uri), mime, "photo"),
                mimeType = mime,
                bytes = readAttachment(context, uri, 20 * 1024 * 1024, "photo"),
            )
        }
        draft.audio?.let { uri ->
            val mime = context.contentResolver.getType(uri)?.lowercase().orEmpty()
            if (!mime.startsWith("audio/")) {
                throw ApiClient.ApiException("Choose an audio file for the audio attachment")
            }
            files += ApiClient.UploadFile(
                part = "audio",
                fileName = attachmentFileName(displayName(context, uri), mime, "audio"),
                mimeType = mime,
                bytes = readAttachment(context, uri, 50 * 1024 * 1024, "audio file"),
            )
        }
        draft.video?.let { uri ->
            val mime = context.contentResolver.getType(uri)?.lowercase().orEmpty()
            if (!mime.startsWith("video/") && mime != "application/ogg") {
                throw ApiClient.ApiException("Choose a video for the video attachment")
            }
            files += ApiClient.UploadFile(
                part = "video",
                fileName = randomVideoFileName(mime),
                mimeType = mime,
                bytes = readAttachment(context, uri, 100 * 1024 * 1024, "video"),
            )
        }

        val response = ApiClient.dashboardUploadMulti(
            path = "post.php",
            fields = mapOf("message" to text),
            files = files,
        )
        val feed = response.substringAfter("<h2>Последние записи</h2>", response)
        val newId = Regex("""id="post-(\d+)"""").first(feed)
            ?: throw ApiClient.ApiException("The server did not confirm the post")
        val saved = posts(limit = 20).getOrThrow().firstOrNull { it.id == newId }
            ?: throw ApiClient.ApiException("The post was not saved")
        if (!sameText(saved.text, text)) {
            throw ApiClient.ApiException("The server did not save that message")
        }
        if (draft.image != null && saved.imageUrl.isNullOrBlank()) {
            throw ApiClient.ApiException("The server did not save the photo")
        }
        if (draft.audio != null && saved.audioUrl.isNullOrBlank()) {
            throw ApiClient.ApiException("The server did not save the audio")
        }
        if (draft.video != null && saved.videoId.isNullOrBlank()) {
            throw ApiClient.ApiException("The server did not save the video")
        }
        true
    }

    suspend fun sendMessage(toUserId: Int, text: String): Result<Boolean> = runCatching {
        ApiClient.ajax(
            "send_message",
            mapOf("to_user_id" to toUserId.toString(), "message" to text),
            post = true,
        ).optBoolean("success")
    }

    suspend fun addComment(postId: Int, text: String): Result<Boolean> = runCatching {
        val response = ApiClient.comment(postId, text)
        val success = when {
            response.has("error") -> false
            response.has("success") -> response.optBoolean("success")
            else -> true
        }
        if (!success) {
            throw IllegalStateException(response.optString("error", "Comment was not saved"))
        }
        true
    }

    suspend fun addFriend(userId: Int): Result<Boolean> = runCatching {
        val response = ApiClient.ajax(
            "add_friend",
            mapOf("friend_id" to userId.toString()),
            post = true,
        )
        val error = response.optString("error", "")
        if (error.isNotBlank()) throw IllegalStateException(error)
        response.optBoolean("success", true)
    }

    suspend fun friendRequest(userId: Int, accept: Boolean): Result<Boolean> = runCatching {
        val method = if (accept) "friends.acceptRequest" else "friends.rejectRequest"
        val response = ApiClient.router(
            method,
            mapOf("user_id" to userId.toString()),
            post = true,
        )
        val error = response.optJSONObject("error")
        if (error != null) {
            throw IllegalStateException(
                error.optString("error_msg", "Friend request could not be updated"),
            )
        }
        val success = response.optJSONObject("response")?.optBoolean("success") == true
        if (!success) throw IllegalStateException("Friend request was not updated")
        true
    }

    private fun apiUser(
        id: Int,
        first: String,
        last: String,
        avatar: String?,
        city: String = "",
        status: String = "",
        online: Boolean = false,
        friends: Int = 0,
        posts: Int = 0,
        verified: Boolean = false,
        isDeveloper: Boolean = false,
    ): User {
        val name = "$first $last".trim().ifBlank { "Unknown user" }
        val from: Long
        val to: Long
        val palette = longArrayOf(
            0xFF5B7CF5, 0xFFF59B5A, 0xFF4FC3A1, 0xFF8E7CF6,
            0xFFFF8FA3, 0xFF63B8FF, 0xFFFFC46B, 0xFF7ED7C1,
        )
        val index = kotlin.math.abs(id) % palette.size
        from = palette[index]
        to = palette[(index + 3) % palette.size]
        return User(
            id = id.toString(),
            name = name,
            city = city,
            status = status,
            avatarFrom = from,
            avatarTo = to,
            online = online,
            friends = friends,
            postsCount = posts,
            mutual = 0,
            avatarUrl = avatar?.takeIf { it.isNotBlank() && it != "null" }?.let(ApiClient::avatarUrl),
            verified = verified,
            isDeveloper = isDeveloper,
        )
    }

    private fun prettyTime(raw: String?): String {
        val value = raw?.trim().orEmpty()
        if (value.isBlank() || value == "null") return ""
        return when {
            value.contains(" ") -> value.substringAfter(" ").take(5)
            value.length > 10 -> value.take(10)
            else -> value
        }
    }

    private fun JSONArray?.objects(): List<JSONObject> {
        if (this == null) return emptyList()
        return (0 until length()).mapNotNull { optJSONObject(it) }
    }

    private suspend fun commentAvatar(userId: Int): String {
        if (userId <= 0) return ""
        synchronized(commentAvatarCache) { commentAvatarCache[userId] }?.let { return it }
        val resolved = cachedUserProfile(userId.toString())?.user?.avatarUrl
            ?: userProfile(userId.toString()).getOrNull()?.user?.avatarUrl.orEmpty()
        synchronized(commentAvatarCache) { commentAvatarCache[userId] = resolved }
        return resolved
    }

    private suspend fun commentBadges(userId: Int): Pair<Boolean, Boolean> {
        cachedUserProfile(userId.toString())?.user?.let { return it.verified to it.isDeveloper }
        return badgesForUser(userId)
    }

    private val commentImageTag = Regex(
        """<img[^>]+src=["']([^"']+)["']""",
        setOf(RegexOption.IGNORE_CASE),
    )
    private val commentImageLink = Regex(
        """https?://[^\s"'<>]+?\.(?:png|jpe?g|gif|webp|bmp)(?:\?[^\s"'<>]*)?""",
        setOf(RegexOption.IGNORE_CASE),
    )

    /** Comment images are embedded in `message_html` or posted as plain image links. */
    private fun commentImages(json: JSONObject): List<String> {
        val html = json.optString("message_html", "")
        val text = json.optString("message", "")
        return (commentImageTag.findAll(html).map { it.groupValues[1] } +
            commentImageLink.findAll(text).map { it.value })
            .map { ApiClient.resolveUrl(it.replace("&amp;", "&")) }
            .filter { it.isNotBlank() }
            .distinct()
            .toList()
    }

    private suspend fun JSONArray?.comments(): List<PostComment> = objects().map { c ->
        val authorId = c.optInt("user_id")
        val badges = commentBadges(authorId)
        PostComment(
            id = c.optInt("id").toString(),
            author = apiUser(
                id = authorId,
                first = c.optString("first_name", ""),
                last = c.optString("last_name", ""),
                avatar = commentAvatar(authorId),
                verified = badges.first,
                isDeveloper = badges.second,
            ),
            text = c.optString("message", ""),
            time = prettyTime(c.optString("created_at", "")),
            imageUrls = commentImages(c),
        )
    }

    /** Builds the signed-in user from the login response before the profile loads. */
    fun loginUser(json: JSONObject?): User? {
        if (json == null) return null
        return apiUser(
            id = json.optInt("id", ApiClient.currentUserId),
            first = json.optString("first_name", ""),
            last = json.optString("last_name", ""),
            avatar = json.optString("avatar", ""),
        )
    }
}
