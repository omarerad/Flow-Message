package com.flowmessage

import android.database.sqlite.SQLiteDatabase
import android.os.SystemClock
import android.util.Log
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.flowmessage.data.local.AppDatabase
import com.flowmessage.data.local.SpamMetadata
import com.flowmessage.data.model.AppSettings
import com.flowmessage.data.model.SpamSensitivity
import com.flowmessage.di.AppModule
import com.flowmessage.system.OfflineSpamModel
import com.flowmessage.system.SpamClassifier
import com.flowmessage.system.SpamProtection
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SpamProtectionTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val example = "Your account is locked. Enter your password immediately at http://192.0.2.1/verify"

    @Test
    fun migrationAndFeedbackSurviveReopening(): Unit = runBlocking {
        val name = "spam-fixture-${UUID.randomUUID()}.db"
        val builder = { Room.databaseBuilder(context, AppDatabase::class.java, name)
            .addMigrations(AppModule.MIGRATION_6_7, AppModule.MIGRATION_7_8).build() }
        suspend fun withDatabase(action: suspend (AppDatabase) -> Unit) {
            val database = builder()
            try {
                action(database)
            } finally {
                database.close()
            }
        }
        try {
            withDatabase { it.openHelper.writableDatabase }
            // Reconstruct the v6 layout with a pre-upgrade row using a disposable database.
            SQLiteDatabase.openDatabase(context.getDatabasePath(name).path, null, SQLiteDatabase.OPEN_READWRITE).use {
                it.execSQL("DROP TABLE inbox_index")
                it.execSQL("DROP TABLE spam_metadata")
                it.execSQL("CREATE TABLE IF NOT EXISTS migration_fixture (id INTEGER PRIMARY KEY)")
                it.execSQL("INSERT INTO migration_fixture VALUES (42)")
                it.version = 6
            }
            val time = System.currentTimeMillis()
            withDatabase { database ->
                database.openHelper.writableDatabase.query("SELECT id FROM migration_fixture").use {
                    assertTrue(it.moveToFirst())
                    assertEquals(42, it.getInt(0))
                }
                val dao = database.spamMetadataDao()
                val protection = SpamProtection(context, dao)
                val settings = AppSettings(spamProtection = true)
                protection.inspect("msg_9000", time, "1234567890", "FIXTURE", example, settings, false, false)
                protection.inspect("msg_9001", time, "1234567890", "FIXTURE", example, settings, false, true)
                protection.inspect("msg_9002", time, "1234567890", "FIXTURE", example, settings, true, true)
                protection.inspect("msg_9003", time, "1234567890", "FIXTURE", example, AppSettings(), false, false)
                val entries = withTimeout(3_000) { dao.observeThread("1234567890").first() }.associateBy { it.messageId }
                assertEquals(setOf("msg_9000", "msg_9001"), entries.keys)
                assertTrue(entries.getValue("msg_9000").showWarning)
                assertFalse(entries.getValue("msg_9001").showWarning)
                protection.feedback("msg_9000", time, "1234567890", "FIXTURE", true)
            }
            withDatabase { database ->
                val dao = database.spamMetadataDao()
                val report = withTimeout(3_000) { dao.observeReports().first() }.single()
                dao.restoreAll(listOf(report))
                assertTrue(withTimeout(3_000) { dao.observeReports().first() }.isEmpty())
                val restored = withTimeout(3_000) { dao.observeThread(report.threadId).first() }
                    .single { it.messageId == report.messageId }
                assertEquals(SpamMetadata.RESTORED, restored.feedback)
                assertFalse(restored.showWarning)
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test
    fun measureInitializationColdAndBurstAnalysis() {
        val start = SystemClock.elapsedRealtimeNanos()
        val model = requireNotNull(context.assets.open("spam/uci-fsp1.bin").use(OfflineSpamModel::load))
        val initialized = SystemClock.elapsedRealtimeNanos()
        fun assess(text: String) = SpamClassifier.assess(
            text, SpamSensitivity.BALANCED, model = model.evaluate(text)
        )
        assertTrue(assess(example).warn)
        val cold = SystemClock.elapsedRealtimeNanos()
        val repetitions = 200
        repeat(repetitions) {
            assertTrue(assess(example).warn)
            assertFalse(assess("Your verification code is 643891. Please keep it private.").warn)
        }
        val warm = SystemClock.elapsedRealtimeNanos()
        val multipart = example + "\n" + "Your previous notification is still available in your inbox. ".repeat(8)
        assertTrue(assess(multipart).warn)
        val end = SystemClock.elapsedRealtimeNanos()
        Log.i("SpamFixture", "init_us=${(initialized - start) / 1000} cold_us=${(cold - initialized) / 1000} " +
            "burst_mean_us=${(warm - cold) / (repetitions * 2 * 1000L)} long_text_us=${(end - warm) / 1000}")
    }
}
