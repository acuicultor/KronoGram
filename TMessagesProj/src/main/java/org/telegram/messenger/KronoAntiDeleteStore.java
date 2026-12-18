package org.telegram.messenger;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.text.TextUtils;

import org.telegram.tgnet.TLRPC;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Isolated persistent SQLite archive for KronoGram Anti-Delete.
 * Decoupled from Telegram's cache4.db so clearing cache or resyncing history
 * never loses captured deleted messages or preserved media copies.
 */
public final class KronoAntiDeleteStore extends SQLiteOpenHelper {

    private static final String DB_NAME = "krono_anti_delete.db";
    private static final int DB_VERSION = 1;
    private static final String TABLE_DELETED = "deleted_messages";
    private static final int MAX_TOTAL_ROWS = 5000;
    private static final long MAX_PRESERVE_MEDIA_BYTES = 15L * 1024L * 1024L; // 15 MB cap per file

    private static volatile KronoAntiDeleteStore instance;
    private static final AtomicInteger insertCounter = new AtomicInteger(0);

    public static final class DeletedEntry {
        public final long id;
        public final int account;
        public final long dialogId;
        public final int msgId;
        public final long senderId;
        public final String senderName;
        public final int msgDate;
        public final long deletedAt;
        public final String text;
        public final String mediaType;
        public final String mediaPath;

        public DeletedEntry(long id, int account, long dialogId, int msgId, long senderId,
                            String senderName, int msgDate, long deletedAt,
                            String text, String mediaType, String mediaPath) {
            this.id = id;
            this.account = account;
            this.dialogId = dialogId;
            this.msgId = msgId;
            this.senderId = senderId;
            this.senderName = senderName != null ? senderName : "";
            this.msgDate = msgDate;
            this.deletedAt = deletedAt;
            this.text = text != null ? text : "";
            this.mediaType = mediaType != null ? mediaType : "";
            this.mediaPath = mediaPath != null ? mediaPath : "";
        }
    }

    private KronoAntiDeleteStore(Context context) {
        super(context.getApplicationContext(), DB_NAME, null, DB_VERSION);
    }

    public static KronoAntiDeleteStore getInstance() {
        KronoAntiDeleteStore local = instance;
        if (local == null) {
            synchronized (KronoAntiDeleteStore.class) {
                local = instance;
                if (local == null) {
                    Context ctx = ApplicationLoader.applicationContext;
                    if (ctx == null) {
                        return null;
                    }
                    local = new KronoAntiDeleteStore(ctx);
                    instance = local;
                }
            }
        }
        return local;
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL(
                "CREATE TABLE IF NOT EXISTS " + TABLE_DELETED + " (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        "account INTEGER NOT NULL, " +
                        "dialog_id INTEGER NOT NULL, " +
                        "msg_id INTEGER NOT NULL, " +
                        "sender_id INTEGER NOT NULL, " +
                        "sender_name TEXT, " +
                        "msg_date INTEGER NOT NULL, " +
                        "deleted_at INTEGER NOT NULL, " +
                        "text TEXT, " +
                        "media_type TEXT, " +
                        "media_path TEXT, " +
                        "UNIQUE(account, dialog_id, msg_id)" +
                        ")"
        );
        db.execSQL(
                "CREATE INDEX IF NOT EXISTS idx_krono_deleted_dialog " +
                        "ON " + TABLE_DELETED + " (account, dialog_id, deleted_at DESC)"
        );
        db.execSQL(
                "CREATE INDEX IF NOT EXISTS idx_krono_deleted_recent " +
                        "ON " + TABLE_DELETED + " (account, deleted_at DESC)"
        );
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // Reserved for future schema upgrades.
    }

    private static File getMediaDir() {
        Context ctx = ApplicationLoader.applicationContext;
        if (ctx == null) {
            return null;
        }
        File dir = new File(ctx.getFilesDir(), "krono_antidelete_media");
        if (!dir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        }
        return dir;
    }

