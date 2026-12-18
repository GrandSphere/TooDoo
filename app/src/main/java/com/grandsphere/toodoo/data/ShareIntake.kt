package com.grandsphere.toodoo.data

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Log

private val ignoredPackages = setOf(
    "android",
    "com.android.systemui",
    "com.android.shell",
    "com.android.intentresolver",
    "com.google.android.apps.nexuslauncher",
    "com.android.launcher3",
    "com.sec.android.app.launcher",
    "com.android.providers.media",
    "com.google.android.providers.media",
    "com.android.providers.downloads",
    "com.samsung.android.app.share",
    "com.samsung.android.share",
    "com.samsung.android.app.sharelive",
    "com.samsung.android.allshare.service.mediashare",
)

private val skippedExtras = setOf(
    Intent.EXTRA_TEXT,
    Intent.EXTRA_HTML_TEXT,
    Intent.EXTRA_SUBJECT,
    Intent.EXTRA_TITLE,
    Intent.EXTRA_EMAIL,
    Intent.EXTRA_CC,
    Intent.EXTRA_BCC,
    Intent.EXTRA_REFERRER_NAME,
    Intent.EXTRA_STREAM,
)

private val packageName = Regex("""^[a-zA-Z]\w*(\.[a-zA-Z]\w*)+$""")

fun Intent.isShare(): Boolean =
    action == Intent.ACTION_SEND || action == Intent.ACTION_SEND_MULTIPLE

fun Intent.sharedText(): String {
    getStringExtra(Intent.EXTRA_TEXT)?.let { if (it.isNotBlank()) return it }
    val clip = clipData ?: return ""
    return (0 until clip.itemCount)
        .mapNotNull { clip.getItemAt(it).text?.toString() }
        .filter { it.isNotBlank() }
        .joinToString("\n")
}

@Suppress("DEPRECATION")
fun Intent.sharedStreams(): List<Uri> {
    val out = LinkedHashSet<Uri>()
    if (action == Intent.ACTION_SEND) {
        val one = if (Build.VERSION.SDK_INT >= 33) {
            getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            getParcelableExtra(Intent.EXTRA_STREAM) as? Uri
        }
        if (one != null) out += one
    }
    if (action == Intent.ACTION_SEND_MULTIPLE) {
        val many = if (Build.VERSION.SDK_INT >= 33) {
            getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)
        }
        many?.forEach { out += it }
    }
    val clip = clipData
    if (clip != null) {
        for (index in 0 until clip.itemCount) {
            clip.getItemAt(index).uri?.let { out += it }
        }
    }
    return out.toList()
}

fun shareMarker(intent: Intent): String {
    return listOf(
        intent.action.orEmpty(),
        intent.getStringExtra(Intent.EXTRA_SUBJECT).orEmpty(),
        intent.sharedText(),
        intent.sharedStreams().joinToString(","),
    ).joinToString("|")
}

/** Package name and a display label. Label is "Shared" when Android omits the sender. */
fun readSource(activity: Activity, additionalTag: Boolean = true): Pair<String, String> {
    val intent = activity.intent
    // The current share's own referrer comes first. Activity.getReferrer() and
    // getLaunchedFromPackage() stay pointed at whoever first opened this
    // singleTask screen, which is the shell when it was started from a computer.
    val candidates = buildList {
        add(intent.referrerPackage())
        add(intent.referrerNamePackage())
        activity.referrer?.let { uri -> if (uri.scheme == "android-app") add(uri.host) }
        add(launchedFromPackage(activity))
        intent.sharedStreams().forEach { add(activity.providerPackage(it)) }
        intent.clipData?.let { clip ->
            for (index in 0 until clip.itemCount) {
                clip.getItemAt(index).uri?.let { add(activity.providerPackage(it)) }
            }
        }
        addAll(intent.packageExtras(activity))
    }
    val pkg = candidates.firstOrNull { it != null && it.isUsefulSender() }
    if (pkg == null) {
        Log.i("TooDoo", "Share source omitted")
        return "" to "Shared"
    }
    val label = runCatching {
        val pm = activity.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    }.getOrNull().orEmpty().ifBlank { "Shared" }
    val person = if (additionalTag) intent.personHint() else null
    val shown = if (person != null) "$label ($person)" else label
    Log.i("TooDoo", "Share source $pkg ($shown)")
    return pkg to shown
}

