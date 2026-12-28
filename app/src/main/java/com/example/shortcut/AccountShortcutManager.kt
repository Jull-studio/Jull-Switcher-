package com.example.shortcut

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.example.MainActivity
import com.example.data.AccountEntity
import com.example.data.WebAppEntity

/**
 * Manages pinned home screen shortcuts for specific accounts.
 * Launching a shortcut always routes through MainActivity's App Lock gate.
 */
object AccountShortcutManager {
    const val ACTION_OPEN_ACCOUNT_SHORTCUT = "com.example.action.OPEN_ACCOUNT_SHORTCUT"
    const val EXTRA_SHORTCUT_ACCOUNT_ID = "extra_shortcut_account_id"

    fun shortcutId(accountId: Long): String = "account_$accountId"

    fun canRequestPinShortcut(context: Context): Boolean {
        return runCatching {
            ShortcutManagerCompat.isRequestPinShortcutSupported(context)
        }.getOrDefault(false)
    }

    fun requestPinAccountShortcut(
        context: Context,
        account: AccountEntity,
        app: WebAppEntity,
    ): Boolean {
        if (!canRequestPinShortcut(context)) return false
        return runCatching {
            val launchIntent = Intent(context, MainActivity::class.java).apply {
                action = ACTION_OPEN_ACCOUNT_SHORTCUT
                putExtra(EXTRA_SHORTCUT_ACCOUNT_ID, account.id)
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val shortLabel = account.displayName.trim().ifBlank { app.name }.take(24)
            val longLabel = "${app.name}: $shortLabel".take(48)
            val iconBitmap = createBadgeBitmap(shortLabel, account.colorHex)

            val shortcut = ShortcutInfoCompat.Builder(context, shortcutId(account.id))
                .setShortLabel(shortLabel)
                .setLongLabel(longLabel)
                .setIcon(IconCompat.createWithBitmap(iconBitmap))
                .setIntent(launchIntent)
                .build()

            ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
        }.getOrDefault(false)
    }

    fun disableAccountShortcut(context: Context, accountId: Long, disabledMessage: String) {
        val id = shortcutId(accountId)
        runCatching {
            ShortcutManagerCompat.disableShortcuts(context, listOf(id), disabledMessage)
        }
        runCatching {
            ShortcutManagerCompat.removeDynamicShortcuts(context, listOf(id))
        }
    }

    fun extractAccountId(intent: Intent?): Long? {
        if (intent == null || intent.action != ACTION_OPEN_ACCOUNT_SHORTCUT) return null
        val id = intent.getLongExtra(EXTRA_SHORTCUT_ACCOUNT_ID, -1L)
        return id.takeIf { it > 0L }
    }

    private fun createBadgeBitmap(label: String, colorHex: String): Bitmap {
        val size = 192
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val accent = runCatching { Color.parseColor(colorHex) }.getOrDefault(Color.parseColor("#8EB0FF"))

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#262A33")
            style = Paint.Style.FILL
        }
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, bgPaint)

        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            style = Paint.Style.STROKE
            strokeWidth = 14f
        }
        canvas.drawCircle(size / 2f, size / 2f, size / 2f - 12f, ringPaint)

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            textSize = 86f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val initial = label.firstOrNull()?.uppercaseChar()?.toString() ?: "A"
        val yOffset = (size / 2f) - ((textPaint.descent() + textPaint.ascent()) / 2f)
        canvas.drawText(initial, size / 2f, yOffset, textPaint)
        return bitmap
    }
}
