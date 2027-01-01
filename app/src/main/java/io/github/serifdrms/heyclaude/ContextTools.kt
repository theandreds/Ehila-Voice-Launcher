package io.github.serifdrms.heyclaude

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings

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

/** The app's own page in the phone's settings, where refused permissions can still be given. */
fun Context.openAppPage(): Boolean = open(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$packageName")

/** Where the phone's settings list the app's notifications. */
fun Context.openNotificationPage(): Boolean = runCatching {
    startActivity(
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName),
    )
}.isSuccess || openAppPage()
