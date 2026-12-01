package com.novkontakt.expressive.ui

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Badge
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novkontakt.expressive.data.Chat
import com.novkontakt.expressive.data.ChatMessage
import com.novkontakt.expressive.data.FriendRequest
import com.novkontakt.expressive.data.Post
import com.novkontakt.expressive.data.ProfileEdit
import com.novkontakt.expressive.data.ThemeMode
import com.novkontakt.expressive.data.User
import com.novkontakt.expressive.data.UserProfile
import com.novkontakt.expressive.data.Video
import com.novkontakt.expressive.data.VideoSort
import com.novkontakt.expressive.data.network.ApiClient
import com.novkontakt.expressive.data.network.Repository
import com.novkontakt.expressive.ui.components.FullscreenImage
import com.novkontakt.expressive.ui.screens.ChatScreen
import com.novkontakt.expressive.ui.screens.EditProfileScreen
import com.novkontakt.expressive.ui.screens.FeedScreen
import com.novkontakt.expressive.ui.screens.FriendsScreen
import com.novkontakt.expressive.ui.screens.MessagesScreen
import com.novkontakt.expressive.ui.screens.NewPostSheet
import com.novkontakt.expressive.ui.screens.PostDetailSheet
import com.novkontakt.expressive.ui.screens.ProfileScreen
import com.novkontakt.expressive.ui.screens.SearchScreen
import com.novkontakt.expressive.ui.screens.SettingsScreen
import com.novkontakt.expressive.ui.screens.UserProfileScreen
import com.novkontakt.expressive.ui.screens.UploadVideoScreen
import com.novkontakt.expressive.ui.screens.VideoPlayerScreen
import com.novkontakt.expressive.ui.screens.VideosScreen
import com.novkontakt.expressive.ui.screens.WelcomeScreen
import com.novkontakt.expressive.ui.theme.NovKontaktTheme
import kotlinx.coroutines.launch

private sealed interface Overlay {
    data object NewPost : Overlay
    data class PostDetail(val post: Post) : Overlay
}

private val tabs = listOf(
    Triple("News", Icons.Filled.Home, "Feed"),
    Triple("Chats", Icons.Filled.Email, "Chats"),
    Triple("Friends", Icons.Filled.People, "Friends"),
    Triple("Videos", Icons.Filled.VideoLibrary, "Videos"),
    Triple("Profile", Icons.Filled.Person, "Profile"),
)

