package com.truecoloros.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.truecoloros.app.AodViewModel
import com.truecoloros.app.BuildConfig
import com.truecoloros.app.model.AodUiState
import com.truecoloros.app.update.UpdateNotes
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme
import top.yukonga.miuix.kmp.window.WindowDialog

/** In-app update sheet: release notes, download progress and the system install handoff. */
@Composable
fun UpdateDialog(
    state: AodUiState,
    viewModel: AodViewModel,
    onDismiss: () -> Unit,
) {
    val update = state.update
    if (!update.dialogOpen) return
    val release = update.release ?: return
    val notes = UpdateNotes.toPlainText(release.notes)

    WindowDialog(
        show = true,
        title = "Update available",
        summary = "TrueColorOS ${release.versionName} · you have ${BuildConfig.VERSION_NAME}",
        onDismissRequest = onDismiss,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (notes.isNotBlank()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 240.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    Text(
                        text = notes.take(4000),
                        fontSize = 13.sp,
                        color = colorScheme.onSurfaceVariantSummary,
                    )
                }
            }

            when {
                update.downloading -> Text(
                    text = downloadLabel(update.progress),
                    fontSize = 13.sp,
                    color = colorScheme.primary,
                )
                update.downloaded -> Text(
                    text = "Downloaded and ready to install.",
                    fontSize = 13.sp,
                    color = colorScheme.primary,
                )
                update.error != null -> Text(
                    text = update.error,
                    fontSize = 13.sp,
                    color = Color(0xFFE5484D),
                )
            }

            when {
                update.downloading -> TextButton(
                    text = "Cancel download",
                    onClick = viewModel::cancelUpdateDownload,
                    modifier = Modifier.fillMaxWidth(),
                )
                update.downloaded -> TextButton(
                    text = "Install update",
                    onClick = viewModel::installDownloadedUpdate,
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.fillMaxWidth(),
                )
                else -> TextButton(
                    text = if (update.error != null) "Try again" else "Update now",
                    onClick = viewModel::startUpdateDownload,
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (!update.downloading) {
                TextButton(
                    text = "Later",
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

private fun downloadLabel(progress: Float?): String =
    if (progress == null) {
        "Downloading…"
    } else {
        "Downloading… ${(progress * 100).toInt().coerceIn(0, 100)}%"
    }
