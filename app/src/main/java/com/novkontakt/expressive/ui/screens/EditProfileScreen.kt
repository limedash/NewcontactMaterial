package com.novkontakt.expressive.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.novkontakt.expressive.data.ProfileEdit
import com.novkontakt.expressive.data.User
import com.novkontakt.expressive.ui.components.Avatar

@Composable
fun EditProfileScreen(
    initial: ProfileEdit?,
    avatarUrl: String?,
    avatarUploading: Boolean,
    onBack: () -> Unit,
    onPickAvatar: (Uri) -> Unit,
    onSaveProfile: (ProfileEdit) -> Unit,
    onSaveMusic: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scroll = rememberScrollState()

    if (initial == null) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    var firstName by rememberSaveable(initial.firstName) { mutableStateOf(initial.firstName) }
    var lastName by rememberSaveable(initial.lastName) { mutableStateOf(initial.lastName) }
    var status by rememberSaveable(initial.status) { mutableStateOf(initial.status) }
    var favoriteMusic by rememberSaveable(initial.favoriteMusic) { mutableStateOf(initial.favoriteMusic) }
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) onPickAvatar(uri)
    }
    val displayName = listOf(initial.firstName, initial.lastName)
        .filter { it.isNotBlank() }
        .joinToString(" ")
        .ifBlank { "You" }
    val previewUser = User(
        id = "",
        name = displayName,
        city = "",
        status = "",
        avatarFrom = 0xFF5B7CF5,
        avatarTo = 0xFFF59B5A,
        avatarUrl = avatarUrl,
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scroll),
    ) {
        IconButton(onClick = onBack, modifier = Modifier.padding(12.dp)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
        }
        Column(Modifier.padding(horizontal = 20.dp)) {
            Text("Edit profile", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(18.dp))

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                shape = MaterialTheme.shapes.extraLarge,
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("Profile photo", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Avatar(previewUser, size = 72.dp)
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Change your photo", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Uploaded to your real NovKontakt profile.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(10.dp))
                            Button(
                                onClick = { imagePicker.launch("image/*") },
                                enabled = !avatarUploading,
                                shape = MaterialTheme.shapes.large,
                            ) {
                                if (avatarUploading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                    )
                                    Spacer(Modifier.width(8.dp))
                                }
                                Text(if (avatarUploading) "Uploading…" else "Choose photo")
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                shape = MaterialTheme.shapes.extraLarge,
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("Profile details", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = firstName,
                        onValueChange = { firstName = it.take(30) },
                        label = { Text("First name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = lastName,
                        onValueChange = { lastName = it.take(30) },
                        label = { Text("Last name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = status,
                        onValueChange = { status = it.take(255) },
                        label = { Text("Status") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = {
                            onSaveProfile(ProfileEdit(firstName, lastName, status, favoriteMusic))
                        },
                        enabled = firstName.isNotBlank() && lastName.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Save profile")
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                shape = MaterialTheme.shapes.extraLarge,
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("Favorite music", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "This is profile text only — the server has no music player.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = favoriteMusic,
                        onValueChange = { favoriteMusic = it.take(500) },
                        label = { Text("Artists, albums, songs") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = { onSaveMusic(favoriteMusic) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Save favorite music")
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
