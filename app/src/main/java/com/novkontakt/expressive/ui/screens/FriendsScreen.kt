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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.novkontakt.expressive.data.FriendRequest
import com.novkontakt.expressive.data.FriendTab
import com.novkontakt.expressive.data.User
import com.novkontakt.expressive.ui.components.Avatar
import com.novkontakt.expressive.ui.components.EmptyState

@Composable
fun FriendsScreen(
    friends: List<User>,
    requests: List<FriendRequest>,
    onMessage: (User) -> Unit,
    onOpenProfile: (User) -> Unit,
    onAccept: (FriendRequest) -> Unit,
    onDecline: (FriendRequest) -> Unit,
    modifier: Modifier = Modifier,
) {
    var tab by rememberSaveable { mutableStateOf(FriendTab.All) }
    var query by rememberSaveable { mutableStateOf("") }

    val visible = remember(friends, query) {
        friends.filter { it.name.contains(query, ignoreCase = true) }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
            Text("Friends", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search friends") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FriendTab.entries.forEach { option ->
                    FilterChip(
                        selected = tab == option,
                        onClick = { tab = option },
                        label = { Text(option.label) },
                        shape = MaterialTheme.shapes.small,
                    )
                }
            }
        }

        when (tab) {
            FriendTab.Requests -> {
                if (requests.isEmpty()) {
                    EmptyState(
                        icon = Icons.Filled.Check,
                        title = "All caught up",
                        body = "There are no pending friend requests.",
                    )
                } else {
                    LazyColumn(contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 96.dp)) {
                        items(requests, key = { it.user.id }) { request ->
                            RequestRow(request, onAccept, onDecline, onOpenProfile)
                        }
                    }
                }
            }

            else -> {
                if (visible.isEmpty()) {
                    EmptyState(
                        icon = Icons.Filled.Search,
                        title = "Nobody here yet",
                        body = "Try another search or switch filters.",
                    )
                } else {
                    LazyColumn(contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 96.dp)) {
                        items(visible, key = { it.id }) { user ->
                            FriendRow(user, onMessage, onOpenProfile)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FriendRow(
    user: User,
    onMessage: (User) -> Unit,
    onOpenProfile: (User) -> Unit,
) {
    Surface(
        color = Color.Transparent,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onMessage(user) },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Avatar(
                user,
                size = 54.dp,
                showOnline = true,
                onClick = { onOpenProfile(user) },
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    user.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable { onOpenProfile(user) },
                )
                Text(
                    user.city.ifBlank { "NovKontakt user" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            FilledTonalButton(
                onClick = { onMessage(user) },
                shape = MaterialTheme.shapes.large,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
            ) {
                Text("Message")
            }
        }
    }
}

@Composable
private fun RequestRow(
    request: FriendRequest,
    onAccept: (FriendRequest) -> Unit,
    onDecline: (FriendRequest) -> Unit,
    onOpenProfile: (User) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(
            request.user,
            size = 54.dp,
            showOnline = true,
            onClick = { onOpenProfile(request.user) },
        )
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                request.user.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable { onOpenProfile(request.user) },
            )
            Text(
                "${request.mutual} mutual friends",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        OutlinedButton(
            onClick = { onDecline(request) },
            shape = MaterialTheme.shapes.large,
            modifier = Modifier.height(40.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp),
        ) {
            Icon(Icons.Filled.Close, contentDescription = "Decline", modifier = Modifier.size(16.dp))
        }
        Spacer(Modifier.width(8.dp))
        FilledTonalButton(
            onClick = { onAccept(request) },
            shape = MaterialTheme.shapes.large,
            modifier = Modifier.height(40.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp),
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ),
        ) {
            Icon(Icons.Filled.Check, contentDescription = "Accept", modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Accept")
        }
    }
}
