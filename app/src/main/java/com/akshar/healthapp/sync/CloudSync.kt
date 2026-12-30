package com.akshar.healthapp.sync

import android.content.Context
import android.content.SharedPreferences
import androidx.room.InvalidationTracker
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.akshar.healthapp.HealthApp
import com.akshar.healthapp.TodayWidget
import com.akshar.healthapp.data.AppDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Two-way sync between the phone's database and Supabase, so things Claude logs from chat show up here.
 *
 * - Local changes are recorded by SQLite triggers into `sync_dirty` (no changes needed in the rest of the app).
 * - Push: dirty rows are upserted; rows that no longer exist locally are marked deleted = true in the cloud.
 * - Pull: rows whose server `synced_at` is newer than our cursor are written into the phone's tables.
 * The cloud tables use the same column names as the phone, so this works for every table without per-table code.
 */
object CloudSync {
    const val URL_BASE = "https://hukdmxrmcvcfrxpkaskf.supabase.co"
    const val KEY = "sb_publishable_1zwmTP3jPKQxOy_ssTnZ-Q_-bQZ-t7-" // publishable key: safe to ship, data is locked by RLS

    val TABLES = listOf(
        "foods", "food_entries", "saved_meals", "saved_meal_items", "exercises", "routines", "routine_exercises",
        "workouts", "workout_sets", "sleep_sessions", "meditation_sessions", "gym_extras",
        "weight_entries", "shopping_sections", "shopping_items", "recipes", "recipe_ingredients", "day_plan",
    )

    data class State(
        val email: String? = null,
        val lastSync: Long = 0,
        val syncing: Boolean = false,
        val error: String? = null,
        val notice: String? = null,
    ) { val signedIn get() = email != null }

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state

    private lateinit var sp: SharedPreferences
    private lateinit var db: AppDatabase
    private val mutex = Mutex()
    private val scope = CoroutineScope(Dispatchers.IO)
    private var pending: Job? = null
    private var pendingFull = false

    fun init(app: HealthApp) {
        sp = app.getSharedPreferences("cloud_sync", Context.MODE_PRIVATE)
        db = app.db
        _state.value = State(email = sp.getString("email", null), lastSync = sp.getLong("last_sync", 0))
        // Any change to a synced table: push it a few seconds later.
        db.invalidationTracker.addObserver(object : InvalidationTracker.Observer(TABLES.toTypedArray()) {
            override fun onInvalidated(tables: Set<String>) { if (state.value.signedIn) syncSoon(pushOnly = true) }
        })
        if (state.value.signedIn) schedule(app)
    }

    /** SQLite side: change log + triggers. Called every time the database opens; everything is idempotent. */
    fun installTriggers(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS sync_dirty (tbl TEXT NOT NULL, id TEXT NOT NULL, n INTEGER NOT NULL, PRIMARY KEY(tbl, id))")
        db.execSQL("CREATE TABLE IF NOT EXISTS sync_flag (k INTEGER PRIMARY KEY, applying INTEGER NOT NULL)")
        db.execSQL("INSERT OR REPLACE INTO sync_flag VALUES (1, 0)")
        for (t in TABLES) for ((ev, row) in listOf("INSERT" to "NEW", "UPDATE" to "NEW", "DELETE" to "OLD")) {
            db.execSQL(
                "CREATE TRIGGER IF NOT EXISTS sync_${ev.lowercase()}_$t AFTER $ev ON `$t` " +
                    "WHEN (SELECT applying FROM sync_flag WHERE k = 1) = 0 " +
                    "BEGIN INSERT OR REPLACE INTO sync_dirty VALUES ('$t', $row.id, random()); END"
            )
        }
    }

    fun syncSoon(pushOnly: Boolean = false) {
        if (!::sp.isInitialized || !state.value.signedIn) return
        val full = !pushOnly || (pending?.isActive == true && pendingFull)
        pending?.cancel()
        pendingFull = full
        pending = scope.launch {
            delay(if (full) 300 else 4000)
            sync(pushOnly = !full)
        }
    }

    // ---------- account ----------

    suspend fun signIn(email: String, password: String): String? = withContext(Dispatchers.IO) {
        try {
            val r = auth("token?grant_type=password", JSONObject().put("email", email.trim()).put("password", password))
            saveSession(r)
            // First sign-in on this phone: send everything that's already here.
            db.runInTransaction(Runnable {
                val w = db.openHelper.writableDatabase
                for (t in TABLES) w.execSQL("INSERT OR REPLACE INTO sync_dirty SELECT '$t', id, random() FROM `$t`")
            })
            sp.edit().putString("email", email.trim()).remove("cursors").apply()
            _state.value = State(email = email.trim())
            schedule(HealthApp.app)
            sync(false)
            null
        } catch (e: Exception) { friendly(e) }
    }

