package me.rerere.rikkahub.ui.pages.assistant.detail

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.files.FileUtils
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.ui.context.LocalToaster
import me.rerere.rikkahub.utils.PngCharacterCard
import me.rerere.ui.toast.ToastType
import java.io.File

/** Longest side of the card image; bigger avatars are scaled down, smaller ones are kept */
private const val CARD_IMAGE_MAX_SIZE = 1024

/** Builds the character card PNG of [assistant]: the avatar (or a placeholder) plus the card JSON */
internal suspend fun buildCharacterCardPng(context: Context, assistant: Assistant): ByteArray =
    withContext(Dispatchers.IO) {
        val bitmap = loadCardImage(context, assistant) ?: placeholderCardImage(assistant)
        try {
            PngCharacterCard.withCharacterCard(
                png = FileUtils.compressBitmapToPng(bitmap),
                cardJson = TavernCardExporter.exportJson(assistant),
            )
        } finally {
            bitmap.recycle()
        }
    }

private fun loadCardImage(context: Context, assistant: Assistant): Bitmap? {
    val url = assistant.cardAvatarUrl() ?: return null
    return runCatching {
        val uri = Uri.parse(url)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight)
        }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
    }.onFailure { it.printStackTrace() }.getOrNull()
}

private fun sampleSize(width: Int, height: Int): Int {
    var sampleSize = 1
    while (
        width / (sampleSize * 2) >= 1 && height / (sampleSize * 2) >= 1 &&
        (width / sampleSize > CARD_IMAGE_MAX_SIZE || height / sampleSize > CARD_IMAGE_MAX_SIZE)
    ) {
        sampleSize *= 2
    }
    return sampleSize
}

/** A plain square with the assistant's initial, for an assistant without a local avatar */
private fun placeholderCardImage(assistant: Assistant): Bitmap {
    val size = 512
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(Color.rgb(103, 80, 164))
    val initial = assistant.name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        textSize = size * 0.5f
        isFakeBoldText = true
    }
    canvas.drawText(initial, size / 2f, size / 2f - (paint.descent() + paint.ascent()) / 2f, paint)
    return bitmap
}

/** The export sheet of the character card: save to a file, or share through another app */
@Composable
fun TavernCardExportSheet(assistant: Assistant, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val toaster = LocalToaster.current
    var exporting by remember { mutableStateOf(false) }
    val fileName = TavernCardExporter.fileName(assistant)

    fun fail(exception: Throwable) {
        exception.printStackTrace()
        toaster.show(
            message = exception.message ?: context.getString(R.string.assistant_page_export_tavern_card_failed),
            type = ToastType.Error,
        )
    }

    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/png")
    ) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        exporting = true
        scope.launch {
            try {
                val png = buildCharacterCardPng(context, assistant)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(png) }
                }
            } catch (exception: Exception) {
                fail(exception)
            } finally {
                exporting = false
            }
        }
    }

    fun share() {
        exporting = true
        scope.launch {
            try {
                val png = buildCharacterCardPng(context, assistant)
                val uri = withContext(Dispatchers.IO) {
                    val file = File(File(context.cacheDir, "export"), fileName)
                    file.parentFile?.mkdirs()
                    file.writeBytes(png)
                    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                }
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(intent, null))
            } catch (exception: Exception) {
                fail(exception)
            } finally {
                exporting = false
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.assistant_page_export_tavern_card)) },
        text = { Text(stringResource(R.string.assistant_page_export_tavern_card_desc, fileName)) },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !exporting) {
                Text(stringResource(R.string.export_cancel))
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = ::share, enabled = !exporting) {
                    Text(stringResource(R.string.export_share))
                }
                TextButton(
                    onClick = { createDocumentLauncher.launch(fileName) },
                    enabled = !exporting,
                ) {
                    Text(stringResource(R.string.export_to_file))
                }
            }
        },
    )
}
