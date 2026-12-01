@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.novkontakt.expressive.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Comment
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.novkontakt.expressive.data.Post
import com.novkontakt.expressive.data.PostDraft
import com.novkontakt.expressive.data.PostComment
import com.novkontakt.expressive.data.User
import com.novkontakt.expressive.ui.components.Avatar
import com.novkontakt.expressive.ui.components.EmptyState
import com.novkontakt.expressive.ui.components.ImageThumbnail
import com.novkontakt.expressive.ui.components.NameWithBadges
import com.novkontakt.expressive.ui.components.PostAttachments

@Composable
fun NewPostSheet(
    onDismiss: () -> Unit,
    onPost: (PostDraft) -> Unit,
) {
    var text by rememberSaveable { mutableStateOf("") }
    var imageUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var audioUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var videoUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var publishing by rememberSaveable { mutableStateOf(false) }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { imageUri = it }
    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { audioUri = it }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { videoUri = it }

    fun selectedName(uri: Uri?): String = uri?.lastPathSegment.orEmpty().ifBlank { "Selected file" }

    val canPublish = !publishing && (text.isNotBlank() || imageUri != null || audioUri != null || videoUri != null)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            Text("New post", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text("What's on your mind?") },
                shape = MaterialTheme.shapes.large,
                minLines = 4,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
            Text(
                "Attachments",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(
                    onClick = { imagePicker.launch("image/*") },
                    enabled = !publishing,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Filled.Image, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Photo")
                }
                FilledTonalButton(
                    onClick = { audioPicker.launch("audio/*") },
                    enabled = !publishing,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Filled.Audiotrack, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Audio")
                }
                FilledTonalButton(
                    onClick = { videoPicker.launch("video/*") },
                    enabled = !publishing,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Filled.VideoFile, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Video")
                }
            }
            listOf(
                Triple("Photo", imageUri) { imageUri = null },
                Triple("Audio", audioUri) { audioUri = null },
                Triple("Video", videoUri) { videoUri = null },
            ).forEach { (label, uri, clear) ->
                if (uri != null) {
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "$label: ${selectedName(uri)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = clear, enabled = !publishing) {
                            Icon(Icons.Filled.Close, contentDescription = "Remove $label")
                        }
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            Button(
                onClick = {
                    publishing = true
                    onPost(
                        PostDraft(
                            text = text.trim(),
                            image = imageUri,
                            audio = audioUri,
                            video = videoUri,
                        ),
                    )
                },
                enabled = canPublish,
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = MaterialTheme.shapes.large,
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp),
            ) {
                Icon(Icons.Filled.Send, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(
                    if (publishing) "Publishing…" else "Publish",
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun PostDetailSheet(
    post: Post,
    onDismiss: () -> Unit,
    onAddComment: (String) -> Unit,
    onOpenUser: (User) -> Unit,
    onOpenVideo: (String) -> Unit,
    onOpenImage: (String) -> Unit,
) {
    var comment by remember { mutableStateOf("") }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column {
            Column(Modifier.padding(horizontal = 20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Avatar(post.author, size = 44.dp, onClick = { onOpenUser(post.author) })
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        NameWithBadges(
                            name = post.author.name,
                            verified = post.author.verified,
                            isDeveloper = post.author.isDeveloper,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.clickable { onOpenUser(post.author) },
                        )
                        Text(post.time, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text(post.text, style = MaterialTheme.typography.bodyLarge)
            }
            Spacer(Modifier.height(14.dp))
            PostAttachments(
                post = post,
                onOpenVideo = onOpenVideo,
                onOpenImage = onOpenImage,
            )
            Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 20.dp)) {
                Spacer(Modifier.height(18.dp))
                Text("${post.comments} comments", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                if (post.commentList.isEmpty()) {
                    EmptyState(
                        icon = Icons.Filled.Comment,
                        title = "No comments yet",
                        body = "Comments from the server will appear here.",
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(min = 80.dp, max = 240.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(post.commentList, key = { it.id }) { item ->
                            CommentRow(item, onOpenUser, onOpenImage)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = comment,
                        onValueChange = { comment = it },
                        placeholder = { Text("Your comment") },
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    IconButton(
                        onClick = {
                            if (comment.isNotBlank()) {
                                onAddComment(comment.trim())
                                comment = ""
                            }
                        },
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                    ) {
                        Icon(Icons.Filled.Send, contentDescription = "Send", tint = MaterialTheme.colorScheme.onPrimary)
                    }
                }
            }
        }
    }
}

@Composable
private fun CommentRow(
    comment: PostComment,
    onOpenUser: (User) -> Unit,
    onOpenImage: (String) -> Unit,
) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Avatar(comment.author, size = 36.dp, onClick = { onOpenUser(comment.author) })
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            NameWithBadges(
                user = comment.author,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.clickable { onOpenUser(comment.author) },
            )
            Text(comment.text, style = MaterialTheme.typography.bodyMedium)
            if (comment.imageUrls.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                ) {
                    comment.imageUrls.forEach { url ->
                        ImageThumbnail(
                            url = url,
                            onClick = { onOpenImage(url) },
                            size = 64.dp,
                        )
                    }
                }
            }
            Text(
                comment.time,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun SearchScreen(
    query: String,
    results: List<User>,
    friendIds: Set<String>,
    onQueryChange: (String) -> Unit,
    onBack: () -> Unit,
    onOpenProfile: (User) -> Unit,
    onMessage: (User) -> Unit,
    onAddFriend: (User) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, contentDescription = "Back") }
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = { Text("Search people") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.weight(1f),
            )
        }
        Text(
            "People · ${results.size}",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        )
        if (results.isEmpty()) {
            EmptyState(
                icon = Icons.Filled.Search,
                title = "No people found",
                body = "Enter a name to search the server.",
            )
        } else {
            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                items(results, key = { it.id }) { user ->
                    Surface(
                        color = Color.Transparent,
                        modifier = Modifier.fillMaxWidth().clickable { onOpenProfile(user) },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Avatar(user, size = 52.dp, onClick = { onOpenProfile(user) })
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                NameWithBadges(
                                    user = user,
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.clickable { onOpenProfile(user) },
                                )
                                Text(user.city, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (user.id in friendIds) {
                                FilledTonalButton(
                                    onClick = { onMessage(user) },
                                    modifier = Modifier.height(38.dp),
                                    shape = MaterialTheme.shapes.large,
                                ) {
                                    Icon(
                                        Icons.Filled.Email,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("Message", style = MaterialTheme.typography.labelLarge)
                                }
                            } else {
                                FilledTonalButton(
                                    onClick = { onAddFriend(user) },
                                    modifier = Modifier.height(38.dp),
                                    shape = MaterialTheme.shapes.large,
                                ) {
                                    Icon(
                                        Icons.Filled.PersonAdd,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("Add", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
