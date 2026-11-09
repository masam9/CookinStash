package com.sabri.recipes.work

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.sabri.recipes.MainActivity
import com.sabri.recipes.R

/** Notifications for background extraction: "Getting recipe…", "Recipe ready", "Couldn't get the recipe". */
object Notifications {
    private const val CHANNEL_PROGRESS = "extract_progress"
    private const val CHANNEL_RESULT = "extract_result"

    /** Intent extras MainActivity reacts to when a notification is tapped. */
    const val EXTRA_OPEN_RECIPE = "com.sabri.recipes.OPEN_RECIPE"
    const val EXTRA_PREFILL_LINK = "com.sabri.recipes.PREFILL_LINK"

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_PROGRESS, "Getting recipes", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Shown while a shared post is being read"
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_RESULT, "Recipe ready", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "When a recipe from a shared post is ready, or couldn't be read"
            },
        )
    }

    fun progressId(workName: String) = 10_000 + (workName.hashCode() and 0xFFFF)
    private fun resultId(workName: String) = 100_000 + (workName.hashCode() and 0xFFFF)

    fun progress(context: Context): Notification =
        NotificationCompat.Builder(context, CHANNEL_PROGRESS)
            .setSmallIcon(R.drawable.ic_stat_recipe)
            .setContentTitle("Getting recipe…")
            .setContentText("Reading the post and finding the ingredients")
            .setProgress(0, 0, true)
            .setOngoing(true)
            .setSilent(true)
            .build()

    fun ready(context: Context, workName: String, recipeId: Long, title: String) {
        val open = Intent(context, MainActivity::class.java).putExtra(EXTRA_OPEN_RECIPE, recipeId)
        post(
            context, resultId(workName),
            NotificationCompat.Builder(context, CHANNEL_RESULT)
                .setSmallIcon(R.drawable.ic_stat_recipe)
                .setContentTitle("Recipe ready: $title")
                .setContentText("Tap to open it")
                .setContentIntent(pending(context, workName, open))
                .setAutoCancel(true)
                .build(),
        )
    }

    fun failed(context: Context, workName: String, link: String?, message: String) {
        val retry = Intent(context, MainActivity::class.java).putExtra(EXTRA_PREFILL_LINK, link.orEmpty())
        post(
            context, resultId(workName),
            NotificationCompat.Builder(context, CHANNEL_RESULT)
                .setSmallIcon(R.drawable.ic_stat_recipe)
                .setContentTitle("Couldn't get the recipe")
                .setContentText(message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(message))
                .setContentIntent(pending(context, workName, retry))
                .setAutoCancel(true)
                .build(),
        )
    }

    private fun pending(context: Context, workName: String, intent: Intent): PendingIntent {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(
            context, resultId(workName), intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    fun canPost(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission") // checked by canPost()
    private fun post(context: Context, id: Int, notification: Notification) {
        if (!canPost(context)) return
        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (_: SecurityException) {
            // Permission was revoked between the check and the call.
        }
    }
}
