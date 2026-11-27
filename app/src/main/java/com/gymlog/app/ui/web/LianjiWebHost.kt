package com.gymlog.app.ui.web

import android.net.Uri
import android.webkit.WebChromeClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.clickable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.gymlog.app.R
import kotlinx.coroutines.delay

/**
 * The web tabs' page, laid out under the NavHost: the NavHost's placeholder for a web route is
 * empty, so the page shows (and gets the touches) there, and native screens simply cover it.
 * [view] is the page's #view to show, or null on a native screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LianjiWebHost(controller: LianjiWebController, view: String?, onBack: () -> Unit, modifier: Modifier = Modifier) {
    LaunchedEffect(view) {
        // Hiding waits for the native screen's fade-in, so the page doesn't blink out under it.
        if (view == null) delay(400)
        controller.show(view)
    }
    if (!controller.started) return

    Column(
        modifier
            .fillMaxSize()
            .then(if (view != null) Modifier.background(Color(LianjiWebController.PAGE_BACKGROUND)) else Modifier)
            .imePadding()
    ) {
        if (view == "me") {
            TopAppBar(
                title = { Text(stringResource(R.string.web_profile_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        } else {
            Spacer(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars))
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(factory = { controller.requireWebView() }, modifier = Modifier.fillMaxSize())
            if (view != null && controller.failed) {
                Offline(onRetry = controller::retry)
            } else if (view != null && controller.progress < 100) {
                LinearProgressIndicator(progress = { controller.progress / 100f }, modifier = Modifier.fillMaxWidth())
            }
        }
    }
    FileChooser(controller)
}

@Composable
private fun Offline(onRetry: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(Color(LianjiWebController.PAGE_BACKGROUND)).padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Default.CloudOff, contentDescription = null, modifier = Modifier.size(40.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(R.string.web_offline_title), style = MaterialTheme.typography.titleMedium)
        Text(
            stringResource(R.string.web_offline_text),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Button(onClick = onRetry) { Text(stringResource(R.string.web_retry)) }
    }
}

/** The page's photo buttons: take a photo (the system camera app, so no camera permission) or pick one. */
@Composable
private fun FileChooser(controller: LianjiWebController) {
    val request = controller.fileRequest
    var photo by remember { mutableStateOf<Uri?>(null) }
    var asking by remember { mutableStateOf(false) }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        controller.finishFile(if (ok) photo?.let { arrayOf(it) } else null)
    }
    val pickOne = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        controller.finishFile(uri?.let { arrayOf(it) })
    }
    val pickMany = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { uris ->
        controller.finishFile(uris.takeIf { it.isNotEmpty() }?.toTypedArray())
    }
    val other = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        controller.finishFile(WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data))
    }

    fun takePhoto() {
        val uri = controller.newPhotoUri()
        photo = uri
        runCatching { camera.launch(uri) }.onFailure { controller.finishFile(null) }
    }

    fun pickPhoto(req: FileRequest) {
        val images = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        runCatching { if (req.multiple) pickMany.launch(images) else pickOne.launch(images) }
            .onFailure { controller.finishFile(null) }
    }

    LaunchedEffect(request) {
        asking = false
        val req = request ?: return@LaunchedEffect
        when {
            !req.images -> runCatching { other.launch(req.params.createIntent()) }.onFailure { controller.finishFile(null) }
            req.params.isCaptureEnabled -> takePhoto()
            else -> asking = true
        }
    }

    if (request != null && asking) {
        AlertDialog(
            onDismissRequest = { asking = false; controller.finishFile(null) },
            title = { Text(stringResource(R.string.web_photo_title)) },
            text = {
                Column {
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.web_photo_camera)) },
                        leadingContent = { Icon(Icons.Default.PhotoCamera, contentDescription = null) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable { asking = false; takePhoto() },
                    )
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.web_photo_gallery)) },
                        leadingContent = { Icon(Icons.Default.PhotoLibrary, contentDescription = null) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable { asking = false; pickPhoto(request) },
                    )
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { asking = false; controller.finishFile(null) }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}
