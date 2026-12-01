package com.nispax.lockd.data

import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable

data class LaunchableApp(
    val packageName: String,
    val label: String,
    val icon: Drawable
)

class AppCatalogRepository(private val context: Context) {
    @Suppress("DEPRECATION")
    fun loadLaunchableApps(): List<LaunchableApp> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val homePackages = context.packageManager.queryIntentActivities(homeIntent, 0)
            .mapNotNull { it.activityInfo?.packageName }
            .toSet()
        return context.packageManager.queryIntentActivities(intent, 0)
            .asSequence()
            .mapNotNull { resolve ->
                val info = resolve.activityInfo ?: return@mapNotNull null
                val packageName = info.packageName
                if (packageName == context.packageName ||
                    packageName in LockdSystemPackages.excluded || packageName in homePackages
                ) return@mapNotNull null
                val appInfo = info.applicationInfo ?: return@mapNotNull null
                LaunchableApp(
                    packageName = packageName,
                    label = resolve.loadLabel(context.packageManager).toString(),
                    icon = appInfo.loadIcon(context.packageManager)
                )
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
            .toList()
    }
}
