package com.mohitkyadav.whybvg.update

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mohitkyadav.whybvg.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class UpdateModel(app: Application) : AndroidViewModel(app) {
    sealed interface State {
        data object Idle : State
        data class Offer(val release: Release) : State
        data class Downloading(val release: Release, val progress: Float?) : State
        data class NeedsPermission(val release: Release, val apk: File) : State
        data class Failed(val release: Release) : State
        data class WrongSignature(val release: Release) : State
    }

    var state by mutableStateOf<State>(State.Idle)
        private set

    private val context get() = getApplication<Application>()
    private var job: Job? = null

    val installedVersion: String get() = Updater.installedVersion(context)

    /** Cheap to call often: GitHub is asked at most every ten minutes. */
    fun check() {
        if (state != State.Idle || job?.isActive == true) return
        job = viewModelScope.launch {
            val release = Updater.check(context) ?: return@launch
            if (!Updater.isSnoozed(context, release) && state == State.Idle) state = State.Offer(release)
        }
    }

    fun later() {
        release()?.let { Updater.snooze(context, it) }
        job?.cancel()
        state = State.Idle
    }

    fun update() {
        val release = release() ?: return
        job?.cancel()
        state = State.Downloading(release, null)
        job = viewModelScope.launch {
            val apk = try {
                Updater.download(context, release) { p ->
                    viewModelScope.launch { if (state is State.Downloading) state = State.Downloading(release, p) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                state = State.Failed(release)
                return@launch
            }
            install(release, apk)
        }
    }

    /** Back from the "Install unknown apps" screen: carry on if it was allowed. */
    fun onResume() {
        val s = state as? State.NeedsPermission ?: return
        if (Updater.canInstall(context)) viewModelScope.launch { install(s.release, s.apk) }
    }

    private suspend fun install(release: Release, apk: File) {
        val sameApp = withContext(Dispatchers.IO) { Updater.isSameApp(context, apk) }
        state = when {
            !sameApp -> {
                apk.delete()
                State.WrongSignature(release)
            }
            !Updater.canInstall(context) -> State.NeedsPermission(release, apk)
            else -> {
                context.startActivity(Updater.installIntent(context, apk))
                State.Idle
            }
        }
    }

    private fun release(): Release? = when (val s = state) {
        is State.Offer -> s.release
        is State.Downloading -> s.release
        is State.NeedsPermission -> s.release
        is State.Failed -> s.release
        is State.WrongSignature -> s.release
        State.Idle -> null
    }
}

/** The update prompt and its download/install steps, as system-style dialogs. */
@Composable
fun UpdateDialog(model: UpdateModel) {
    val context = LocalContext.current
    when (val s = model.state) {
        UpdateModel.State.Idle -> Unit

        is UpdateModel.State.Offer -> AlertDialog(
            onDismissRequest = model::later,
            icon = { Icon(Icons.Outlined.SystemUpdate, contentDescription = null) },
            title = { Text(stringResource(R.string.update_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.update_body, s.release.version, model.installedVersion))
                    if (s.release.notes.isNotEmpty()) {
                        Column(
                            Modifier.heightIn(max = 240.dp).verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(stringResource(R.string.update_whats_new), style = MaterialTheme.typography.titleSmall)
                            s.release.notes.forEach { note ->
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("•", style = MaterialTheme.typography.bodyMedium)
                                    Text(note, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = model::update) { Text(stringResource(R.string.update_action)) } },
            dismissButton = { TextButton(onClick = model::later) { Text(stringResource(R.string.update_later)) } },
        )

        is UpdateModel.State.Downloading -> AlertDialog(
            onDismissRequest = {},
            properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
            icon = { Icon(Icons.Outlined.SystemUpdate, contentDescription = null) },
            title = { Text(stringResource(R.string.update_downloading_title, s.release.version)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    val p = s.progress
                    if (p == null) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    } else {
                        LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth())
                        Text(
                            stringResource(R.string.update_progress, (p * 100).toInt()),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = model::later) { Text(stringResource(R.string.update_cancel)) } },
        )

        is UpdateModel.State.NeedsPermission -> AlertDialog(
            onDismissRequest = model::later,
            icon = { Icon(Icons.Outlined.SystemUpdate, contentDescription = null) },
            title = { Text(stringResource(R.string.update_permission_title)) },
            text = { Text(stringResource(R.string.update_permission)) },
            confirmButton = {
                TextButton(onClick = { context.startActivity(Updater.permissionIntent(context)) }) {
                    Text(stringResource(R.string.open_settings))
                }
            },
            dismissButton = { TextButton(onClick = model::later) { Text(stringResource(R.string.update_later)) } },
        )

        is UpdateModel.State.Failed -> AlertDialog(
            onDismissRequest = model::later,
            icon = { Icon(Icons.Outlined.ErrorOutline, contentDescription = null) },
            title = { Text(stringResource(R.string.update_failed_title)) },
            text = { Text(stringResource(R.string.update_failed)) },
            confirmButton = { TextButton(onClick = model::update) { Text(stringResource(R.string.try_again)) } },
            dismissButton = { TextButton(onClick = model::later) { Text(stringResource(R.string.update_later)) } },
        )

        is UpdateModel.State.WrongSignature -> AlertDialog(
            onDismissRequest = model::later,
            icon = { Icon(Icons.Outlined.ErrorOutline, contentDescription = null) },
            title = { Text(stringResource(R.string.update_failed_title)) },
            text = { Text(stringResource(R.string.update_wrong_signature)) },
            confirmButton = {
                TextButton(onClick = {
                    model.later()
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(s.release.pageUrl)))
                }) { Text(stringResource(R.string.update_open_release)) }
            },
            dismissButton = { TextButton(onClick = model::later) { Text(stringResource(R.string.close)) } },
        )
    }
}
