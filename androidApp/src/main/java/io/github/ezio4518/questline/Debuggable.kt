package io.github.ezio4518.questline

import android.content.Context
import android.content.pm.ApplicationInfo
import androidx.core.content.pm.PackageInfoCompat

/** The version code of a build without `-Prelease`, see the build file of this module. */
private const val NO_RELEASE = 1

/** True in the app that a developer runs, false in the one that users get. */
internal val Context.isDebuggable: Boolean
    get() = applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0

/** False also in the builds for the speed tests, whose robot is no user. */
internal val Context.isPublished: Boolean
    get() = !isDebuggable && versionCode() > NO_RELEASE

internal fun Context.versionCode(): Int =
    PackageInfoCompat.getLongVersionCode(packageManager.getPackageInfo(packageName, 0)).toInt()
