package com.flowmessage.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.flowmessage.FlowMessageApp
import com.flowmessage.MainActivity
import com.flowmessage.system.MessageReminderManager
import com.flowmessage.system.MessageReminderReceiver
import com.flowmessage.system.ReminderNotifications
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@AndroidEntryPoint
class ReminderWidgetClickActivity : ComponentActivity() {
    @Inject lateinit var reminders: MessageReminderManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val widgets = (application as FlowMessageApp).reminderWidgets
        val widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val id = intent.getStringExtra(ID)
        if (id == null || widgetId !in widgets.ids()) {
            finish()
            return
        }
        lifecycleScope.launch {
            try {
                when (intent.action) {
                    DONE, SNOOZE -> widgets.perform(checkNotNull(intent.action), id, intent.getStringExtra(GENERATION),
                        intent.getStringExtra(TOKEN))
                    OPEN, CONVERSATION -> {
                        val route = Intent(this@ReminderWidgetClickActivity, MainActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        if (intent.action == CONVERSATION) {
                            val thread = reminders.get(id)?.threadId
                            route.data = if (thread != null) Uri.Builder().scheme("flowmessage")
                                .authority("chat").appendPath(thread).build() else Uri.parse("flowmessage://reminders")
                        } else {
                            route.action = ReminderNotifications.OPEN
                            route.putExtra(MessageReminderReceiver.ID, id)
                        }
                        startActivity(route)
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                Log.w("ReminderWidget", "Could not perform reminder action", failure)
                Toast.makeText(this@ReminderWidgetClickActivity, "Couldn’t open or update the reminder", Toast.LENGTH_SHORT).show()
            } finally {
                finish()
            }
        }
    }

    companion object {
        internal const val OPEN = "com.flowmessage.widget.reminders.OPEN"
        internal const val CONVERSATION = "com.flowmessage.widget.reminders.CONVERSATION"
        internal const val DONE = "com.flowmessage.widget.reminders.DONE"
        internal const val SNOOZE = "com.flowmessage.widget.reminders.SNOOZE"
        internal const val ID = "id"
        internal const val GENERATION = "generation"
        internal const val TOKEN = "alert_token"
    }
}
