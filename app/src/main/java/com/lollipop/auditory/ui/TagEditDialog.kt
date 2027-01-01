package com.lollipop.auditory.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lollipop.auditory.R
import com.lollipop.auditory.data.TagEditor
import com.lollipop.auditory.di.AppContainer
import com.lollipop.auditory.library.Track
import com.lollipop.auditory.model.LocalAudioViewModel
import com.lollipop.auditory.player.state.LocalPlayerController
import com.lollipop.auditory.player.state.PlayerCommand
import kotlinx.coroutines.launch

/** 曲目信息编辑对话框：先申请系统单条媒体写入授权，再改写文件内嵌标签并同步媒体库。 */
@Composable
fun TagEditDialog(
    track: Track,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val audioViewModel = LocalAudioViewModel.current
    val controller = LocalPlayerController.current
    var title by remember { mutableStateOf(track.title) }
    var artist by remember { mutableStateOf(track.artist) }
    var album by remember { mutableStateOf(track.album) }
    var dismissed by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    fun dismiss() {
        if (dismissed) return
        dismissed = true
        onDismiss()
    }

    fun applyEdit() {
        busy = true
        AppContainer.appScope.launch {
            val saved = TagEditor.applyAfterAuthorization(context, track, title, artist, album)
            if (saved) {
                audioViewModel.refresh(context)
                AppContainer.get().tagOverrides.invalidate()
                controller.send(PlayerCommand.RefreshQueueMetadata)
            }
            busy = false
            showToast(
                context,
                context.getString(if (saved) R.string.tag_edit_saved else R.string.tag_edit_failed),
            )
            if (saved) dismiss()
        }
    }

    val writeRequestLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            applyEdit()
        } else {
            busy = false
            showToast(context, context.getString(R.string.tag_edit_failed))
        }
    }

    fun requestAuthorization() {
        val request = TagEditor.createWriteRequestIntent(context, track)
        if (request != null) {
            busy = true
            writeRequestLauncher.launch(IntentSenderRequest.Builder(request.intentSender).build())
            return
        }
        busy = true
        // API 29 或 createWriteRequest 不可用时，由系统抛出的 RecoverableSecurityException 提供授权请求
        AppContainer.appScope.launch {
            val result = TagEditor.updateWithAuthorization(context, track, title, artist, album)
            val fallback = result.authorizationIntent
            if (fallback != null) {
                writeRequestLauncher.launch(IntentSenderRequest.Builder(fallback.intentSender).build())
            } else {
                busy = false
                showToast(context, context.getString(R.string.tag_edit_failed))
            }
        }
    }

    AlertDialog(
        onDismissRequest = { dismiss() },
        title = { Text(stringResource(R.string.tag_edit_dialog_title), color = MaterialTheme.colorScheme.onSurface) },
        text = {
            Column {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.tag_edit_title_label), color = MaterialTheme.colorScheme.onSurface) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = artist,
                    onValueChange = { artist = it },
                    label = { Text(stringResource(R.string.tag_edit_artist_label), color = MaterialTheme.colorScheme.onSurface) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = album,
                    onValueChange = { album = it },
                    label = { Text(stringResource(R.string.tag_edit_album_label), color = MaterialTheme.colorScheme.onSurface) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (busy) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.tag_edit_saving),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy,
                onClick = {
                    if (TagEditor.needsWriteRequest(context)) {
                        requestAuthorization()
                    } else {
                        applyEdit()
                    }
                },
            ) {
                Text(stringResource(R.string.action_save), color = MaterialTheme.colorScheme.onSurface)
            }
        },
        dismissButton = {
            TextButton(onClick = { dismiss() }) {
                Text(stringResource(R.string.action_cancel), color = MaterialTheme.colorScheme.onSurface)
            }
        },
    )
}

private fun showToast(context: android.content.Context, message: String) {
    android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_SHORT).show()
}
