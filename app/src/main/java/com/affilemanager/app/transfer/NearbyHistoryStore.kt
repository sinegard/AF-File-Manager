package com.affilemanager.app.transfer

import android.database.sqlite.SQLiteDatabase
import android.util.AtomicFile
import androidx.core.database.sqlite.transaction
import org.json.JSONArray
import org.json.JSONObject
import java.io.Closeable
import java.io.File

private class LegacyTransferHistory(directory: File) {
    companion object {
        private const val MAX_FILE_BYTES = 8 * 1_048_576L
    }

    private val file = AtomicFile(File(directory, "nearby-transfer-history.json"))

    fun load(): List<NearbyTransferHistorySession> {
        val base = file.baseFile
        if (!exists()) return emptyList()
        return file.openRead().use { input ->
            require(base.isFile && base.length() in 1..MAX_FILE_BYTES) { "Perdavimų istorijos failas netinkamas" }
            val root = JSONObject(input.readBytes().toString(Charsets.UTF_8))
            val version = root.optInt("version")
            require(version in 1..2) { "Perdavimų istorijos versija nepalaikoma" }
            val rows = root.optJSONArray("sessions") ?: error("Perdavimų istorijos failas netinkamas")
            require(rows.length() <= NearbyTransferHistoryRules.MAX_SESSIONS) { "Perdavimų istorija per didelė" }
            NearbyTransferHistoryRules.normalize(List(rows.length()) { index -> decodeSession(rows.getJSONObject(index), version) })
        }
    }

    fun exists() = file.baseFile.exists() || File(file.baseFile.path + ".bak").exists()

    fun clear() {
        file.delete()
        check(!exists()) { "Perdavimų istorijos išvalyti nepavyko" }
    }

    private fun decodeSession(row: JSONObject, version: Int): NearbyTransferHistorySession {
        val files = row.optJSONArray("files") ?: JSONArray()
        val messages = row.optJSONArray("messages") ?: JSONArray()
        require(files.length() <= NearbyTransferHistoryRules.MAX_FILES_PER_SESSION) { "Perdavimų istorija per didelė" }
        require(messages.length() <= NearbyTransferHistoryRules.MAX_MESSAGES_PER_SESSION) { "Perdavimų istorija per didelė" }
        return NearbyTransferHistorySession(
            id = row.getString("id").take(80),
            peerName = row.getString("peer").take(NearbyPairing.MAX_NAME_LENGTH),
            groupName = if (row.isNull("group")) null else row.optString("group").take(NearbyGroupInvite.MAX_GROUP_NAME_LENGTH),
            startedAtMillis = row.getLong("started"),
            updatedAtMillis = row.getLong("updated"),
            endedAtMillis = row.optLong("ended").takeIf { !row.isNull("ended") && it > 0L },
            totalFileCount = row.optInt("fileCount").coerceAtLeast(0),
            totalBytes = row.optLong("totalBytes").coerceAtLeast(0L),
            filesTruncated = row.optBoolean("truncated"),
            files = List(files.length()) { index ->
                val item = files.getJSONObject(index)
                NearbyTransferHistoryFile(
                    id = item.getString("id").take(1_200),
                    relativePath = item.getString("path").takeLast(NearbyTransferHistoryRules.MAX_STORED_PATH_CHARS),
                    sizeBytes = item.getLong("size").coerceAtLeast(0L),
                    transferredBytes = item.getLong("transferred").coerceAtLeast(0L),
                    status = runCatching { TransferFileStatus.valueOf(item.getString("status")) }.getOrDefault(TransferFileStatus.FAILED),
                    outgoing = item.optBoolean("outgoing"),
                    notAttempted = item.optBoolean("notAttempted"),
                    savedName = item.optString("savedName").takeIf { it.length in 1..255 && '/' !in it && '\\' !in it && it.none(Char::isISOControl) },
                    localPath = if (version >= 2 && !item.isNull("localPath")) {
                        item.optString("localPath").takeIf {
                            it.length in 1..NearbyTransferHistoryRules.MAX_LOCAL_PATH_CHARS && it.none(Char::isISOControl)
                        }
                    } else null,
                )
            },
            messages = List(messages.length()) { index ->
                val item = messages.getJSONObject(index)
                NearbyChatMessage(
                    id = item.getString("id").take(80),
                    senderName = item.getString("sender").take(NearbyPairing.MAX_NAME_LENGTH),
                    body = NearbyChatController.validate(item.getString("body")),
                    outgoing = item.optBoolean("outgoing"),
                    timestampMillis = item.getLong("timestamp"),
                )
            },
        )
    }
}

/** The history lives in noBackupFilesDir. Each event is a separate, bounded row;
 * a read never materializes the entire conversation or its attachments. */
internal class NearbyHistoryStore(directory: File) : Closeable {
    companion object {
        const val PAGE_SIZE = 100
        const val MAX_AVATAR_BYTES = 4096
    }

    private val legacy = LegacyTransferHistory(directory)
    private val db = SQLiteDatabase.openOrCreateDatabase(File(directory, "nearby-transfer-history.db"), null)