    public static void recordDeletedMessage(int account, long dialogId, TLRPC.Message message) {
        if (!KronoConfig.antiDeleteMessages || message == null || dialogId == 0 || message.id <= 0) {
            return;
        }
        if (DialogObject.isEncryptedDialog(dialogId) || KronoConfig.isDialogOrFolderHidden(account, dialogId)) {
            return;
        }
        if (dialogId < 0) {
            TLRPC.Chat chat = MessagesController.getInstance(account).getChat(-dialogId);
            if (chat != null && KronoConfig.antiDeleteExcludeChannels && ChatObject.isChannel(chat) && !chat.megagroup) {
                return;
            }
        }

        final int msgId = message.id;
        final int msgDate = message.date;
        final long senderId = MessageObject.getFromChatId(message);
        final String senderName = resolveSenderName(account, dialogId, senderId);
        final String text = message.message != null ? message.message : "";
        final String mediaType = describeMediaType(message);

        File existingMediaFile = null;
        if (!TextUtils.isEmpty(mediaType)) {
            try {
                File f = FileLoader.getInstance(account).getPathToMessage(message);
                if (f != null && f.exists() && f.isFile() && f.length() > 0 && f.length() <= MAX_PRESERVE_MEDIA_BYTES) {
                    existingMediaFile = f;
                }
            } catch (Throwable ignore) {
            }
        }
        if (TextUtils.isEmpty(text) && TextUtils.isEmpty(mediaType)) {
            return;
        }

        final File sourceMediaFile = existingMediaFile;
        final long deletedAt = System.currentTimeMillis();

        Utilities.globalQueue.postRunnable(() -> {
            KronoAntiDeleteStore store = getInstance();
            if (store == null) {
                return;
            }
            String preservedPath = "";
            if (sourceMediaFile != null && sourceMediaFile.exists()) {
                preservedPath = preserveMediaCopy(account, dialogId, msgId, sourceMediaFile);
            }
            synchronized (store) {
                try {
                    SQLiteDatabase db = store.getWritableDatabase();
                    ContentValues cv = new ContentValues(10);
                    cv.put("account", account);
                    cv.put("dialog_id", dialogId);
                    cv.put("msg_id", msgId);
                    cv.put("sender_id", senderId);
                    cv.put("sender_name", senderName);
                    cv.put("msg_date", msgDate);
                    cv.put("deleted_at", deletedAt);
                    cv.put("text", text);
                    cv.put("media_type", mediaType);
                    cv.put("media_path", preservedPath);
                    db.insertWithOnConflict(TABLE_DELETED, null, cv, SQLiteDatabase.CONFLICT_REPLACE);

                    if (insertCounter.incrementAndGet() % 30 == 0) {
                        pruneOldRowsLocked(db);
                    }
                } catch (Throwable e) {
                    FileLog.e(e);
                }
            }
        });
    }

    private static String preserveMediaCopy(int account, long dialogId, int msgId, File source) {
        File dir = getMediaDir();
        if (dir == null || source == null || !source.exists()) {
            return "";
        }
        String name = source.getName();
        String ext = "";
        int dot = name.lastIndexOf('.');
        if (dot >= 0 && dot < name.length() - 1) {
            String rawExt = name.substring(dot).replaceAll("[^a-zA-Z0-9._-]", "");
            if (rawExt.length() <= 10) {
                ext = rawExt;
            }
        }
        File dest = new File(dir, String.format(Locale.US, "ad_%d_%d_%d%s", account, dialogId, msgId, ext));
        if (dest.exists() && dest.length() == source.length()) {
            return dest.getAbsolutePath();
        }
        try (FileInputStream in = new FileInputStream(source);
             FileOutputStream out = new FileOutputStream(dest)) {
            byte[] buf = new byte[16384];
            int read;
            while ((read = in.read(buf)) > 0) {
                out.write(buf, 0, read);
            }
            out.flush();
            return dest.getAbsolutePath();
        } catch (Throwable e) {
            try {
                //noinspection ResultOfMethodCallIgnored
                dest.delete();
            } catch (Throwable ignore) {
            }
            return "";
        }
    }

    private static void pruneOldRowsLocked(SQLiteDatabase db) {
        Cursor c = null;
        try {
            c = db.rawQuery(
                    "SELECT media_path FROM " + TABLE_DELETED +
                            " WHERE id NOT IN (SELECT id FROM " + TABLE_DELETED + " ORDER BY id DESC LIMIT " + MAX_TOTAL_ROWS + ")" +
                            " AND media_path IS NOT NULL AND media_path != ''",
                    null
            );
            while (c.moveToNext()) {
                deleteFileQuietly(c.getString(0));
            }
            c.close();
            c = null;
            db.delete(
                    TABLE_DELETED,
                    "id NOT IN (SELECT id FROM " + TABLE_DELETED + " ORDER BY id DESC LIMIT " + MAX_TOTAL_ROWS + ")",
                    null
            );
        } catch (Throwable e) {
            FileLog.e(e);
        } finally {
            if (c != null) {
                try {
                    c.close();
                } catch (Throwable ignore) {
                }
            }
        }
    }

