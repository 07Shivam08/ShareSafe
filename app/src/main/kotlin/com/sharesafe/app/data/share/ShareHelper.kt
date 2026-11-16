package com.sharesafe.app.data.share

import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import com.sharesafe.app.ShareReceiverActivity
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

object ShareHelper {

    fun uriFor(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    /**
     * Chooser intent for one or many masked PNGs. Read permission is granted per-URI and only
     * to the app the user picks; ClipData makes the grant work for ACTION_SEND_MULTIPLE too.
     */
    fun shareIntent(context: Context, files: List<File>): Intent {
        val uris = files.map { uriFor(context, it) }
        val send = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
        }
        send.type = "image/png"
        send.clipData = ClipData.newRawUri(null, uris[0]).also { clip -> uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) } }
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        // Don't offer "Redact with ShareSafe" inside ShareSafe's own share sheet.
        val self = arrayOf(ComponentName(context, ShareReceiverActivity::class.java))
        return Intent.createChooser(send, null)
            .putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, self)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    /**
     * Pulls image URIs out of an incoming ACTION_SEND / ACTION_SEND_MULTIPLE intent.
     * Any app can send us anything: a String instead of a Uri (ClassCastException on Android ≤ 12),
     * a malformed parcel (BadParcelableException), or a link to ShareSafe's *own* private files.
     * Each source is read defensively so a bad share just shows nothing instead of crashing.
     */
    fun incomingUris(intent: Intent?, ownAuthority: String? = null, allowOwn: Boolean = false): List<Uri> {
        intent ?: return emptyList()
        val out = LinkedHashSet<Uri>()
        when (intent.action) {
            Intent.ACTION_SEND -> runCatching { intent.streamExtra() }.getOrNull()?.let { out += it }
            Intent.ACTION_SEND_MULTIPLE -> runCatching { intent.streamListExtra().filterIsInstance<Uri>() }.getOrNull()?.let { out += it }
        }
        runCatching {
            intent.clipData?.let { clip -> for (i in 0 until clip.itemCount) clip.getItemAt(i).uri?.let { out += it } }
        }
        return out.filter { uri ->
            val scheme = uri.scheme?.lowercase()
            (scheme == "content" || scheme == "file") &&
                // Another app must not be able to make us open (and then re-share) our own history files.
                (allowOwn || ownAuthority == null || uri.authority != ownAuthority)
        }
    }

    @Suppress("DEPRECATION")
    private fun Intent.streamExtra(): Uri? =
        if (android.os.Build.VERSION.SDK_INT >= 33) getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        else getParcelableExtra(Intent.EXTRA_STREAM)

    @Suppress("DEPRECATION")
    private fun Intent.streamListExtra(): List<Uri> =
        (if (android.os.Build.VERSION.SDK_INT >= 33) getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
        else getParcelableArrayListExtra(Intent.EXTRA_STREAM)) ?: emptyList()
}
