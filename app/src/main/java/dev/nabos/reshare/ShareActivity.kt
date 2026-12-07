package dev.nabos.reshare

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.File

private sealed interface Step {
    data object Looking : Step
    data class Downloading(val index: Int, val count: Int, val fraction: Float?) : Step
    data class Failed(val message: String) : Step
}

/**
 * Share target: receives an Instagram link, downloads the media, and hands the files to the
 * messaging app chosen in settings (or the share sheet). Shown as a small card over the
 * app the link came from.
 */
class ShareActivity : ComponentActivity() {
    private var step by mutableStateOf<Step>(Step.Looking)
    private lateinit var fetcher: InstagramFetcher

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        fetcher = InstagramFetcher(this)
        setContent {
            MaterialTheme {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.35f))
                        .clickable(MutableInteractionSource(), indication = null) { finish() },
                    contentAlignment = Alignment.Center,
                ) {
                    // The fetcher's WebView has to be in the window for its scripts to run reliably.
                    AndroidView(
                        factory = { ctx ->
                            FrameLayout(ctx).apply {
                                (fetcher.webView.parent as? ViewGroup)?.removeView(fetcher.webView)
                                addView(fetcher.webView, FrameLayout.LayoutParams(1, 1))
                            }
                        },
                        modifier = Modifier.size(1.dp).alpha(0f),
                    )
                    StepCard(step, onClose = ::finish)
                }
            }
        }

        val text = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        val code = Links.shortcode(text)
        if (code == null) {
            step = Step.Failed("That's not an Instagram post or reel link.")
            return
        }
        lifecycleScope.launch { reshare(code) }
    }

    private suspend fun reshare(code: String) {
        try {
            val post = fetcher.fetch(code)
            step = Step.Downloading(0, post.items.size, null)
            val files = Downloader(this).download(post) { i, done, total ->
                step = Step.Downloading(i, post.items.size, if (total > 0) done.toFloat() / total else null)
            }
            send(post, files)
            finish()
        } catch (e: CancellationException) {
            throw e
        } catch (e: FetchError) {
            step = Step.Failed(e.message.orEmpty())
        } catch (e: Exception) {
            step = Step.Failed("Something went wrong: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    private fun send(post: Post, files: List<File>) {
        val settings = Settings(this)
        val uris = files.map { FileProvider.getUriForFile(this, "$packageName.files", it) }
        val mime = when {
            post.items.all { it.isVideo } -> "video/mp4"
            post.items.none { it.isVideo } -> "image/jpeg"
            else -> "*/*"
        }
        val text = when (settings.extra) {
            Extra.NOTHING -> null
            Extra.LINK -> post.link
            Extra.CAPTION -> listOfNotNull(
                post.author.takeIf { it.isNotEmpty() }?.let { "@$it" },
                post.caption.takeIf { it.isNotBlank() }?.trim()?.let { it.take(500) + if (it.length > 500) "…" else "" },
                post.link,
            ).joinToString("\n\n")
        }
        val intent = sendIntent(uris, mime, text)
        val target = settings.target
        if (target != null) {
            intent.component = target
            if (target.packageName in Targets.WHATSAPP_PACKAGES && settings.whatsappNumber.isNotEmpty()) {
                // Unofficial WhatsApp extra: opens that chat directly instead of the contact picker.
                intent.putExtra("jid", "${settings.whatsappNumber}@s.whatsapp.net")
            }
            try {
                startActivity(intent)
                return
            } catch (_: ActivityNotFoundException) {
                intent.component = null // app uninstalled: fall back to the share sheet
            } catch (_: SecurityException) {
                intent.component = null
            }
        }
        startActivity(Intent.createChooser(intent, "Send to…"))
    }

    override fun onDestroy() {
        fetcher.destroy()
        super.onDestroy()
    }
}

fun sendIntent(uris: List<Uri>, mime: String, text: String?): Intent {
    val intent = if (uris.size == 1) {
        Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
    }
    intent.type = mime
    if (text != null) intent.putExtra(Intent.EXTRA_TEXT, text)
    // ClipData carries the read grant for every file (EXTRA_STREAM alone only covers one).
    intent.clipData = ClipData.newRawUri(null, uris[0]).apply {
        uris.drop(1).forEach { addItem(ClipData.Item(it)) }
    }
    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    return intent
}

/** Starts the share flow for a pasted link (the "Try a link" box in settings). */
fun startReshare(context: Context, link: String) {
    context.startActivity(
        Intent(Intent.ACTION_SEND)
            .setComponent(ComponentName(context, ShareActivity::class.java))
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, link),
    )
}

@Composable
private fun StepCard(step: Step, onClose: () -> Unit) {
    Card(
        Modifier
            .padding(32.dp)
            .fillMaxWidth()
            .clickable(MutableInteractionSource(), indication = null) {}, // don't dismiss on card taps
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (step) {
                Step.Looking -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(24.dp))
                    Text("Finding the post…", Modifier.padding(start = 16.dp))
                }
                is Step.Downloading -> {
                    Text(
                        if (step.count > 1) "Downloading ${step.index + 1} of ${step.count}…"
                        else "Downloading…",
                    )
                    if (step.fraction == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                    else LinearProgressIndicator(progress = { step.fraction }, modifier = Modifier.fillMaxWidth())
                }
                is Step.Failed -> {
                    Text("Couldn't reshare", style = MaterialTheme.typography.titleMedium)
                    Text(step.message)
                }
            }
            TextButton(onClick = onClose, modifier = Modifier.align(Alignment.End)) {
                Text(if (step is Step.Failed) "Close" else "Cancel")
            }
        }
    }
}
