package com.novkontakt.expressive.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Comment
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.novkontakt.expressive.data.Post
import com.novkontakt.expressive.data.User
import com.novkontakt.expressive.ui.components.Avatar
import com.novkontakt.expressive.ui.components.EmptyState
import com.novkontakt.expressive.ui.components.HeaderGreeting
import com.novkontakt.expressive.ui.components.NameWithBadges
import com.novkontakt.expressive.ui.components.PostAttachments

@Composable
fun FeedScreen(
    posts: List<Post>,
    user: User,
    onOpenPost: (Post) -> Unit,
    onOpenUser: (User) -> Unit,
    onOpenVideo: (String) -> Unit,
    onSearch: () -> Unit,
    onProfile: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 96.dp),
    ) {
        item {
            HeaderGreeting(
                user = user,
                onSearch = onSearch,
                onAvatar = onProfile,
            )
        }
        if (posts.isEmpty()) {
            item {
                EmptyState(
                    icon = Icons.Filled.Comment,
                    title = "No posts yet",
                    body = "Posts from your server will appear here.",
                )
            }
        } else {
            items(posts, key = { it.id }) { post ->
                PostCard(
                    post = post,
                    onComment = { onOpenPost(post) },
                    onOpenUser = onOpenUser,
                    onOpenVideo = onOpenVideo,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }
        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
fun PostCard(
    post: Post,
    onComment: () -> Unit,
    onOpenUser: (User) -> Unit,
    onOpenVideo: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp)) {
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
                        Text(
                            post.time,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(post.text, style = MaterialTheme.typography.bodyLarge)
            }
            Spacer(Modifier.height(14.dp))
            PostAttachments(post = post, onOpenVideo = onOpenVideo)
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Filled.FavoriteBorder,
                            contentDescription = "Likes are not supported by this server",
                            tint = muted,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Likes unavailable", style = MaterialTheme.typography.labelLarge, color = muted)
                    }
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(onClick = onComment)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.Comment, contentDescription = "Comments", modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("${post.comments}", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}