    public static ArrayList<DeletedEntry> getDeletedMessages(int account, long dialogId, int limit) {
        ArrayList<DeletedEntry> result = new ArrayList<>();
        KronoAntiDeleteStore store = getInstance();
        if (store == null) {
            return result;
        }
        boolean vaultUnlocked = KronoConfig.isHiddenVaultUnlocked();
        if (dialogId != 0) {
            if ((KronoConfig.isDialogOrFolderHidden(account, dialogId) && !vaultUnlocked)
                    || (KronoConfig.isDialogLocked(account, dialogId) && !KronoConfig.isDialogSessionUnlocked(account, dialogId))) {
                return result;
            }
        }
        int safeLimit = Math.max(1, Math.min(limit, 500));
        int queryLimit = dialogId != 0 ? safeLimit : Math.max(safeLimit, Math.min(safeLimit * 4, 2000));
        synchronized (store) {
            Cursor c = null;
            try {
                SQLiteDatabase db = store.getReadableDatabase();
                if (dialogId != 0) {
                    c = db.rawQuery(
                            "SELECT id, account, dialog_id, msg_id, sender_id, sender_name, msg_date, deleted_at, text, media_type, media_path " +
                                    "FROM " + TABLE_DELETED + " WHERE account=? AND dialog_id=? ORDER BY deleted_at DESC, id DESC LIMIT " + queryLimit,
                            new String[]{String.valueOf(account), String.valueOf(dialogId)}
                    );
                } else {
                    c = db.rawQuery(
                            "SELECT id, account, dialog_id, msg_id, sender_id, sender_name, msg_date, deleted_at, text, media_type, media_path " +
                                    "FROM " + TABLE_DELETED + " WHERE account=? ORDER BY deleted_at DESC, id DESC LIMIT " + queryLimit,
                            new String[]{String.valueOf(account)}
                    );
                }
                while (c.moveToNext() && result.size() < safeLimit) {
                    long did = c.getLong(2);
                    if (!vaultUnlocked && KronoConfig.isDialogOrFolderHidden(account, did)) {
                        continue;
                    }
                    if (KronoConfig.isDialogLocked(account, did) && !KronoConfig.isDialogSessionUnlocked(account, did)) {
                        continue;
                    }
                    result.add(new DeletedEntry(
                            c.getLong(0),
                            c.getInt(1),
                            did,
                            c.getInt(3),
                            c.getLong(4),
                            c.getString(5),
                            c.getInt(6),
                            c.getLong(7),
                            c.getString(8),
                            c.getString(9),
                            c.getString(10)
                    ));
                }
            } catch (Throwable e) {
                FileLog.e(e);
            } finally {
                if (c != null) {
                    try {
                        c.close();
                    } catch (Throwable ignore) {
                    }
                }
            }
        }
        return result;
    }

    public static int getCount(int account, long dialogId) {
        KronoAntiDeleteStore store = getInstance();
        if (store == null) {
            return 0;
        }
        boolean vaultUnlocked = KronoConfig.isHiddenVaultUnlocked();
        if (dialogId != 0) {
            if ((!vaultUnlocked && KronoConfig.isDialogOrFolderHidden(account, dialogId))
                    || (KronoConfig.isDialogLocked(account, dialogId) && !KronoConfig.isDialogSessionUnlocked(account, dialogId))) {
                return 0;
            }
        }
        synchronized (store) {
            Cursor c = null;
            try {
                SQLiteDatabase db = store.getReadableDatabase();
                if (dialogId != 0) {
                    c = db.rawQuery(
                            "SELECT COUNT(*) FROM " + TABLE_DELETED + " WHERE account=? AND dialog_id=?",
                            new String[]{String.valueOf(account), String.valueOf(dialogId)}
                    );
                    if (c.moveToFirst()) {
                        return c.getInt(0);
                    }
                } else {
                    c = db.rawQuery(
                            "SELECT dialog_id, COUNT(*) FROM " + TABLE_DELETED + " WHERE account=? GROUP BY dialog_id",
                            new String[]{String.valueOf(account)}
                    );
                    int total = 0;
                    while (c.moveToNext()) {
                        long did = c.getLong(0);
                        if (!vaultUnlocked && KronoConfig.isDialogOrFolderHidden(account, did)) {
                            continue;
                        }
                        if (KronoConfig.isDialogLocked(account, did) && !KronoConfig.isDialogSessionUnlocked(account, did)) {
                            continue;
                        }
                        total += c.getInt(1);
                    }
                    return total;
                }
            } catch (Throwable e) {
                FileLog.e(e);
            } finally {
                if (c != null) {
                    try {
                        c.close();
                    } catch (Throwable ignore) {
                    }
                }
            }
        }
        return 0;
    }