    /** Returns null when the account can be used straight away, or a message to show. */
    suspend fun signUp(email: String, password: String): String? = withContext(Dispatchers.IO) {
        try {
            val r = auth("signup", JSONObject().put("email", email.trim()).put("password", password))
            if (r.has("access_token")) signIn(email, password)
            else "Account created. Open the confirmation email from Supabase, tap the link, then come back and tap Sign in."
        } catch (e: Exception) { friendly(e) }
    }

    fun signOut() {
        sp.edit().clear().apply()
        WorkManager.getInstance(HealthApp.app).cancelUniqueWork("cloud_sync")
        _state.value = State()
    }

    private fun saveSession(r: JSONObject) {
        sp.edit()
            .putString("access", r.getString("access_token"))
            .putString("refresh", r.getString("refresh_token"))
            .putLong("expires", System.currentTimeMillis() + r.optLong("expires_in", 3600) * 1000)
            .apply()
    }

    private fun token(): String {
        val access = sp.getString("access", null) ?: throw SyncError("Signed out")
        if (System.currentTimeMillis() < sp.getLong("expires", 0) - 60_000) return access
        val refresh = sp.getString("refresh", null) ?: throw SyncError("Signed out")
        saveSession(auth("token?grant_type=refresh_token", JSONObject().put("refresh_token", refresh)))
        return sp.getString("access", null)!!
    }

    // ---------- sync ----------

    suspend fun sync(pushOnly: Boolean = false) = withContext(Dispatchers.IO) {
        if (!state.value.signedIn) return@withContext
        mutex.withLock {
            _state.value = state.value.copy(syncing = true)
            try {
                push()
                if (!pushOnly) pull()
                val t = System.currentTimeMillis()
                sp.edit().putLong("last_sync", t).apply()
                _state.value = state.value.copy(syncing = false, lastSync = t, error = null)
            } catch (e: Exception) {
                _state.value = state.value.copy(syncing = false, error = friendly(e))
            }
        }
    }

    private class Dirty(val tbl: String, val id: String, val n: Long)

    private fun push() {
        val w = db.openHelper.writableDatabase
        val dirty = mutableListOf<Dirty>()
        w.query("SELECT tbl, id, n FROM sync_dirty").use { c -> while (c.moveToNext()) dirty += Dirty(c.getString(0), c.getString(1), c.getLong(2)) }
        if (dirty.isEmpty()) return
        val auth = token()
        for ((tbl, items) in dirty.groupBy { it.tbl }) {
            if (tbl !in TABLES) continue
            for (chunk in items.chunked(300)) {
                val present = JSONArray()
                val foundIds = HashSet<String>()
                val marks = chunk.joinToString(",") { "?" }
                w.query("SELECT * FROM `$tbl` WHERE id IN ($marks)", chunk.map { it.id }.toTypedArray()).use { c ->
                    while (c.moveToNext()) {
                        val o = JSONObject()
                        for (i in 0 until c.columnCount) {
                            val v: Any = when (c.getType(i)) {
                                android.database.Cursor.FIELD_TYPE_INTEGER -> c.getLong(i)
                                android.database.Cursor.FIELD_TYPE_FLOAT -> c.getDouble(i)
                                android.database.Cursor.FIELD_TYPE_STRING -> c.getString(i)
                                else -> JSONObject.NULL
                            }
                            o.put(c.getColumnName(i), v)
                        }
                        o.put("deleted", false)
                        foundIds += o.getString("id")
                        present.put(o)
                    }
                }
                if (present.length() > 0) {
                    http("POST", "/rest/v1/$tbl?on_conflict=id", present.toString(), auth,
                        prefer = "resolution=merge-duplicates,return=minimal")
                }
                val gone = chunk.map { it.id }.filter { it !in foundIds }
                if (gone.isNotEmpty()) {
                    http("POST", "/rest/v1/rpc/mark_deleted", JSONObject().put("tbl", tbl).put("ids", JSONArray(gone)).toString(), auth)
                }
                // Clear only entries that weren't changed again while we were sending.
                db.runInTransaction(Runnable {
                    for (d in chunk) w.execSQL("DELETE FROM sync_dirty WHERE tbl = ? AND id = ? AND n = ?", arrayOf(d.tbl, d.id, d.n))
                })
            }
        }
    }