@Composable
fun NovKontaktApp() {
    val activity = LocalContext.current as? Activity
    val context = activity?.applicationContext ?: LocalContext.current.applicationContext

    // Reads the persisted PHPSESSID/token before any auth or navigation decision.
    remember(context) { ApiClient.init(context) }

    val hasSession = ApiClient.session() != null || ApiClient.token() != null
    val hasSavedLogin = remember(context) { ApiClient.savedCredentials() != null }
    val cached = remember { Repository.cached() }

    var signedIn by rememberSaveable { mutableStateOf(false) }
    var restoring by remember {
        mutableStateOf((hasSession || hasSavedLogin) && !(signedIn && cached != null))
    }
    var dataLoaded by remember { mutableStateOf(signedIn && cached != null) }
    var authLoading by remember { mutableStateOf(false) }
    var authError by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var openChatKey by rememberSaveable { mutableStateOf<String?>(null) }
    var openChatUserId by rememberSaveable { mutableStateOf<String?>(null) }
    var openChatUserName by rememberSaveable { mutableStateOf<String?>(null) }
    var overlayKey by rememberSaveable { mutableStateOf<String?>(null) }
    var openVideoKey by rememberSaveable { mutableStateOf<String?>(null) }
    var openProfileId by rememberSaveable { mutableStateOf<String?>(null) }
    var openProfileName by rememberSaveable { mutableStateOf<String?>(null) }
    var openProfileAvatar by rememberSaveable { mutableStateOf<String?>(null) }
    var openProfile by remember { mutableStateOf<UserProfile?>(openProfileId?.let(Repository::cachedUserProfile)) }
    var videoSort by rememberSaveable {
        mutableStateOf(if (signedIn) cached?.videoSort ?: VideoSort.Popular else VideoSort.Popular)
    }
    var videoDetail by remember { mutableStateOf(openVideoKey?.let(Repository::cachedVideo)) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showEditProfile by rememberSaveable { mutableStateOf(false) }
    var avatarUploading by rememberSaveable { mutableStateOf(false) }
    var showSearch by rememberSaveable { mutableStateOf(false) }
    var showUploadVideo by rememberSaveable { mutableStateOf(false) }
    var uploadingVideo by rememberSaveable { mutableStateOf(false) }
    var fullscreenImage by rememberSaveable { mutableStateOf<String?>(null) }
    var themeName by rememberSaveable { mutableStateOf(ThemeMode.System.name) }
    var dynamicColor by rememberSaveable { mutableStateOf(true) }

    var profile by remember { mutableStateOf<User?>(if (signedIn) cached?.profile else null) }
    var profileStatus by remember {
        mutableStateOf(if (signedIn) cached?.profileStatus.orEmpty() else "")
    }
    var posts by remember {
        mutableStateOf(if (signedIn) cached?.posts.orEmpty() else emptyList())
    }
    var chats by remember {
        mutableStateOf(if (signedIn) cached?.chats.orEmpty() else emptyList())
    }
    var friendList by remember {
        mutableStateOf(if (signedIn) cached?.friends.orEmpty() else emptyList())
    }
    var requests by remember {
        mutableStateOf(if (signedIn) cached?.requests.orEmpty() else emptyList())
    }
    var videos by remember {
        mutableStateOf(if (signedIn) cached?.videos.orEmpty() else emptyList())
    }
    var counters by remember {
        mutableStateOf(if (signedIn) (cached?.counters ?: Repository.Counters()) else Repository.Counters())
    }
    var profileEdit by remember {
        mutableStateOf(if (signedIn) Repository.cachedProfileEdit() else null)
    }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var searchResults by remember {
        mutableStateOf(
            when {
                !signedIn -> emptyList()
                searchQuery.isBlank() -> friendList
                else -> Repository.cachedSearch(searchQuery.trim()).orEmpty()
            },
        )
    }
    val conversations = remember {
        mutableStateMapOf<String, List<ChatMessage>>().apply {
            if (!signedIn) return@apply
            cached?.chats?.forEach { chat ->
                val userId = chat.user.id.toIntOrNull()
                val loaded = userId?.let(Repository::cachedMessages)
                if (loaded != null) put(chat.id, loaded)
            }
            val chatKey = openChatKey
            val chatUserId = openChatUserId?.toIntOrNull()
            if (chatKey != null && chatUserId != null) {
                val loaded = Repository.cachedMessages(chatUserId)
                if (loaded != null) put(chatKey, loaded)
            }
        }
    }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    fun copyError(message: String) {
        val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
        clipboard.setPrimaryClip(ClipData.newPlainText("Error message", message))
    }

    /** Shows a failure with a real Copy action so the server message can be shared. */
    suspend fun showError(message: String) {
        val result = snackbarHostState.showSnackbar(
            message = message,
            actionLabel = "Copy",
            withDismissAction = true,
            duration = SnackbarDuration.Long,
        )
        if (result == SnackbarResult.ActionPerformed) copyError(message)
    }

    val themeMode = runCatching { ThemeMode.valueOf(themeName) }
        .getOrDefault(ThemeMode.System)

    val overlay = when (val key = overlayKey) {
        null -> null
        "new_post" -> Overlay.NewPost
        else -> posts.firstOrNull { it.id == key }?.let { post -> Overlay.PostDetail(post) }
    }

    val openChat = openChatKey?.let { key ->
        chats.firstOrNull { it.id == key } ?: openChatUserId?.let { userId ->
            Chat(
                id = key,
                user = User(
                    id = userId,
                    name = openChatUserName?.takeIf { it.isNotBlank() } ?: "Unknown user",
                    city = "",
                    status = "",
                    avatarFrom = 0xFF5B7CF5,
                    avatarTo = 0xFFB16AE8,
                ),
                preview = "Start a conversation",
                time = "Now",
            )
        }
    }

    val openVideo = openVideoKey?.let { key ->
        videoDetail?.takeIf { it.id == key }
            ?: Repository.cachedVideo(key)
            ?: videos.firstOrNull { it.id == key }
    }

    suspend fun loadRemoteData(initialProfile: User? = null) {
        Repository.refreshDashboardBadges()
        var failed = false
        var loadedProfile = initialProfile
        var loadedStatus = initialProfile?.status.orEmpty()

        if (loadedProfile == null) {
            Repository.profile().onSuccess { loaded ->
                loadedProfile = loaded
                loadedStatus = loaded.status
                profile = loaded
                profileStatus = loaded.status
            }.onFailure { failed = true }
        } else {
            profile = loadedProfile
            profileStatus = loadedStatus
        }

        val loadedPosts = Repository.posts().getOrElse { failed = true; emptyList() }
        val loadedChats = Repository.dialogs().getOrElse { failed = true; emptyList() }
        val loadedFriends = Repository.friends().getOrElse { failed = true; emptyList() }
        val loadedRequests = Repository.requests().getOrElse { failed = true; emptyList() }
        val loadedVideos = Repository.videos(videoSort).getOrElse { failed = true; emptyList() }
        val loadedCounters = Repository.counters().getOrElse {
            failed = true
            Repository.Counters()
        }

        posts = loadedPosts
        chats = loadedChats
        friendList = loadedFriends
        requests = loadedRequests
        videos = loadedVideos
        counters = loadedCounters
        dataLoaded = true

        val finalProfile = loadedProfile
        if (!failed && finalProfile != null) {
            Repository.cache(
                Repository.Snapshot(
                    profile = finalProfile,
                    profileStatus = loadedStatus,
                    posts = loadedPosts,
                    chats = loadedChats,
                    friends = loadedFriends,
                    requests = loadedRequests,
                    counters = loadedCounters,
                    videos = loadedVideos,
                    videoSort = videoSort,
                ),
            )
        }
        if (failed) showError("Could not refresh all data from the server")
    }

    fun closeChat() {
        openChatKey = null
        openChatUserId = null
        openChatUserName = null
    }

    fun closeVideo() {
        openVideoKey = null
        videoDetail = null
    }

    fun closeUserProfile() {
        openProfileId = null
        openProfileName = null
        openProfileAvatar = null
        openProfile = null
    }

    fun savedProfileUser(): User? {
        val id = openProfileId ?: return null
        return User(
            id = id,
            name = openProfileName?.takeIf { it.isNotBlank() } ?: "User",
            city = "",
            status = "",
            avatarFrom = 0xFF5B7CF5,
            avatarTo = 0xFFF59B5A,
            avatarUrl = openProfileAvatar,
        )
    }

    fun openUserProfile(user: User) {
        if (user.id == ApiClient.currentUserId.toString()) {
            overlayKey = null
            closeVideo()
            closeChat()
            closeUserProfile()
            showSearch = false
            showSettings = false
            showEditProfile = false
            showUploadVideo = false
            selectedTab = 4
            return
        }
        overlayKey = null
        closeVideo()
        closeChat()
        showSearch = false
        showSettings = false
        showEditProfile = false
        showUploadVideo = false
        openProfileId = user.id
        openProfileName = user.name
        openProfileAvatar = user.avatarUrl
        openProfile = Repository.cachedUserProfile(user.id)
        scope.launch {
            Repository.userProfile(user.id)
                .onSuccess { openProfile = it }
                .onFailure { showError("Could not load this profile") }
        }
    }

    fun openUserProfile(id: String, name: String) {
        openUserProfile(
            User(
                id = id,
                name = name.ifBlank { "User" },
                city = "",
                status = "",
                avatarFrom = 0xFF5B7CF5,
                avatarTo = 0xFFF59B5A,
            ),
        )
    }

    fun openVideoPlayer(video: Video) {
        openVideoKey = video.id
        videoDetail = Repository.cachedVideo(video.id) ?: video
        if (videoDetail?.videoUrl != null) return
        scope.launch {
            Repository.video(video.id)
                .onSuccess { loaded ->
                    Repository.cacheVideo(loaded)
                    videoDetail = loaded
                }
                .onFailure { showError("Could not load this video") }
        }
    }

    /** Opens a video referenced by a post attachment using the real video page. */
    fun openVideoId(id: String) {
        scope.launch {
            val result = Repository.cachedVideo(id)?.let { Result.success(it) } ?: Repository.video(id)
            result
                .onSuccess { openVideoPlayer(it) }
                .onFailure { showError("Could not load this video") }
        }
    }

    fun toggleVideoLike(video: Video) {
        scope.launch {
            Repository.toggleVideoLike(video.id)
                .onSuccess { loaded ->
                    Repository.cacheVideo(loaded)
                    videoDetail = loaded
                    videos = videos.map { item ->
                        if (item.id == loaded.id) {
                            item.copy(likes = loaded.likes, isLiked = loaded.isLiked)
                        } else {
                            item
                        }
                    }
                }
                .onFailure { error ->
                    showError(
                        error.message ?: "Could not update the like",
                    )
                }
        }
    }

    fun applyProfileEdit(saved: ProfileEdit) {
        profileEdit = saved
        val displayName = listOf(saved.firstName, saved.lastName)
            .filter { it.isNotBlank() }
            .joinToString(" ")
        if (displayName.isNotBlank()) profile = profile?.copy(name = displayName)
        profileStatus = saved.status
        Repository.cached()?.let { snapshot ->
            Repository.cache(
                snapshot.copy(
                    profile = snapshot.profile?.let { user ->
                        if (displayName.isNotBlank()) user.copy(name = displayName) else user
                    },
                    profileStatus = saved.status,
                ),
            )
        }
    }

    fun openEditProfile() {
        showEditProfile = true
        if (profileEdit != null) return
        scope.launch {
            Repository.profileEdit()
                .onSuccess { profileEdit = it }
                .onFailure { showError("Could not load your profile for editing") }
        }
    }

    fun saveProfile(edit: ProfileEdit) {
        scope.launch {
            Repository.updateProfile(edit)
                .onSuccess { saved ->
                    applyProfileEdit(saved)
                    snackbarHostState.showSnackbar("Profile saved")
                }
                .onFailure { error ->
                    showError(error.message ?: "Could not save profile")
                }
        }
    }

    fun saveFavoriteMusic(value: String) {
        scope.launch {
            Repository.updateFavoriteMusic(value)
                .onSuccess { saved ->
                    profileEdit = saved
                    snackbarHostState.showSnackbar("Favorite music saved")
                }
                .onFailure { error ->
                    showError(error.message ?: "Could not save favorite music")
                }
        }
    }

    fun changeAvatar(uri: Uri) {
        if (avatarUploading) return
        avatarUploading = true
        scope.launch {
            try {
                val result = Repository.updateAvatar(context, uri)
                if (result.isSuccess) {
                    loadRemoteData()
                    snackbarHostState.showSnackbar("Profile photo updated")
                } else {
                    showError(
                        result.exceptionOrNull()?.message ?: "Could not change profile photo",
                    )
                }
            } finally {
                avatarUploading = false
            }
        }
    }

    fun uploadVideo(uri: Uri, title: String, description: String) {
        if (uploadingVideo) return
        uploadingVideo = true
        scope.launch {
            try {
                val result = Repository.uploadVideo(context, uri, title, description)
                if (result.isSuccess) {
                    showUploadVideo = false
                    videoSort = VideoSort.New
                    loadRemoteData()
                    snackbarHostState.showSnackbar("Video uploaded")
                } else {
                    showError(
                        result.exceptionOrNull()?.message ?: "Could not upload video",
                    )
                }
            } finally {
                uploadingVideo = false
            }
        }
    }

    fun openConversation(chat: Chat) {
        openChatKey = chat.id
        openChatUserId = chat.user.id
        openChatUserName = chat.user.name
        val userId = chat.user.id.toIntOrNull()
        if (userId == null) {
            conversations[chat.id] = emptyList()
            return
        }
        val cachedMessages = Repository.cachedMessages(userId)
        if (cachedMessages != null) {
            conversations[chat.id] = cachedMessages
            return
        }
        scope.launch {
            Repository.messages(userId)
                .onSuccess { conversations[chat.id] = it }
                .onFailure { showError("Could not load messages") }
        }
    }

    fun openUserChat(user: User) {
        closeUserProfile()
        openConversation(Chat(user.id, user, "Start a conversation", "Now"))
    }

    /** Starts a fresh server session from saved credentials before showing a login error. */
    suspend fun restoreSession(credentials: Pair<String, String>?): Boolean {
        var restored = false
        var reauthMessage: String? = null

        if (credentials != null) {
            val result = runCatching {
                val response = ApiClient.login(credentials.first, credentials.second)
                // The access token is optional for the dashboard, but keep it current too.
                runCatching { ApiClient.token(credentials.first, credentials.second) }
                ApiClient.persist(context)
                response
            }
            result.onSuccess { response ->
                val user = Repository.loginUser(response.optJSONObject("user"))
                if (user != null) {
                    Repository.clearCache()
                    profile = user
                    profileStatus = user.status
                    authError = null
                    signedIn = true
                    loadRemoteData(user)
                    restored = true
                } else {
                    reauthMessage = "The server did not return your profile"
                }
            }.onFailure { error ->
                reauthMessage = if (error is ApiClient.InvalidCredentials) {
                    ApiClient.clearCredentials()
                    error.message?.takeIf { it.isNotBlank() }
                        ?: "Saved sign-in is no longer valid — please log in again"
                } else {
                    // Network failure: keep the credentials and try the existing cookie below.
                    error.message?.takeIf { it.isNotBlank() }
                        ?: "Could not restore your session — please try again"
                }
            }
        }
        if (restored) return true

        if (!hasSession) {
            authError = reauthMessage ?: "Please log in to continue"
            return false
        }

        Repository.profile().onSuccess { loaded ->
            profile = loaded
            profileStatus = loaded.status
            authError = null
            signedIn = true
            loadRemoteData(loaded)
            restored = true
        }.onFailure { error ->
            if (error is ApiClient.SessionExpired) {
                ApiClient.clearSession()
                ApiClient.persist(context)
                Repository.clearCache()
            }
            authError = when {
                error is ApiClient.SessionExpired -> reauthMessage
                    ?: "Session expired — please log in again"
                else -> error.message?.takeIf { it.isNotBlank() }
                    ?: reauthMessage
                    ?: "Could not restore your session — please try again"
            }
        }
        return restored
    }

    LaunchedEffect(Unit) {
        val credentials = ApiClient.savedCredentials()
        if (!hasSession && credentials == null) {
            Repository.clearCache()
            signedIn = false
            restoring = false
            return@LaunchedEffect
        }

        // Rotation: saved auth state plus the in-memory snapshot means no network reload.
        if (signedIn && Repository.cached() != null) {
            authError = null
            dataLoaded = true
            restoring = false
            return@LaunchedEffect
        }

        if (!restoreSession(credentials)) {
            dataLoaded = false
            signedIn = false
            closeChat()
            closeVideo()
            overlayKey = null
        }
        restoring = false
    }

    LaunchedEffect(openChat?.id, openChat?.user?.id, signedIn, dataLoaded) {
        val chat = openChat ?: return@LaunchedEffect
        if (!signedIn || !dataLoaded) return@LaunchedEffect
        if (conversations.containsKey(chat.id)) return@LaunchedEffect
        val userId = chat.user.id.toIntOrNull() ?: return@LaunchedEffect
        Repository.messages(userId)
            .onSuccess { conversations[chat.id] = it }
            .onFailure { showError("Could not load messages") }
    }

    LaunchedEffect(openVideoKey, signedIn) {
        val key = openVideoKey ?: return@LaunchedEffect
        if (!signedIn || videoDetail?.videoUrl != null) return@LaunchedEffect
        val cached = Repository.cachedVideo(key)
        if (cached != null) {
            videoDetail = cached
            return@LaunchedEffect
        }
        Repository.video(key)
            .onSuccess { loaded ->
                Repository.cacheVideo(loaded)
                videoDetail = loaded
            }
            .onFailure { showError("Could not load this video") }
    }

    LaunchedEffect(videoSort, signedIn, dataLoaded) {
        if (!signedIn || !dataLoaded) return@LaunchedEffect
        val cachedList = Repository.cachedVideos(videoSort)
        if (cachedList != null) {
            videos = cachedList
            return@LaunchedEffect
        }
        Repository.videos(videoSort)
            .onSuccess { loaded -> videos = loaded }
            .onFailure { showError("Could not load videos") }
    }

    fun login(username: String, password: String) {
        if (username.isBlank() || password.isBlank()) {
            authError = "Enter your login and password"
            return
        }
        authLoading = true
        authError = null
        scope.launch {
            try {
                val response = ApiClient.login(username, password)
                if (!response.optBoolean("success")) {
                    throw IllegalStateException(response.optString("error", "Login failed"))
                }
                Repository.clearCache()
                profile = Repository.loginUser(response.optJSONObject("user"))
                profileStatus = ""
                dataLoaded = false
                runCatching { ApiClient.token(username, password) }
                ApiClient.persist(context)
                signedIn = true
                restoring = false
                loadRemoteData()
            } catch (e: Exception) {
                authError = e.message?.takeIf { it.isNotBlank() } ?: "Could not reach the server"
            } finally {
                authLoading = false
            }
        }
    }

    LaunchedEffect(searchQuery, signedIn) {
        if (!signedIn) return@LaunchedEffect
        if (searchQuery.isBlank()) {
            searchResults = friendList
            return@LaunchedEffect
        }
        val query = searchQuery.trim()
        val cachedResults = Repository.cachedSearch(query)
        if (cachedResults != null) {
            searchResults = cachedResults
            return@LaunchedEffect
        }
        Repository.search(query).onSuccess { searchResults = it }
    }

    val darkTheme = when (themeMode) {
        ThemeMode.System -> androidx.compose.foundation.isSystemInDarkTheme()
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }

    NovKontaktTheme(darkTheme = darkTheme, dynamicColor = dynamicColor) {
        val backgroundArgb = MaterialTheme.colorScheme.background.toArgb()
        LaunchedEffect(backgroundArgb) {
            activity?.window?.setBackgroundDrawable(ColorDrawable(backgroundArgb))
        }

        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            BackHandler(
                enabled = fullscreenImage != null || overlay != null || showEditProfile ||
                    openProfileId != null || openVideo != null || openChat != null ||
                    showSettings || showSearch || showUploadVideo,
            ) {
                when {
                    fullscreenImage != null -> fullscreenImage = null
                    overlay != null -> overlayKey = null
                    showEditProfile -> showEditProfile = false
                    openProfileId != null -> closeUserProfile()
                    openVideo != null -> closeVideo()
                    openChat != null -> closeChat()
                    showSettings -> showSettings = false
                    showSearch -> showSearch = false
                    showUploadVideo -> showUploadVideo = false
                }
            }

            if (restoring) {
                LoadingScreen()
            } else {
                when {
                    !signedIn -> WelcomeScreen(
                        loading = authLoading,
                        error = authError,
                        savedLogin = ApiClient.savedLogin,
                        onLogin = { username, password -> login(username, password) },
                        onForgotPassword = {
                            runCatching {
                                context.startActivity(
                                    Intent(
                                        Intent.ACTION_VIEW,
                                        Uri.parse("${ApiClient.baseUrl}/dashboard/forgot_password.php"),
                                    ),
                                )
                            }
                        },
                        onCopyError = { message -> copyError(message) },
                    )

                    showSettings -> SettingsScreen(
                        themeMode = themeMode,
                        dynamicColor = dynamicColor,
                        onThemeMode = { themeName = it.name },
                        onDynamicColor = { dynamicColor = it },
                        onBack = { showSettings = false },
                        onSignOut = {
                            ApiClient.clearCredentials()
                            ApiClient.clearSession()
                            ApiClient.persist(context)
                            Repository.clearCache()
                            authError = null
                            profile = null
                            profileStatus = ""
                            posts = emptyList()
                            chats = emptyList()
                            friendList = emptyList()
                            requests = emptyList()
                            searchQuery = ""
                            searchResults = emptyList()
                            conversations.clear()
                            closeChat()
                            closeVideo()
                            closeUserProfile()
                            overlayKey = null
                            showEditProfile = false
                            showUploadVideo = false
                            uploadingVideo = false
                            profileEdit = null
                            dataLoaded = false
                            signedIn = false
                            showSettings = false
                            selectedTab = 0
                        },
                    )

                    showEditProfile -> EditProfileScreen(
                        initial = profileEdit,
                        avatarUrl = profile?.avatarUrl,
                        avatarUploading = avatarUploading,
                        onBack = { showEditProfile = false },
                        onPickAvatar = { uri -> changeAvatar(uri) },
                        onSaveProfile = { edit -> saveProfile(edit) },
                        onSaveMusic = { value -> saveFavoriteMusic(value) },
                    )

                    showUploadVideo -> UploadVideoScreen(
                        uploading = uploadingVideo,
                        onBack = { showUploadVideo = false },
                        onUpload = { uri, title, description -> uploadVideo(uri, title, description) },
                    )

                    openProfileId != null -> UserProfileScreen(
                        profile = openProfile,
                        fallback = savedProfileUser(),
                        isFriend = friendList.any { it.id == openProfileId },
                        onBack = { closeUserProfile() },
                        onMessage = { user -> openUserChat(user) },
                        onAddFriend = { user ->
                            scope.launch {
                                val uid = user.id.toIntOrNull()
                                val result: Result<Boolean> = if (uid == null) {
                                    Result.failure(IllegalStateException("Invalid user"))
                                } else {
                                    Repository.addFriend(uid)
                                }
                                if (result.isSuccess) {
                                    closeUserProfile()
                                    loadRemoteData()
                                    snackbarHostState.showSnackbar("Friend request sent to ${user.name}")
                                } else {
                                    showError(
                                        result.exceptionOrNull()?.message ?: "Could not send friend request",
                                    )
                                }
                            }
                        },
                    )

                    showSearch -> SearchScreen(
                        query = searchQuery,
                        results = searchResults,
                        friendIds = friendList.map { it.id }.toSet(),
                        onQueryChange = { searchQuery = it },
                        onBack = { showSearch = false },
                        onOpenProfile = { user -> openUserProfile(user) },
                        onMessage = { user ->
                            showSearch = false
                            openUserChat(user)
                        },
                        onAddFriend = { user ->
                            scope.launch {
                                val uid = user.id.toIntOrNull()
                                val result: Result<Boolean> = if (uid == null) {
                                    Result.failure(IllegalStateException("Invalid user"))
                                } else {
                                    Repository.addFriend(uid)
                                }
                                if (result.isSuccess) {
                                    loadRemoteData()
                                    snackbarHostState.showSnackbar("Friend request sent to ${user.name}")
                                } else {
                                    showError(
                                        result.exceptionOrNull()?.message ?: "Could not send friend request",
                                    )
                                }
                            }
                        },
                    )

                    openVideo != null -> VideoPlayerScreen(
                        video = openVideo,
                        onBack = { closeVideo() },
                        onLike = { video -> toggleVideoLike(video) },
                        onOpenAuthor = { id, name -> openUserProfile(id, name) },
                    )

                    openChat != null -> {
                        val chat = openChat
                        val messages = conversations[chat.id].orEmpty()
                        ChatScreen(
                            chat = chat,
                            messages = messages,
                            onBack = { closeChat() },
                            onOpenProfile = { user -> openUserProfile(user) },
                            onSend = { text ->
                                val previous = conversations[chat.id].orEmpty()
                                val pending = ChatMessage(
                                    id = "pending-${System.currentTimeMillis()}",
                                    text = text,
                                    fromMe = true,
                                    time = "Now",
                                )
                                conversations[chat.id] = previous + pending
                                scope.launch {
                                    val uid = chat.user.id.toIntOrNull()
                                    if (uid == null || Repository.sendMessage(uid, text).getOrNull() != true) {
                                        conversations[chat.id] = previous
                                        showError("Message not sent")
                                        return@launch
                                    }
                                    Repository.messages(uid).onSuccess { conversations[chat.id] = it }
                                }
                            },
                        )
                    }

                    else -> profile?.let { user ->
                        MainShell(
                            selectedTab = selectedTab,
                            onTab = { selectedTab = it },
                            posts = posts,
                            user = user,
                            chats = chats,
                            counters = counters,
                            onOpenPost = { overlayKey = it.id },
                            onNewPost = { overlayKey = "new_post" },
                            onOpenProfile = { user -> openUserProfile(user) },
                            onOpenAuthor = { id, name -> openUserProfile(id, name) },
                            onSearch = { showSearch = true },
                            onMessages = { selectedTab = 1 },
                            onFriends = { selectedTab = 2 },
                            onVideos = { selectedTab = 3 },
                            videos = videos,
                            videoSort = videoSort,
                            onVideoSort = { videoSort = it },
                            onOpenVideo = { video -> openVideoPlayer(video) },
                            onOpenVideoId = { id -> openVideoId(id) },
                            onOpenImage = { url -> fullscreenImage = url },
                            onUploadVideo = { showUploadVideo = true },
                            onSettings = { showSettings = true },
                            onEditProfile = { openEditProfile() },
                            profileStatus = profileStatus,
                            onOpenChat = { chat -> openConversation(chat) },
                            friendList = friendList,
                            requests = requests,
                            onMessage = { user -> openUserChat(user) },
                            onAccept = { request ->
                                scope.launch {
                                    val uid = request.user.id.toIntOrNull()
                                    val result: Result<Boolean> = if (uid == null) {
                                        Result.failure(IllegalStateException("Invalid user"))
                                    } else {
                                        Repository.friendRequest(uid, accept = true)
                                    }
                                    if (result.isSuccess) {
                                        requests = requests.filter { it.user.id != request.user.id }
                                        if (friendList.none { it.id == request.user.id }) {
                                            friendList = friendList + request.user
                                        }
                                        snackbarHostState.showSnackbar("${request.user.name} is now a friend")
                                    } else {
                                        showError(
                                            result.exceptionOrNull()?.message ?: "Could not accept request",
                                        )
                                    }
                                }
                            },
                            onDecline = { request ->
                                scope.launch {
                                    val uid = request.user.id.toIntOrNull()
                                    val result: Result<Boolean> = if (uid == null) {
                                        Result.failure(IllegalStateException("Invalid user"))
                                    } else {
                                        Repository.friendRequest(uid, accept = false)
                                    }
                                    if (result.isSuccess) {
                                        requests = requests.filter { it.user.id != request.user.id }
                                    } else {
                                        showError(
                                            result.exceptionOrNull()?.message ?: "Could not decline request",
                                        )
                                    }
                                }
                            },
                            snackbarHostState = snackbarHostState,
                        )
                    } ?: LoadingScreen()
                }
            }

            overlay?.let { current ->
                when (current) {
                    Overlay.NewPost -> NewPostSheet(
                        onDismiss = { overlayKey = null },
                        onPost = { draft ->
                            overlayKey = null
                            selectedTab = 0
                            scope.launch {
                                val result = Repository.createPost(context, draft)
                                if (result.isSuccess) {
                                    loadRemoteData()
                                    snackbarHostState.showSnackbar("Your post is live")
                                } else {
                                    showError(
                                        result.exceptionOrNull()?.message ?: "Could not publish post",
                                    )
                                }
                            }
                        },
                    )

                    is Overlay.PostDetail -> PostDetailSheet(
                        post = current.post,
                        onDismiss = { overlayKey = null },
                        onOpenUser = { user -> openUserProfile(user) },
                        onOpenVideo = { id -> openVideoId(id) },
                        onOpenImage = { url -> fullscreenImage = url },
                        onAddComment = { text ->
                            scope.launch {
                                val pid = current.post.id.toIntOrNull()
                                val result: Result<Boolean> = if (pid == null) {
                                    Result.failure(IllegalStateException("Invalid post"))
                                } else {
                                    Repository.addComment(pid, text)
                                }
                                if (result.isSuccess) {
                                    loadRemoteData()
                                    posts.firstOrNull { it.id == current.post.id }?.let {
                                        overlayKey = it.id
                                    }
                                    snackbarHostState.showSnackbar("Comment posted")
                                } else {
                                    showError(
                                        result.exceptionOrNull()?.message ?: "Could not post comment",
                                    )
                                }
                            }
                        },
                    )
                }
            }

            fullscreenImage?.let { url ->
                FullscreenImage(url = url, onDismiss = { fullscreenImage = null })
            }
        }
    }
}

