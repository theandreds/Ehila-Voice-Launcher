package io.github.serifdrms.heyclaude

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri

fun Context.isGranted(permission: String): Boolean =
    checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

val Context.mayRecord: Boolean get() = isGranted(Manifest.permission.RECORD_AUDIO)

/** Only sees packages listed under `<queries>` in the manifest. */
fun Context.isInstalled(packageName: String): Boolean = try {
    packageManager.getPackageInfo(packageName, 0)
    true
} catch (e: PackageManager.NameNotFoundException) {
    false
}

/** Opens a screen of the system or of another app; returns false if the phone has none for it. */
fun Context.open(action: String, uri: String? = null): Boolean = runCatching {
    startActivity(Intent(action, uri?.let(Uri::parse)))
}.isSuccess

fun Context.openStore(packageName: String): Boolean = open(Intent.ACTION_VIEW, "market://details?id=$packageName")
