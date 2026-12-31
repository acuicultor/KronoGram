package org.telegram.messenger;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.StrikethroughSpan;
import android.text.style.StyleSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Isolated SQLite store for KronoGram message edit history.
 * Uses its own database file (krono_edit_history.db) completely decoupled from Telegram's cache4.db
 * so clearing Telegram cache never wipes saved edit history and Telegram storage cannot be corrupted.
 */
public final class KronoEditHistoryStore extends SQLiteOpenHelper {

    private static final String DB_NAME = "krono_edit_history.db";
    private static final int DB_VERSION = 1;
    private static final String TABLE_EDITS = "edit_history";
    private static final int MAX_VERSIONS_PER_MESSAGE = 20;
    private static final int MAX_TOTAL_ROWS = 5000;
    private static final int MAX_CLIPBOARD_CHARS = 250000;

    private static volatile KronoEditHistoryStore instance;
    private static final Set<String> knownKeysWithHistory = ConcurrentHashMap.newKeySet();
    private static volatile boolean cacheWarmed = false;
    private static final java.util.concurrent.atomic.AtomicInteger editInsertCounter = new java.util.concurrent.atomic.AtomicInteger(0);

    public static final class EditEntry {
        public final int editDate;
        public final long savedAt;
        public final String text;

        public EditEntry(int editDate, long savedAt, String text) {
            this.editDate = editDate;
            this.savedAt = savedAt;
            this.text = text;
        }
    }

    private KronoEditHistoryStore(Context context) {
        super(context.getApplicationContext(), DB_NAME, null, DB_VERSION);
    }

    public static KronoEditHistoryStore getInstance() {
        KronoEditHistoryStore local = instance;
        if (local == null) {
            synchronized (KronoEditHistoryStore.class) {
                local = instance;
                if (local == null) {
                    Context ctx = ApplicationLoader.applicationContext;
                    if (ctx == null) {
                        return null;
                    }
                    local = new KronoEditHistoryStore(ctx);
                    instance = local;
                }
            }
        }
        return local;
    }

    private static String makeKey(int account, long dialogId, int msgId) {
        return account + ":" + dialogId + ":" + msgId;
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL(
                "CREATE TABLE IF NOT EXISTS " + TABLE_EDITS + " (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        "account INTEGER NOT NULL, " +
                        "dialog_id INTEGER NOT NULL, " +
                        "msg_id INTEGER NOT NULL, " +
                        "edit_date INTEGER NOT NULL, " +
                        "text TEXT NOT NULL, " +
                        "saved_at INTEGER NOT NULL" +
                        ")"
        );
        db.execSQL(
                "CREATE INDEX IF NOT EXISTS idx_krono_edits_lookup " +
                        "ON " + TABLE_EDITS + " (account, dialog_id, msg_id, id DESC)"
        );
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // Reserved for future schema upgrades without data loss.
    }

    public static void warmCacheAsync() {
        if (cacheWarmed) {
            return;
        }
        Utilities.globalQueue.postRunnable(() -> {
            if (cacheWarmed) {
                return;
            }
            KronoEditHistoryStore store = getInstance();
            if (store == null) {
                return;
            }
            synchronized (store) {
                if (cacheWarmed) {
                    return;
                }
                Cursor cursor = null;
                try {
                    SQLiteDatabase db = store.getReadableDatabase();
                    cursor = db.rawQuery(
                            "SELECT DISTINCT account, dialog_id, msg_id FROM " + TABLE_EDITS,
                            null
                    );
                    while (cursor.moveToNext()) {
                        knownKeysWithHistory.add(makeKey(cursor.getInt(0), cursor.getLong(1), cursor.getInt(2)));
                    }
                    cacheWarmed = true;
                } catch (Throwable e) {
                    FileLog.e(e);
                } finally {
                    if (cursor != null) {
                        try {
                            cursor.close();
                        } catch (Throwable ignore) {
                        }
                    }
                }
            }
        });
    }