    init {
        try {
            db.setForeignKeyConstraintsEnabled(true)
            if (db.version == 0) db.transaction {
                execSQL("""CREATE TABLE sessions(
                    id TEXT PRIMARY KEY, peer TEXT NOT NULL, label TEXT, started INTEGER NOT NULL,
                    updated INTEGER NOT NULL, ended INTEGER, avatar BLOB, custom INTEGER DEFAULT 0,
                    files INTEGER DEFAULT 0, bytes INTEGER DEFAULT 0, messages INTEGER DEFAULT 0,
                    originalCount INTEGER DEFAULT 0, originalBytes INTEGER DEFAULT 0)""")
                execSQL("CREATE INDEX recent ON sessions(updated DESC, id)")
                execSQL("""CREATE TABLE events(
                    seq INTEGER PRIMARY KEY, sid TEXT NOT NULL REFERENCES sessions(id) ON DELETE CASCADE,
                    kind INTEGER NOT NULL, key TEXT NOT NULL, outgoing INTEGER NOT NULL, sender TEXT,
                    body TEXT NOT NULL, stamp INTEGER, size INTEGER DEFAULT 0, done INTEGER,
                    status TEXT, path TEXT, skipped INTEGER, saved TEXT, UNIQUE(sid,kind,key))""")
                execSQL("CREATE INDEX timeline ON events(sid,seq)")
                execSQL("CREATE INDEX oldest ON events(kind,seq)")
                execSQL("CREATE TABLE totals(kind INTEGER PRIMARY KEY, n INTEGER)")
                execSQL("INSERT INTO totals VALUES (0,0),(1,0)")
                execSQL("""CREATE TRIGGER added AFTER INSERT ON events BEGIN
                    UPDATE sessions SET files=files+1-new.kind, bytes=bytes+new.size,
                        messages=messages+new.kind WHERE id=new.sid;
                    UPDATE totals SET n=n+1 WHERE kind=new.kind;
                    END""")
                execSQL("""CREATE TRIGGER removed AFTER DELETE ON events BEGIN
                    UPDATE totals SET n=n-1 WHERE kind=old.kind;
                    UPDATE sessions SET files=files-1+old.kind, bytes=bytes-old.size,
                        messages=messages-old.kind WHERE id=old.sid;
                    DELETE FROM sessions WHERE id=old.sid AND files=0 AND messages=0;
                    END""")
                legacy.load().asReversed().forEach { insert(it) }
                trim()
                version = 1
            }
            check(db.version == 1) { "Perdavimų istorijos versija nepalaikoma" }
            // Only remove the legacy file after the migration transaction committed.
            if (legacy.exists()) legacy.clear()
        } catch (failure: Throwable) {
            db.close()
            throw failure
        }
    }

    fun save(delta: NearbyTransferHistorySession) {
        if (delta.messages.isEmpty() && delta.files.isEmpty()) return
        db.transaction {
            insert(delta)
            trim()
        }
    }

    private fun insert(s: NearbyTransferHistorySession) {
        db.execSQL("""INSERT OR IGNORE INTO sessions
            (id,peer,label,started,updated,ended,originalCount,originalBytes) VALUES(?,?,?,?,?,?,?,?)""",
            arrayOf<Any?>(s.id, s.peerName, s.groupName, s.startedAtMillis, s.updatedAtMillis, s.endedAtMillis,
                if (s.filesTruncated) s.totalFileCount else 0, if (s.filesTruncated) s.totalBytes else 0L))
        db.execSQL("UPDATE sessions SET updated=?,ended=? WHERE id=?", arrayOf<Any?>(s.updatedAtMillis, s.endedAtMillis, s.id))
        if (s.messages.isNotEmpty()) db.compileStatement("""INSERT OR IGNORE INTO events
            (sid,kind,key,outgoing,sender,body,stamp) VALUES(?,1,?,?,?,?,?)""").use { statement ->
            statement.bindString(1, s.id)
            for (message in s.messages) {
                statement.bindString(2, message.id)
                statement.bindLong(3, if (message.outgoing) 1 else 0)
                statement.bindString(4, message.senderName)
                statement.bindString(5, message.body)
                statement.bindLong(6, message.timestampMillis)
                statement.executeInsert()
            }
        }
        if (s.files.isNotEmpty()) db.compileStatement("""INSERT OR IGNORE INTO events
            (sid,kind,key,outgoing,sender,body,size,done,status,path,skipped,saved)
            VALUES(?,0,?,?,?,?,?,?,?,?,?,?)""").use { statement ->
            statement.bindString(1, s.id)
            for (file in s.files) {
                statement.bindString(2, file.id)
                statement.bindLong(3, if (file.outgoing) 1 else 0)
                if (file.senderName == null) statement.bindNull(4) else statement.bindString(4, file.senderName)
                statement.bindString(5, file.relativePath)
                statement.bindLong(6, file.sizeBytes)
                statement.bindLong(7, file.transferredBytes)
                statement.bindString(8, file.status.name)
                if (file.localPath == null) statement.bindNull(9) else statement.bindString(9, file.localPath)
                statement.bindLong(10, if (file.notAttempted) 1 else 0)
                if (file.savedName == null) statement.bindNull(11) else statement.bindString(11, file.savedName)
                // A retry or a cleaned-up staging path changes an existing row, not its order.
                if (statement.executeInsert() == -1L) db.execSQL("""UPDATE events SET done=?,status=?,path=?,
                    skipped=?,saved=?,sender=coalesce(?,sender) WHERE sid=? AND kind=0 AND key=?""",
                    arrayOf<Any?>(file.transferredBytes, file.status.name, file.localPath, if (file.notAttempted) 1 else 0,
                        file.savedName, file.senderName, s.id, file.id))
            }
        }
    }

