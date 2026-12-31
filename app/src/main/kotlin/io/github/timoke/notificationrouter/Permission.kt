package io.github.timoke.notificationrouter

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import io.github.timoke.notificationrouter.alert.AlertListener

/** In the order in which setup asks for them. */
enum class Permission { BLUETOOTH, NOTIFICATIONS, NOTIFICATION_ACCESS }

fun missingPermissions(context: Context): Set<Permission> = buildSet {
    if (!context.isGranted(Manifest.permission.BLUETOOTH_CONNECT)) add(Permission.BLUETOOTH)
    if (!context.isGranted(Manifest.permission.POST_NOTIFICATIONS)) add(Permission.NOTIFICATIONS)
    if (!AlertListener.hasAccess(context)) add(Permission.NOTIFICATION_ACCESS)
}

private fun Context.isGranted(permission: String) = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