/**
 * A short name the sending app itself attached to the share.
 * WhatsApp and Outlook do not include the chat or account display name, and the
 * device profile name is not readable without system permissions, so this stays
 * empty unless the intent actually carries a name.
 */
fun Intent.personHint(): String? {
    val candidates = listOfNotNull(
        getStringExtra(Intent.EXTRA_TITLE),
        clipData?.description?.label?.toString(),
    )
    return candidates.firstNotNullOfOrNull { it.toPersonName() }
}

/** Lines worth keeping on the note that are not already the message. */
fun Intent.shareNote(subject: String?): String {
    val body = sharedText().trim()
    val person = personHint()
    val subjectLine = subject?.trim().orEmpty()
    val lines = mutableListOf<String>()
    if (subjectLine.isNotBlank() && !body.startsWith(subjectLine)) lines += subjectLine
    emailLine()?.let { lines += it }
    listOf(
        getStringExtra(Intent.EXTRA_TITLE)?.trim().orEmpty(),
        clipData?.description?.label?.toString()?.trim().orEmpty(),
    ).forEach { extra ->
        if (extra.isBlank() || extra == person || extra == subjectLine || body.contains(extra)) return@forEach
        if (lines.contains(extra)) return@forEach
        lines += extra
    }
    return (lines + body).filter { it.isNotBlank() }.joinToString("\n")
}

private fun String.toPersonName(): String? {
    val clean = trim().replace(Regex("\\s+"), " ")
    if (clean.length !in 2..40) return null
    if (clean.any { it == '\n' || it == '/' || it == '\\' || it == '@' || it == ':' || it == '.' }) return null
    if (clean.count { it.isLetter() } < 2) return null
    if (clean.any { !it.isLetter() && it != ' ' && it != '-' && it != '\'' && it != '’' }) return null
    return clean
}

private fun Intent.emailLine(): String? {
    val addresses = buildList {
        getStringArrayExtra(Intent.EXTRA_EMAIL)?.let { addAll(it) }
        getStringArrayExtra(Intent.EXTRA_CC)?.let { addAll(it) }
    }.map { it.trim() }.filter { it.isNotBlank() }.distinct()
    return addresses.takeIf { it.isNotEmpty() }?.joinToString(", ")
}

private fun String.isUsefulSender(): Boolean =
    isNotBlank() && this !in ignoredPackages && !contains("chooser", ignoreCase = true)

private fun launchedFromPackage(activity: Activity): String? {
    if (Build.VERSION.SDK_INT >= 34) return activity.launchedFromPackage
    return runCatching {
        val method = Activity::class.java.getDeclaredMethod("getLaunchedFromPackage")
        method.isAccessible = true
        method.invoke(activity) as? String
    }.getOrNull()
}

private fun Activity.providerPackage(uri: Uri): String? {
    if (uri.scheme != "content") return null
    val authority = uri.authority ?: return null
    return runCatching { packageManager.resolveContentProvider(authority, 0)?.packageName }.getOrNull()
}

private fun Intent.packageExtras(activity: Activity): List<String> {
    val bundle = extras ?: return emptyList()
    val found = mutableListOf<String>()
    for (key in bundle.keySet()) {
        if (key in skippedExtras) continue
        val text = bundle.getString(key) ?: continue
        if (!packageName.matches(text)) continue
        if (runCatching { activity.packageManager.getApplicationInfo(text, 0) }.isFailure) continue
        found += text
    }
    return found
}

private fun Intent.referrerPackage(): String? {
    val uri = referrerExtra() ?: return null
    return if (uri.scheme == "android-app") uri.host else null
}

private fun Intent.referrerNamePackage(): String? {
    val raw = getStringExtra(Intent.EXTRA_REFERRER_NAME) ?: return null
    val uri = Uri.parse(raw)
    return if (uri.scheme == "android-app") uri.host else null
}

@Suppress("DEPRECATION")
private fun Intent.referrerExtra(): Uri? {
    return if (Build.VERSION.SDK_INT >= 33) {
        getParcelableExtra(Intent.EXTRA_REFERRER, Uri::class.java)
    } else {
        getParcelableExtra(Intent.EXTRA_REFERRER) as? Uri
    }
}