    private fun trim() {
        // Count files separately: receiving a large folder must not evict the chat.
        db.execSQL("""DELETE FROM events WHERE seq IN (SELECT seq FROM events WHERE kind=0
            ORDER BY seq LIMIT (SELECT max(0,n-${NearbyTransferHistoryRules.MAX_FILES_PER_SESSION}) FROM totals WHERE kind=0))""")
        db.execSQL("""DELETE FROM events WHERE seq IN (SELECT seq FROM events WHERE kind=1
            ORDER BY seq LIMIT (SELECT max(0,n-${NearbyTransferHistoryRules.MAX_MESSAGES_PER_SESSION}) FROM totals WHERE kind=1))""")
    }

    fun end(id: String, time: Long) {
        db.execSQL("UPDATE sessions SET ended=? WHERE id=?", arrayOf<Any?>(time, id))
    }

    fun avatar(id: String, bytes: ByteArray?, custom: Boolean) {
        require(bytes == null || bytes.size in 1..MAX_AVATAR_BYTES)
        if (custom) db.execSQL("UPDATE sessions SET avatar=?,custom=? WHERE id=?",
            arrayOf<Any?>(bytes, if (bytes == null) 0 else 1, id))
        else db.execSQL("UPDATE sessions SET avatar=? WHERE id=? AND custom=0", arrayOf<Any?>(bytes, id))
    }

    fun clear() {
        if (legacy.exists()) legacy.clear()
        db.transaction { execSQL("DELETE FROM sessions") }
    }

    fun page(id: String?, page: Int): List<NearbyTransferHistorySession> {
        require(page in 0..(NearbyTransferHistoryRules.MAX_SESSIONS * 2 / PAGE_SIZE))
        val offset = page * PAGE_SIZE
        val columns = """SELECT id,peer,label,started,updated,ended,avatar,files,bytes,messages,originalCount,originalBytes
            FROM sessions"""
        val rows = if (id == null) db.rawQuery(
            "$columns ORDER BY updated DESC,id LIMIT ${PAGE_SIZE + 1} OFFSET $offset", null)
        else db.rawQuery("$columns WHERE id=?", arrayOf(id))
        return rows.use {
            buildList {
                while (it.moveToNext()) {
                    val session = NearbyTransferHistorySession(
                        id = it.getString(0), peerName = it.getString(1), groupName = it.getString(2),
                        startedAtMillis = it.getLong(3), updatedAtMillis = it.getLong(4),
                        endedAtMillis = if (it.isNull(5)) null else it.getLong(5),
                        avatar = if (it.isNull(6)) null else it.getBlob(6),
                        totalFileCount = maxOf(it.getInt(7), it.getInt(10)),
                        storedFileCount = it.getInt(7),
                        totalBytes = maxOf(it.getLong(8), it.getLong(11)),
                        messageCount = it.getInt(9), filesTruncated = it.getInt(10) > it.getInt(7),
                    )
                    add(if (id == null) session else readEvents(session, offset))
                }
            }
        }
    }
    private fun readEvents(s: NearbyTransferHistorySession, offset: Int): NearbyTransferHistorySession {
        val files = mutableListOf<NearbyTransferHistoryFile>()
        val messages = mutableListOf<NearbyChatMessage>()
        db.rawQuery("""SELECT kind,key,outgoing,sender,body,stamp,size,done,status,path,skipped,saved
            FROM events WHERE sid=? ORDER BY seq DESC LIMIT $PAGE_SIZE OFFSET $offset""", arrayOf(s.id)).use { row ->
            while (row.moveToNext()) {
                if (row.getInt(0) == 1) messages.add(NearbyChatMessage(
                    row.getString(1), row.getString(3), row.getString(4), row.getInt(2) != 0, row.getLong(5)))
                else files.add(NearbyTransferHistoryFile(
                    id = row.getString(1), relativePath = row.getString(4), sizeBytes = row.getLong(6),
                    transferredBytes = row.getLong(7), status = TransferFileStatus.valueOf(row.getString(8)),
                    outgoing = row.getInt(2) != 0, senderName = row.getString(3), localPath = row.getString(9),
                    notAttempted = row.getInt(10) != 0, savedName = row.getString(11)))
            }
        }
        return s.copy(files = files.asReversed(), messages = messages.asReversed())
    }

    override fun close() = db.close()
}