@Composable
private fun LoadingScreen() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
    }
}

@Composable
private fun MainShell(
    selectedTab: Int,
    onTab: (Int) -> Unit,
    posts: List<Post>,
    user: User,
    chats: List<Chat>,
    counters: Repository.Counters,
    onOpenPost: (Post) -> Unit,
    onNewPost: () -> Unit,
    onOpenProfile: (User) -> Unit,
    onOpenAuthor: (String, String) -> Unit,
    onSearch: () -> Unit,
    onMessages: () -> Unit,
    onFriends: () -> Unit,
    onVideos: () -> Unit,
    videos: List<Video>,
    videoSort: VideoSort,
    onVideoSort: (VideoSort) -> Unit,
    onOpenVideo: (Video) -> Unit,
    onOpenVideoId: (String) -> Unit,
    onOpenImage: (String) -> Unit,
    onUploadVideo: () -> Unit,
    onSettings: () -> Unit,
    onEditProfile: () -> Unit,
    profileStatus: String,
    onOpenChat: (Chat) -> Unit,
    friendList: List<User>,
    requests: List<FriendRequest>,
    onMessage: (User) -> Unit,
    onAccept: (FriendRequest) -> Unit,
    onDecline: (FriendRequest) -> Unit,
    snackbarHostState: SnackbarHostState,
) {
    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar(
                modifier = Modifier.height(96.dp),
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                tonalElevation = 0.dp,
            ) {
                tabs.forEachIndexed { index, (label, icon, _) ->
                    val selected = selectedTab == index
                    NavigationBarItem(
                        selected = selected,
                        onClick = { onTab(index) },
                        icon = {
                            if (index == 1) {
                                Box {
                                    Icon(icon, contentDescription = label)
                                    if (counters.messages > 0) {
                                        Badge(
                                            modifier = Modifier.align(Alignment.TopEnd),
                                            containerColor = MaterialTheme.colorScheme.error,
                                        ) { Text("${counters.messages}") }
                                    }
                                }
                            } else {
                                Icon(icon, contentDescription = label)
                            }
                        },
                        alwaysShowLabel = true,
                        label = {
                            Text(
                                label,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            selectedTextColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                        ),
                    )
                }
            }
        },
        floatingActionButton = {
            if (selectedTab == 0) {
                ExtendedFloatingActionButton(
                    onClick = onNewPost,
                    icon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                    text = { Text("New post") },
                    shape = MaterialTheme.shapes.extraLarge,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                )
            }
        },
    ) { padding ->
        when (selectedTab) {
            0 -> FeedScreen(
                posts = posts,
                user = user,
                onOpenPost = onOpenPost,
                onOpenUser = onOpenProfile,
                onOpenVideo = onOpenVideoId,
                onOpenImage = onOpenImage,
                onSearch = onSearch,
                onProfile = { onTab(4) },
                modifier = Modifier.padding(padding),
            )

            1 -> MessagesScreen(
                chats = chats,
                onOpenChat = onOpenChat,
                onOpenProfile = onOpenProfile,
                onSearch = onSearch,
                modifier = Modifier.padding(padding),
            )

            2 -> FriendsScreen(
                friends = friendList,
                requests = requests,
                onMessage = onMessage,
                onOpenProfile = onOpenProfile,
                onAccept = onAccept,
                onDecline = onDecline,
                modifier = Modifier.padding(padding),
            )

            3 -> VideosScreen(
                videos = videos,
                sort = videoSort,
                onSort = onVideoSort,
                onUploadVideo = onUploadVideo,
                onOpenVideo = onOpenVideo,
                onOpenAuthor = onOpenAuthor,
                modifier = Modifier.padding(padding),
            )

            else -> ProfileScreen(
                user = user,
                status = profileStatus,
                posts = posts,
                onSettings = onSettings,
                onMessages = onMessages,
                onFriends = onFriends,
                onVideos = onVideos,
                onEditProfile = onEditProfile,
                onOpenVideo = onOpenVideoId,
                onOpenImage = onOpenImage,
                modifier = Modifier.padding(padding),
            )
        }
    }
}
