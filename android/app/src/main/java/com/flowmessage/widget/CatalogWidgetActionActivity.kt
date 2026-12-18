package com.flowmessage.widget

import com.flowmessage.system.AppLocales
import android.appwidget.AppWidgetManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.flowmessage.FlowMessageApp
import com.flowmessage.MainActivity
import com.flowmessage.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class CatalogWidgetActionActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as FlowMessageApp
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val kind = app.catalogWidgets.kind(id)
        val key = intent.getStringExtra("key")
        if (kind == null || key == null) {
            finish()
            return
        }
        lifecycleScope.launch {
            try {
                val config = WidgetStore(this@CatalogWidgetActionActivity).get(id)
                val content = withContext(Dispatchers.IO) { app.catalogWidgets.data.snapshot(kind, config) }
                val row = content.rows.firstOrNull { it.key == key && it.thread == intent.getStringExtra("thread") &&
                    it.at == intent.getLongExtra("time", 0L) } ?: return@launch
                val resources = AppLocales.localizedContext(this@CatalogWidgetActionActivity).resources
                when (intent.action?.substringAfterLast('.')) {
                    "open" -> open(row, focus = true)
                    "reply" -> open(row, focus = false)
                    "read" -> if (kind == WidgetKind.SLIDING) {
                        val updated = app.smsRepository.markMessageRead(row.thread, row.message, row.at)
                        if (!updated) Toast.makeText(
                            this@CatalogWidgetActionActivity,
                            resources.getString(R.string.widget_mark_read_failed),
                            Toast.LENGTH_SHORT
                        ).show()
                        app.catalogWidgets.refresh()
                    }
                    "copy", "copyNumber" -> {
                        val body = when {
                            kind == WidgetKind.PROFILE && intent.action?.endsWith(".copyNumber") == true ->
                                content.settings.userProfile.phone
                            kind == WidgetKind.PROFILE -> content.shareText
                            kind == WidgetKind.PINNED && config.showPreview -> row.body
                            else -> ""
                        }
                        if (body.isNotBlank()) getSystemService(ClipboardManager::class.java)
                            .setPrimaryClip(ClipData.newPlainText(
                                resources.getString(kind.titleRes),
                                body
                            ))
                    }
                    "share" -> if (kind == WidgetKind.PROFILE && content.shareText.isNotBlank()) {
                        startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                            .putExtra(Intent.EXTRA_TEXT, content.shareText), resources.getString(R.string.widget_share_profile_title)))
                    }
                }
            } finally {
                finish()
            }
        }
    }

    private fun open(row: WidgetEntry, focus: Boolean) {
        val route = Uri.Builder().scheme("flowmessage")
        if (row.route.isNotBlank()) {
            route.authority(row.route)
            if (row.route == "compose") route.appendQueryParameter("recipient", row.address).appendQueryParameter("body", row.body)
        } else {
            route.authority("chat").appendPath(row.thread)
            if (focus && row.message.isNotBlank() && row.at > 0) {
                route.appendQueryParameter("widgetMessage", row.message)
                route.appendQueryParameter("widgetTime", row.at.toString())
            }
        }
        val intent = Intent(this, MainActivity::class.java).setData(route.build())
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(intent)
    }
}