    public static void deleteEntry(long rowId) {
        Utilities.globalQueue.postRunnable(() -> {
            KronoAntiDeleteStore store = getInstance();
            if (store == null) {
                return;
            }
            synchronized (store) {
                Cursor c = null;
                try {
                    SQLiteDatabase db = store.getWritableDatabase();
                    c = db.rawQuery("SELECT media_path FROM " + TABLE_DELETED + " WHERE id=?", new String[]{String.valueOf(rowId)});
                    if (c.moveToFirst()) {
                        deleteFileQuietly(c.getString(0));
                    }
                    c.close();
                    c = null;
                    db.delete(TABLE_DELETED, "id=?", new String[]{String.valueOf(rowId)});
                } catch (Throwable e) {
                    FileLog.e(e);
                } finally {
                    if (c != null) {
                        try {
                            c.close();
                        } catch (Throwable ignore) {
                        }
                    }
                }
            }
        });
    }

    public static void clearForDialog(int account, long dialogId, Runnable onDone) {
        Utilities.globalQueue.postRunnable(() -> {
            KronoAntiDeleteStore store = getInstance();
            if (store != null) {
                synchronized (store) {
                    Cursor c = null;
                    try {
                        SQLiteDatabase db = store.getWritableDatabase();
                        if (dialogId != 0) {
                            c = db.rawQuery(
                                    "SELECT media_path FROM " + TABLE_DELETED + " WHERE account=? AND dialog_id=? AND media_path IS NOT NULL AND media_path != ''",
                                    new String[]{String.valueOf(account), String.valueOf(dialogId)}
                            );
                            while (c.moveToNext()) {
                                deleteFileQuietly(c.getString(0));
                            }
                            c.close();
                            c = null;
                            db.delete(TABLE_DELETED, "account=? AND dialog_id=?", new String[]{String.valueOf(account), String.valueOf(dialogId)});
                        } else {
                            c = db.rawQuery(
                                    "SELECT media_path FROM " + TABLE_DELETED + " WHERE account=? AND media_path IS NOT NULL AND media_path != ''",
                                    new String[]{String.valueOf(account)}
                            );
                            while (c.moveToNext()) {
                                deleteFileQuietly(c.getString(0));
                            }
                            c.close();
                            c = null;
                            db.delete(TABLE_DELETED, "account=?", new String[]{String.valueOf(account)});
                        }
                    } catch (Throwable e) {
                        FileLog.e(e);
                    } finally {
                        if (c != null) {
                            try {
                                c.close();
                            } catch (Throwable ignore) {
                            }
                        }
                    }
                }
            }
            if (onDone != null) {
                AndroidUtilities.runOnUIThread(onDone);
            }
        });
    }

    public static void clearAllEntries() {
        Utilities.globalQueue.postRunnable(() -> {
            KronoAntiDeleteStore store = getInstance();
            if (store != null) {
                synchronized (store) {
                    try {
                        store.getWritableDatabase().delete(TABLE_DELETED, null, null);
                    } catch (Throwable e) {
                        FileLog.e(e);
                    }
                }
            }
            File dir = getMediaDir();
            if (dir != null && dir.exists()) {
                File[] files = dir.listFiles();
                if (files != null) {
                    for (File f : files) {
                        try {
                            //noinspection ResultOfMethodCallIgnored
                            f.delete();
                        } catch (Throwable ignore) {
                        }
                    }
                }
            }
        });
    }

    private static void deleteFileQuietly(String path) {
        if (TextUtils.isEmpty(path)) {
            return;
        }
        try {
            File f = new File(path);
            if (f.exists()) {
                //noinspection ResultOfMethodCallIgnored
                f.delete();
            }
        } catch (Throwable ignore) {
        }
    }

