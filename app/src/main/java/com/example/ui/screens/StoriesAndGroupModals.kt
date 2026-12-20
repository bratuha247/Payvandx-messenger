package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.model.Story
import com.example.model.UserPublic
import com.example.ui.components.OnlinePulseAvatar
import com.example.ui.components.PayvandGradientButton
import com.example.util.LocalStrings

@Composable
fun StoryViewerDialog(
    story: Story,
    isMine: Boolean,
    onReact: (String) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalStrings.current
    val emojis = listOf("❤️", "🔥", "👏", "😂", "😍")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OnlinePulseAvatar(
                        name = story.ownerName,
                        photoUrl = story.ownerAvatarUrl,
                        isOnline = false,
                        size = 34.dp
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(story.ownerName, style = MaterialTheme.typography.titleMedium)
                }
                if (isMine) {
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Default.Delete, contentDescription = strings.deleteForMe)
                    }
                }
            }
        },
        text = {
            Column {
                AsyncImage(
                    model = story.mediaUrl,
                    contentDescription = story.caption ?: story.ownerName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .clip(RoundedCornerShape(18.dp))
                )
                if (!story.caption.isNullOrBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(story.caption, style = MaterialTheme.typography.bodyMedium)
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    emojis.forEach { emoji ->
                        Text(
                            text = emoji,
                            style = MaterialTheme.typography.headlineSmall,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onReact(emoji) }
                                .padding(6.dp)
                        )
                    }
                }
                if (story.reactions.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = story.reactions.values.joinToString(" "),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("OK") }
        }
    )
}

@Composable
fun StoryPublishDialog(
    uri: Uri,
    mediaType: String,
    onPublish: (caption: String, privacy: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalStrings.current
    var caption by remember { mutableStateOf("") }
    var privacy by remember { mutableStateOf("everyone") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.addStory) },
        text = {
            Column {
                if (mediaType == "image") {
                    AsyncImage(
                        model = uri,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                            .clip(RoundedCornerShape(16.dp))
                    )
                } else {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.Black.copy(alpha = 0.6f))
                    ) {
                        Text("🎥 ${strings.video}", color = Color.White)
                    }
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = caption,
                    onValueChange = { caption = it },
                    label = { Text(strings.storyCaptionHint) },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Text(strings.storyPrivacyLabel, style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = privacy == "everyone",
                        onClick = { privacy = "everyone" },
                        label = { Text(strings.privacyEveryone) }
                    )
                    FilterChip(
                        selected = privacy == "contacts",
                        onClick = { privacy = "contacts" },
                        label = { Text(strings.privacyContacts) }
                    )
                }
            }
        },
        confirmButton = {
            PayvandGradientButton(
                text = strings.publishStory,
                onClick = { onPublish(caption, privacy) }
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        }
    )
}

@Composable
fun CreateGroupDialog(
    candidates: List<UserPublic>,
    onCreate: (name: String, description: String, memberIds: List<String>, photoUri: Uri?) -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalStrings.current
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var photoUri by remember { mutableStateOf<Uri?>(null) }
    val selectedIds = remember { mutableStateListOf<String>() }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { if (it != null) photoUri = it }
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.createGroup) },
        text = {
            Column {
                OutlinedButton(
                    onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.AddAPhoto, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (photoUri == null) strings.pickPhoto else "✓ ${strings.photo}")
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(strings.groupName) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(strings.groupDescription) },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Text(strings.selectMembers, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                LazyColumn(modifier = Modifier.height(170.dp)) {
                    items(candidates, key = { it.userId }) { user ->
                        val checked = user.userId in selectedIds
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (checked) selectedIds.remove(user.userId)
                                    else selectedIds.add(user.userId)
                                }
                                .padding(vertical = 6.dp)
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = {
                                    if (it) selectedIds.add(user.userId) else selectedIds.remove(user.userId)
                                }
                            )
                            Text(user.fullName, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        },
        confirmButton = {
            PayvandGradientButton(
                text = strings.createGroup,
                enabled = name.isNotBlank(),
                onClick = { onCreate(name, description, selectedIds.toList(), photoUri) }
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        }
    )
}