    private fun pull() {
        val auth = token()
        val cursors = JSONObject(sp.getString("cursors", null) ?: "{}")
        val w = db.openHelper.writableDatabase
        var changed = false
        for (tbl in TABLES) {
            val cols = HashSet<String>()
            w.query("PRAGMA table_info(`$tbl`)").use { c -> while (c.moveToNext()) cols += c.getString(1) }
            while (true) {
                val since = cursors.optString(tbl, "1970-01-01T00:00:00+00:00")
                val rows = JSONArray(http("GET", "/rest/v1/$tbl?select=*&synced_at=gt.${enc(since)}&order=synced_at.asc&limit=500", null, auth))
                if (rows.length() == 0) break
                @Suppress("DEPRECATION") db.beginTransaction()
                try {
                    w.execSQL("UPDATE sync_flag SET applying = 1 WHERE k = 1")
                    try {
                        for (i in 0 until rows.length()) {
                            val r = rows.getJSONObject(i)
                            val id = r.getString("id")
                            // Our own unsent edit wins over what the cloud has.
                            val localDirty = w.query("SELECT 1 FROM sync_dirty WHERE tbl = ? AND id = ?", arrayOf(tbl, id)).use { it.moveToFirst() }
                            if (localDirty) continue
                            if (r.optBoolean("deleted")) {
                                w.execSQL("DELETE FROM `$tbl` WHERE id = ?", arrayOf(id))
                            } else {
                                val names = cols.filter { r.has(it) }
                                val args = names.map { n -> r.get(n).let { if (it == JSONObject.NULL) null else if (it is Boolean) (if (it) 1 else 0) else it } }
                                try {
                                    w.execSQL(
                                        "INSERT OR REPLACE INTO `$tbl` (${names.joinToString(",") { "`$it`" }}) VALUES (${names.joinToString(",") { "?" }})",
                                        args.toTypedArray(),
                                    )
                                } catch (e: Exception) { /* a row the phone can't take (missing field): skip it */ }
                            }
                            changed = true
                        }
                    } finally {
                        w.execSQL("UPDATE sync_flag SET applying = 0 WHERE k = 1")
                    }
                    @Suppress("DEPRECATION") db.setTransactionSuccessful()
                } finally {
                    @Suppress("DEPRECATION") db.endTransaction()
                }
                cursors.put(tbl, rows.getJSONObject(rows.length() - 1).getString("synced_at"))
                sp.edit().putString("cursors", cursors.toString()).apply()
                if (rows.length() < 500) break
            }
        }
        if (changed) scope.launch { TodayWidget.render(HealthApp.app) }
    }

    // ---------- http ----------

    private class SyncError(msg: String) : Exception(msg)

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun auth(path: String, body: JSONObject): JSONObject =
        JSONObject(http("POST", "/auth/v1/$path", body.toString(), null))

    private fun http(method: String, path: String, body: String?, bearer: String?, prefer: String? = null): String {
        val c = URL(URL_BASE + path).openConnection() as HttpURLConnection
        c.requestMethod = method
        c.connectTimeout = 15_000; c.readTimeout = 30_000
        c.setRequestProperty("apikey", KEY)
        c.setRequestProperty("Authorization", "Bearer " + (bearer ?: KEY))
        c.setRequestProperty("Content-Type", "application/json")
        if (prefer != null) c.setRequestProperty("Prefer", prefer)
        if (body != null) { c.doOutput = true; c.outputStream.use { it.write(body.toByteArray()) } }
        val code = c.responseCode
        val text = (if (code < 400) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
        if (code >= 400) {
            val msg = try { JSONObject(text).let { it.optString("msg").ifEmpty { it.optString("error_description").ifEmpty { it.optString("message") } } } } catch (e: Exception) { "" }
            throw SyncError(msg.ifEmpty { "Server said $code" })
        }
        return text
    }

    private fun friendly(e: Exception): String = when (e) {
        is SyncError -> e.message ?: "Sync failed"
        is java.net.UnknownHostException, is java.net.SocketTimeoutException, is java.net.ConnectException -> "No internet connection"
        else -> e.message ?: e.javaClass.simpleName
    }

    // ---------- background ----------

    private fun schedule(context: Context) {
        val req = PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork("cloud_sync", ExistingPeriodicWorkPolicy.KEEP, req)
    }
}

class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        CloudSync.sync()
        return Result.success()
    }
}