    public static String resolveDialogTitle(int account, long dialogId) {
        try {
            MessagesController mc = MessagesController.getInstance(account);
            if (DialogObject.isUserDialog(dialogId)) {
                TLRPC.User u = mc.getUser(dialogId);
                if (u != null) {
                    return UserObject.getUserName(u);
                }
            } else if (DialogObject.isChatDialog(dialogId)) {
                TLRPC.Chat c = mc.getChat(-dialogId);
                if (c != null && !TextUtils.isEmpty(c.title)) {
                    return c.title;
                }
            }
        } catch (Throwable ignore) {
        }
        return "Chat " + dialogId;
    }

    private static String resolveSenderName(int account, long dialogId, long senderId) {
        try {
            MessagesController mc = MessagesController.getInstance(account);
            long idToUse = senderId != 0 ? senderId : dialogId;
            if (DialogObject.isUserDialog(idToUse)) {
                TLRPC.User u = mc.getUser(idToUse);
                if (u != null) {
                    return UserObject.getUserName(u);
                }
            } else if (DialogObject.isChatDialog(idToUse)) {
                TLRPC.Chat c = mc.getChat(-idToUse);
                if (c != null && !TextUtils.isEmpty(c.title)) {
                    return c.title;
                }
            }
        } catch (Throwable ignore) {
        }
        return "";
    }

    private static String describeMediaType(TLRPC.Message message) {
        if (message == null || message.media == null || message.media instanceof TLRPC.TL_messageMediaEmpty) {
            return "";
        }
        if (message.media instanceof TLRPC.TL_messageMediaPhoto) {
            return "Photo";
        }
        if (message.media instanceof TLRPC.TL_messageMediaDocument) {
            TLRPC.Document doc = message.media.document;
            if (doc != null) {
                if (MessageObject.isVoiceDocument(doc)) return "Voice";
                if (MessageObject.isRoundVideoDocument(doc)) return "RoundVideo";
                if (MessageObject.isVideoDocument(doc)) return "Video";
                if (MessageObject.isStickerDocument(doc)) return "Sticker";
                if (MessageObject.isGifDocument(doc)) return "GIF";
                if (MessageObject.isMusicDocument(doc)) return "Audio";
                String fileName = FileLoader.getDocumentFileName(doc);
                return !TextUtils.isEmpty(fileName) ? "File: " + fileName : "Document";
            }
            return "Document";
        }
        if (message.media instanceof TLRPC.TL_messageMediaGeo || message.media instanceof TLRPC.TL_messageMediaGeoLive || message.media instanceof TLRPC.TL_messageMediaVenue) {
            return "Location";
        }
        if (message.media instanceof TLRPC.TL_messageMediaContact) {
            return "Contact";
        }
        if (message.media instanceof TLRPC.TL_messageMediaPoll) {
            return "Poll";
        }
        return "Media";
    }

    public static String getLocalizedMediaLabel(String rawMediaType) {
        if (TextUtils.isEmpty(rawMediaType)) {
            return "";
        }
        switch (rawMediaType) {
            case "Photo":
                return LocaleController.getString(R.string.KronoMediaPhoto);
            case "Voice":
                return LocaleController.getString(R.string.KronoMediaVoice);
            case "RoundVideo":
                return LocaleController.getString(R.string.KronoMediaVideoNote);
            case "Video":
                return LocaleController.getString(R.string.KronoMediaVideo);
            case "Sticker":
                return LocaleController.getString(R.string.KronoMediaSticker);
            case "GIF":
                return LocaleController.getString(R.string.KronoMediaGif);
            case "Audio":
                return LocaleController.getString(R.string.KronoMediaAudio);
            case "Document":
                return LocaleController.getString(R.string.KronoMediaDocument);
            case "Location":
                return LocaleController.getString(R.string.KronoMediaLocation);
            case "Contact":
                return LocaleController.getString(R.string.KronoMediaContact);
            case "Poll":
                return LocaleController.getString(R.string.KronoMediaPoll);
            case "Media":
                return LocaleController.getString(R.string.KronoMediaGeneric);
            default:
                if (rawMediaType.startsWith("File: ")) {
                    return LocaleController.formatString(R.string.KronoMediaFileNamed, rawMediaType.substring(6));
                }
                return rawMediaType;
        }
    }
}