    public static void recordPreviousVersion(int account, long dialogId, int msgId, int prevDate, String prevText, String newText) {
        if (!KronoConfig.saveEditHistory || dialogId == 0 || msgId <= 0) {
            return;
        }
        if (DialogObject.isEncryptedDialog(dialogId)
                || KronoConfig.isDialogOrFolderHidden(account, dialogId)
                || KronoConfig.isDialogLocked(account, dialogId)) {
            return;
        }
        if (TextUtils.isEmpty(prevText) || TextUtils.equals(prevText, newText)) {
            return;
        }
        final String textToStore = prevText;
        final long nowMs = System.currentTimeMillis();
        Utilities.globalQueue.postRunnable(() -> {
            KronoEditHistoryStore store = getInstance();
            if (store == null) {
                return;
            }
            synchronized (store) {
                Cursor c = null;
                try {
                    SQLiteDatabase db = store.getWritableDatabase();
                    c = db.rawQuery(
                            "SELECT text FROM " + TABLE_EDITS +
                                    " WHERE account=? AND dialog_id=? AND msg_id=? ORDER BY id DESC LIMIT 1",
                            new String[]{String.valueOf(account), String.valueOf(dialogId), String.valueOf(msgId)}
                    );
                    if (c.moveToFirst() && TextUtils.equals(c.getString(0), textToStore)) {
                        return;
                    }
                    c.close();
                    c = null;

                    ContentValues cv = new ContentValues(6);
                    cv.put("account", account);
                    cv.put("dialog_id", dialogId);
                    cv.put("msg_id", msgId);
                    cv.put("edit_date", prevDate);
                    cv.put("text", textToStore);
                    cv.put("saved_at", nowMs);
                    db.insert(TABLE_EDITS, null, cv);

                    knownKeysWithHistory.add(makeKey(account, dialogId, msgId));

                    // Enforce per-message version cap
                    db.execSQL(
                            "DELETE FROM " + TABLE_EDITS +
                                    " WHERE account=? AND dialog_id=? AND msg_id=? AND id NOT IN (" +
                                    "SELECT id FROM " + TABLE_EDITS +
                                    " WHERE account=? AND dialog_id=? AND msg_id=? ORDER BY id DESC LIMIT " + MAX_VERSIONS_PER_MESSAGE + ")",
                            new Object[]{account, dialogId, msgId, account, dialogId, msgId}
                    );

                    // Enforce global row cap periodically (every 25 inserts) to prevent full-table scans on every edit
                    if (editInsertCounter.incrementAndGet() % 25 == 0) {
                        int pruned = db.delete(
                                TABLE_EDITS,
                                "id NOT IN (SELECT id FROM " + TABLE_EDITS + " ORDER BY id DESC LIMIT " + MAX_TOTAL_ROWS + ")",
                                null
                        );
                        if (pruned > 0) {
                            java.util.HashSet<String> freshKeys = new java.util.HashSet<>();
                            try (Cursor kc = db.rawQuery("SELECT DISTINCT account, dialog_id, msg_id FROM " + TABLE_EDITS, null)) {
                                while (kc != null && kc.moveToNext()) {
                                    freshKeys.add(makeKey(kc.getInt(0), kc.getLong(1), kc.getInt(2)));
                                }
                            }
                            knownKeysWithHistory.retainAll(freshKeys);
                            knownKeysWithHistory.addAll(freshKeys);
                        }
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
        });
    }

    public static boolean hasHistory(int account, long dialogId, int msgId) {
        if (dialogId == 0 || msgId <= 0) {
            return false;
        }
        if (KronoConfig.isDialogOrFolderHidden(account, dialogId) && !KronoConfig.isHiddenVaultUnlocked()) {
            return false;
        }
        if (KronoConfig.isDialogLocked(account, dialogId) && !KronoConfig.isDialogSessionUnlocked(account, dialogId)) {
            return false;
        }
        String key = makeKey(account, dialogId, msgId);
        if (knownKeysWithHistory.contains(key)) {
            return true;
        }
        if (!cacheWarmed) {
            warmCacheAsync();
        }
        return false;
    }

    public static ArrayList<EditEntry> getHistory(int account, long dialogId, int msgId) {
        ArrayList<EditEntry> result = new ArrayList<>();
        KronoEditHistoryStore store = getInstance();
        if (store == null || dialogId == 0 || msgId <= 0) {
            return result;
        }
        if (KronoConfig.isDialogOrFolderHidden(account, dialogId) && !KronoConfig.isHiddenVaultUnlocked()) {
            return result;
        }
        if (KronoConfig.isDialogLocked(account, dialogId) && !KronoConfig.isDialogSessionUnlocked(account, dialogId)) {
            return result;
        }
        synchronized (store) {
            Cursor c = null;
            try {
                SQLiteDatabase db = store.getReadableDatabase();
                c = db.rawQuery(
                        "SELECT edit_date, saved_at, text FROM " + TABLE_EDITS +
                                " WHERE account=? AND dialog_id=? AND msg_id=? ORDER BY id DESC",
                        new String[]{String.valueOf(account), String.valueOf(dialogId), String.valueOf(msgId)}
                );
                while (c.moveToNext()) {
                    result.add(new EditEntry(c.getInt(0), c.getLong(1), c.getString(2)));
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

    public static void deleteDialogHistory(int account, long dialogId) {
        if (dialogId == 0) {
            return;
        }
        final String prefix = account + ":" + dialogId + ":";
        for (String key : knownKeysWithHistory) {
            if (key != null && key.startsWith(prefix)) {
                knownKeysWithHistory.remove(key);
            }
        }
        Utilities.globalQueue.postRunnable(() -> {
            KronoEditHistoryStore store = getInstance();
            if (store == null) {
                return;
            }
            synchronized (store) {
                try {
                    store.getWritableDatabase().delete(
                            TABLE_EDITS,
                            "account=? AND dialog_id=?",
                            new String[]{String.valueOf(account), String.valueOf(dialogId)}
                    );
                } catch (Throwable e) {
                    FileLog.e(e);
                }
            }
        });
    }

    public static void clearAllHistory() {
        knownKeysWithHistory.clear();
        Utilities.globalQueue.postRunnable(KronoEditHistoryStore::clearAllHistorySync);
    }

    public static void clearAllHistorySync() {
        knownKeysWithHistory.clear();
        KronoEditHistoryStore store = getInstance();
        if (store == null) {
            return;
        }
        synchronized (store) {
            try {
                SQLiteDatabase db = store.getWritableDatabase();
                db.delete(TABLE_EDITS, null, null);
                db.execSQL("VACUUM");
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }
    }

    public static void deleteHiddenChatsHistoryForAccount(int account) {
        final String accPrefix = account + ":";
        final java.util.HashSet<Long> hiddenDids = new java.util.HashSet<>();
        for (String key : knownKeysWithHistory) {
            if (key == null || !key.startsWith(accPrefix)) {
                continue;
            }
            int secondColon = key.indexOf(':', accPrefix.length());
            if (secondColon <= accPrefix.length()) {
                continue;
            }
            try {
                long did = Long.parseLong(key.substring(accPrefix.length(), secondColon));
                if (KronoConfig.isDialogOrFolderHidden(account, did)) {
                    hiddenDids.add(did);
                    knownKeysWithHistory.remove(key);
                }
            } catch (Exception ignore) {
            }
        }
        Utilities.globalQueue.postRunnable(() -> {
            KronoEditHistoryStore store = getInstance();
            if (store == null) {
                return;
            }
            synchronized (store) {
                Cursor c = null;
                try {
                    SQLiteDatabase db = store.getWritableDatabase();
                    c = db.rawQuery(
                            "SELECT DISTINCT dialog_id FROM " + TABLE_EDITS + " WHERE account=?",
                            new String[]{String.valueOf(account)}
                    );
                    while (c.moveToNext()) {
                        long did = c.getLong(0);
                        if (did != 0 && KronoConfig.isDialogOrFolderHidden(account, did)) {
                            hiddenDids.add(did);
                        }
                    }
                    c.close();
                    c = null;
                    for (Long did : hiddenDids) {
                        if (did == null || did == 0) continue;
                        db.delete(TABLE_EDITS, "account=? AND dialog_id=?",
                                new String[]{String.valueOf(account), String.valueOf(did)});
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
        });
    }

    public static void showEditHistoryDialog(BaseFragment fragment, int account, MessageObject messageObject) {
        if (fragment == null || fragment.getParentActivity() == null || messageObject == null || messageObject.messageOwner == null) {
            return;
        }
        final long dialogId = messageObject.getDialogId();
        if (KronoConfig.isDialogOrFolderHidden(account, dialogId) && !KronoConfig.isHiddenVaultUnlocked()) {
            return;
        }
        if (KronoConfig.isDialogLocked(account, dialogId) && !KronoConfig.isDialogSessionUnlocked(account, dialogId)) {
            return;
        }
        final int msgId = messageObject.getId();
        final String currentText = messageObject.messageOwner.message != null ? messageObject.messageOwner.message : "";
        final int currentEditDate = messageObject.messageOwner.edit_date > 0 ? messageObject.messageOwner.edit_date : messageObject.messageOwner.date;

        Utilities.globalQueue.postRunnable(() -> {
            final ArrayList<EditEntry> entries = getHistory(account, dialogId, msgId);
            final CharSequence currentDiff = (!TextUtils.isEmpty(currentText) && !entries.isEmpty())
                    ? buildVisualDiff(entries.get(0).text, currentText)
                    : currentText;
            final ArrayList<CharSequence> entryDiffs = new ArrayList<>(entries.size());
            for (int i = 0; i < entries.size(); i++) {
                EditEntry entry = entries.get(i);
                if (i + 1 < entries.size()) {
                    entryDiffs.add(buildVisualDiff(entries.get(i + 1).text, entry.text));
                } else {
                    entryDiffs.add(entry.text);
                }
            }
            AndroidUtilities.runOnUIThread(() -> {
                if (fragment.getParentActivity() == null || fragment.getFragmentView() == null) {
                    return;
                }
                if (entries.isEmpty()) {
                    if (BulletinFactory.canShowBulletin(fragment)) {
                        BulletinFactory.of(fragment).createSimpleBulletin(R.raw.info, LocaleController.getString(R.string.KronoEditHistoryEmpty)).show();
                    }
                    return;
                }
                Theme.ResourcesProvider rp = fragment.getResourceProvider();
                Context context = fragment.getParentActivity();
                Locale appLoc = LocaleController.getInstance().getCurrentLocale();
                SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", appLoc != null ? appLoc : Locale.getDefault());

                LinearLayout container = new LinearLayout(context);
                container.setOrientation(LinearLayout.VERTICAL);
                container.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(8), AndroidUtilities.dp(20), AndroidUtilities.dp(8));

                StringBuilder copyAllBuilder = new StringBuilder();
                boolean copyTruncated = false;
                if (!TextUtils.isEmpty(currentText)) {
                    String header = LocaleController.getString(R.string.KronoEditHistoryCurrent) + " · " + fmt.format(new Date(currentEditDate * 1000L));
                    copyTruncated = appendBoundedForClipboard(copyAllBuilder, header, currentText);
                }
                int copyVersionNum = entries.size();
                for (EditEntry entry : entries) {
                    long tsMs = entry.editDate > 0 ? (entry.editDate * 1000L) : entry.savedAt;
                    String header = "#" + copyVersionNum + " · " + fmt.format(new Date(tsMs));
                    if (!copyTruncated) {
                        copyTruncated = appendBoundedForClipboard(copyAllBuilder, header, entry.text);
                    }
                    copyVersionNum--;
                }

                final boolean[] diffEnabled = new boolean[]{true};
                final Runnable[] renderVersions = new Runnable[1];
                renderVersions[0] = () -> {
                    container.removeAllViews();

                    LinearLayout modeBar = new LinearLayout(context);
                    modeBar.setOrientation(LinearLayout.HORIZONTAL);
                    modeBar.setGravity(Gravity.CENTER_VERTICAL);
                    TextView modeHint = new TextView(context);
                    modeHint.setText(LocaleController.getString(diffEnabled[0] ? R.string.KronoEditDiffModeVisual : R.string.KronoEditDiffModePlain));
                    modeHint.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
                    modeHint.setTextColor(Theme.getColor(Theme.key_dialogTextGray3, rp));
                    modeBar.addView(modeHint, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 8, 0));

                    TextView toggleBtn = new TextView(context);
                    toggleBtn.setText(LocaleController.getString(diffEnabled[0] ? R.string.KronoEditDiffShowPlain : R.string.KronoEditDiffShowVisual));
                    toggleBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
                    toggleBtn.setTypeface(AndroidUtilities.bold());
                    toggleBtn.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText, rp));
                    toggleBtn.setPadding(AndroidUtilities.dp(10), AndroidUtilities.dp(5), AndroidUtilities.dp(10), AndroidUtilities.dp(5));
                    toggleBtn.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(8), Theme.getColor(Theme.key_windowBackgroundGray, rp)));
                    toggleBtn.setOnClickListener(v -> {
                        diffEnabled[0] = !diffEnabled[0];
                        renderVersions[0].run();
                    });
                    modeBar.addView(toggleBtn, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
                    container.addView(modeBar, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));

                    if (!TextUtils.isEmpty(currentText)) {
                        String header = LocaleController.getString(R.string.KronoEditHistoryCurrent) + " · " + fmt.format(new Date(currentEditDate * 1000L));
                        CharSequence rendered = diffEnabled[0] ? currentDiff : currentText;
                        addVersionBlock(container, context, rp, header, rendered, currentText, fragment);
                    }

                    int versionNum = entries.size();
                    for (int i = 0; i < entries.size(); i++) {
                        EditEntry entry = entries.get(i);
                        long tsMs = entry.editDate > 0 ? (entry.editDate * 1000L) : entry.savedAt;
                        String header = "#" + versionNum + " · " + fmt.format(new Date(tsMs));
                        CharSequence rendered = diffEnabled[0] ? entryDiffs.get(i) : entry.text;
                        addVersionBlock(container, context, rp, header, rendered, entry.text, fragment);
                        versionNum--;
                    }
                };
                renderVersions[0].run();

                AlertDialog.Builder builder = new AlertDialog.Builder(context, rp);
                builder.setTitle(LocaleController.getString(R.string.KronoEditHistoryTitle));
                builder.setView(container);
                builder.setNeutralButton(LocaleController.getString(R.string.Copy), (d, w) -> {
                    AndroidUtilities.addToClipboard(copyAllBuilder.toString().trim());
                    if (fragment.getParentActivity() != null && fragment.getFragmentView() != null && BulletinFactory.canShowBulletin(fragment)) {
                        BulletinFactory.of(fragment).createCopyBulletin(LocaleController.getString(R.string.TextCopied)).show();
                    }
                });
                builder.setPositiveButton(LocaleController.getString(R.string.Close), null);
                fragment.showDialog(builder.create());
            });
        });
    }

    private static boolean appendBoundedForClipboard(StringBuilder builder, String header, String body) {
        if (builder.length() >= MAX_CLIPBOARD_CHARS) {
            return true;
        }
        String chunk = header + "\n" + (body != null ? body : "") + "\n\n";
        int remaining = MAX_CLIPBOARD_CHARS - builder.length();
        if (chunk.length() <= remaining) {
            builder.append(chunk);
            return false;
        }
        if (remaining > 3) {
            builder.append(chunk, 0, remaining - 3).append("...");
        }
        return true;
    }

    private static ArrayList<String> tokenizeForDiff(String text) {
        ArrayList<String> tokens = new ArrayList<>();
        if (TextUtils.isEmpty(text)) {
            return tokens;
        }
        int len = text.length();
        int i = 0;
        while (i < len) {
            boolean isWs = Character.isWhitespace(text.charAt(i));
            int start = i;
            i++;
            while (i < len && Character.isWhitespace(text.charAt(i)) == isWs) {
                i++;
            }
            tokens.add(text.substring(start, i));
        }
        return tokens;
    }

    public static CharSequence buildVisualDiff(String oldText, String newText) {
        String a = oldText != null ? oldText : "";
        String b = newText != null ? newText : "";
        if (TextUtils.equals(a, b)) {
            return b;
        }
        ArrayList<String> oldTokens = tokenizeForDiff(a);
        ArrayList<String> newTokens = tokenizeForDiff(b);
        int m = oldTokens.size();
        int n = newTokens.size();

        SpannableStringBuilder ssb = new SpannableStringBuilder();
        final int addBg = 0x332ECC71;
        final int addFg = 0xFF1E9E53;
        final int delBg = 0x33E74C3C;
        final int delFg = 0xFFC0392B;

        // Fast fallback for very large texts to bound DP table size
        if (m > 280 || n > 280) {
            int prefix = 0;
            while (prefix < m && prefix < n && oldTokens.get(prefix).equals(newTokens.get(prefix))) {
                prefix++;
            }
            int suffix = 0;
            while (suffix < (m - prefix) && suffix < (n - prefix)
                    && oldTokens.get(m - 1 - suffix).equals(newTokens.get(n - 1 - suffix))) {
                suffix++;
            }
            for (int i = 0; i < prefix; i++) {
                ssb.append(newTokens.get(i));
            }
            if (m - suffix > prefix) {
                int start = ssb.length();
                for (int i = prefix; i < m - suffix; i++) {
                    ssb.append(oldTokens.get(i));
                }
                int end = ssb.length();
                ssb.setSpan(new BackgroundColorSpan(delBg), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                ssb.setSpan(new ForegroundColorSpan(delFg), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                ssb.setSpan(new StrikethroughSpan(), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            if (n - suffix > prefix) {
                int start = ssb.length();
                for (int i = prefix; i < n - suffix; i++) {
                    ssb.append(newTokens.get(i));
                }
                int end = ssb.length();
                ssb.setSpan(new BackgroundColorSpan(addBg), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                ssb.setSpan(new ForegroundColorSpan(addFg), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                ssb.setSpan(new StyleSpan(Typeface.BOLD), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            for (int i = n - suffix; i < n; i++) {
                ssb.append(newTokens.get(i));
            }
            return ssb;
        }

        int[][] dp = new int[m + 1][n + 1];
        for (int i = m - 1; i >= 0; i--) {
            String ot = oldTokens.get(i);
            for (int j = n - 1; j >= 0; j--) {
                if (ot.equals(newTokens.get(j))) {
                    dp[i][j] = dp[i + 1][j + 1] + 1;
                } else {
                    dp[i][j] = Math.max(dp[i + 1][j], dp[i][j + 1]);
                }
            }
        }

        int i = 0;
        int j = 0;
        while (i < m && j < n) {
            if (oldTokens.get(i).equals(newTokens.get(j))) {
                ssb.append(newTokens.get(j));
                i++;
                j++;
            } else if (dp[i + 1][j] >= dp[i][j + 1]) {
                String removed = oldTokens.get(i++);
                int start = ssb.length();
                ssb.append(removed);
                if (!removed.trim().isEmpty()) {
                    int end = ssb.length();
                    ssb.setSpan(new BackgroundColorSpan(delBg), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    ssb.setSpan(new ForegroundColorSpan(delFg), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    ssb.setSpan(new StrikethroughSpan(), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
            } else {
                String added = newTokens.get(j++);
                int start = ssb.length();
                ssb.append(added);
                if (!added.trim().isEmpty()) {
                    int end = ssb.length();
                    ssb.setSpan(new BackgroundColorSpan(addBg), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    ssb.setSpan(new ForegroundColorSpan(addFg), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    ssb.setSpan(new StyleSpan(Typeface.BOLD), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
            }
        }
        while (i < m) {
            String removed = oldTokens.get(i++);
            int start = ssb.length();
            ssb.append(removed);
            if (!removed.trim().isEmpty()) {
                int end = ssb.length();
                ssb.setSpan(new BackgroundColorSpan(delBg), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                ssb.setSpan(new ForegroundColorSpan(delFg), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                ssb.setSpan(new StrikethroughSpan(), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        while (j < n) {
            String added = newTokens.get(j++);
            int start = ssb.length();
            ssb.append(added);
            if (!added.trim().isEmpty()) {
                int end = ssb.length();
                ssb.setSpan(new BackgroundColorSpan(addBg), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                ssb.setSpan(new ForegroundColorSpan(addFg), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                ssb.setSpan(new StyleSpan(Typeface.BOLD), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        return ssb;
    }

    private static void addVersionBlock(LinearLayout container, Context context, Theme.ResourcesProvider rp, String header, CharSequence renderedBody, String plainCopyText, BaseFragment fragment) {
        LinearLayout block = new LinearLayout(context);
        block.setOrientation(LinearLayout.VERTICAL);
        block.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(10), AndroidUtilities.dp(12), AndroidUtilities.dp(10));
        block.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(10), Theme.getColor(Theme.key_windowBackgroundGray, rp)));

        LinearLayout headerRow = new LinearLayout(context);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView headerView = new TextView(context);
        headerView.setText(header);
        headerView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        headerView.setTypeface(AndroidUtilities.bold());
        headerView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText, rp));
        headerView.setGravity(Gravity.START);
        headerRow.addView(headerView, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 8, 0));

        TextView copyBtn = new TextView(context);
        copyBtn.setText(LocaleController.getString(R.string.Copy));
        copyBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        copyBtn.setTypeface(AndroidUtilities.bold());
        copyBtn.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText, rp));
        copyBtn.setPadding(AndroidUtilities.dp(8), AndroidUtilities.dp(4), AndroidUtilities.dp(8), AndroidUtilities.dp(4));
        copyBtn.setBackground(Theme.createSelectorDrawable(Theme.getColor(Theme.key_listSelector, rp), Theme.RIPPLE_MASK_ROUNDRECT_6DP));
        copyBtn.setOnClickListener(v -> {
            AndroidUtilities.addToClipboard(plainCopyText);
            if (fragment.getParentActivity() != null && fragment.getFragmentView() != null && BulletinFactory.canShowBulletin(fragment)) {
                BulletinFactory.of(fragment).createCopyBulletin(LocaleController.getString(R.string.TextCopied)).show();
            }
        });
        headerRow.addView(copyBtn, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
        block.addView(headerRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 4));

        TextView bodyView = new TextView(context);
        bodyView.setText(renderedBody);
        bodyView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        bodyView.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, rp));
        bodyView.setTextIsSelectable(true);
        bodyView.setGravity(Gravity.START);
        block.addView(bodyView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        container.addView(block, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));
    }
}
