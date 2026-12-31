package org.telegram.messenger;

import org.telegram.tlgen.*;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.text.TextUtils;
import android.util.JsonWriter;

import androidx.core.content.FileProvider;
import org.telegram.SQLite.SQLiteCursor;
import org.telegram.SQLite.SQLiteDatabase;
import org.telegram.tgnet.NativeByteBuffer;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.BulletinFactory;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.Locale;

/**
 * Local Chat History Exporter supporting HTML, Markdown, JSON, and Plain Text.
 * Queries locally cached messages directly from MessagesStorage without sending data to any external server.
 */
public final class KronoChatExporter {

    public static final int FORMAT_HTML = 0;
    public static final int FORMAT_MARKDOWN = 1;
    public static final int FORMAT_JSON = 2;
    public static final int FORMAT_TXT = 3;

    private static final int MAX_EXPORT_MESSAGES = 5000;

    private static final class ExportMessage {
        final int id;
        final int date;
        final long senderId;
        final String senderName;
        final boolean out;
        final boolean deleted;
        final String text;
        final String mediaLabel;

        ExportMessage(int id, int date, long senderId, String senderName, boolean out, boolean deleted, String text, String mediaLabel) {
            this.id = id;
            this.date = date;
            this.senderId = senderId;
            this.senderName = senderName;
            this.out = out;
            this.deleted = deleted;
            this.text = text;
            this.mediaLabel = mediaLabel;
        }
    }

    private KronoChatExporter() {
    }

    public static void showExportDialog(BaseFragment fragment, int account, long dialogId, String chatTitle) {
        if (fragment == null || fragment.getParentActivity() == null || dialogId == 0) {
            return;
        }
        if (DialogObject.isEncryptedDialog(dialogId)) {
            if (fragment.getFragmentView() != null && BulletinFactory.canShowBulletin(fragment)) {
                BulletinFactory.of(fragment).createErrorBulletin(LocaleController.getString(R.string.KronoExportError)).show();
            }
            return;
        }
        if ((KronoConfig.isDialogOrFolderHidden(account, dialogId) && !KronoConfig.isHiddenVaultUnlocked())
                || (KronoConfig.isDialogLocked(account, dialogId) && !KronoConfig.isDialogSessionUnlocked(account, dialogId))) {
            return;
        }
        Activity activity = fragment.getParentActivity();
        String[] formats = new String[]{
                LocaleController.getString(R.string.KronoExportFormatHtml),
                LocaleController.getString(R.string.KronoExportFormatMarkdown),
                LocaleController.getString(R.string.KronoExportFormatJson),
                LocaleController.getString(R.string.KronoExportFormatTxt)
        };
        AlertDialog.Builder builder = new AlertDialog.Builder(activity, fragment.getResourceProvider());
        builder.setTitle(LocaleController.getString(R.string.KronoExportChatTitle));
        builder.setItems(formats, (d, formatWhich) -> showLimitPicker(fragment, account, dialogId, chatTitle, formatWhich));
        fragment.showDialog(builder.create());
    }

    private static void showLimitPicker(BaseFragment fragment, int account, long dialogId, String chatTitle, int format) {
        if (fragment == null || fragment.getParentActivity() == null) {
            return;
        }
        String[] limits = new String[]{
                LocaleController.formatString(R.string.KronoExportLimitCount, 200),
                LocaleController.formatString(R.string.KronoExportLimitCount, 1000),
                LocaleController.getString(R.string.KronoExportLimitAll)
        };
        int[] limitValues = new int[]{200, 1000, MAX_EXPORT_MESSAGES};
        AlertDialog.Builder builder = new AlertDialog.Builder(fragment.getParentActivity(), fragment.getResourceProvider());
        builder.setTitle(LocaleController.getString(R.string.KronoExportScopeTitle));
        builder.setItems(limits, (d, which) -> {
            int maxCount = (which >= 0 && which < limitValues.length) ? limitValues[which] : 200;
            performExport(fragment, account, dialogId, chatTitle, format, maxCount);
        });
        fragment.showDialog(builder.create());
    }

    private static void performExport(BaseFragment fragment, int account, long dialogId, String rawTitle, int format, int limit) {
        Activity activity = fragment.getParentActivity();
        if (activity == null || DialogObject.isEncryptedDialog(dialogId)) {
            return;
        }
        final String chatTitle = !TextUtils.isEmpty(rawTitle) ? rawTitle : KronoAntiDeleteStore.resolveDialogTitle(account, dialogId);
        final AlertDialog progressDialog = new AlertDialog(activity, AlertDialog.ALERT_TYPE_SPINNER);
        progressDialog.setCanCancel(false);
        try {
            fragment.showDialog(progressDialog);
        } catch (Throwable ignore) {
        }

        MessagesStorage storage = MessagesStorage.getInstance(account);
        storage.getStorageQueue().postRunnable(() -> {
            ArrayList<ExportMessage> messages = new ArrayList<>();
            SQLiteCursor cursor = null;
            try {
                SQLiteDatabase db = storage.getDatabase();
                if (db != null) {
                    long currentUserId = UserConfig.getInstance(account).getClientUserId();
                    cursor = db.queryFinalized(String.format(Locale.US,
                            "SELECT data, custom_params FROM messages_v2 WHERE uid = %d ORDER BY date DESC, mid DESC LIMIT %d",
                            dialogId, Math.max(1, Math.min(limit, MAX_EXPORT_MESSAGES))));
                    while (cursor.next()) {
                        NativeByteBuffer data = cursor.byteBufferValue(0);
                        if (data == null) {
                            continue;
                        }
                        TLRPC.Message msg = null;
                        try {
                            msg = TLRPC.Message.TLdeserialize(data, data.readInt32(false), false);
                            if (msg != null) {
                                msg.readAttachPath(data, currentUserId);
                            }
                        } catch (Throwable ignore) {
                        } finally {
                            data.reuse();
                        }
                        if (msg == null) {
                            continue;
                        }
                        NativeByteBuffer params = cursor.byteBufferValue(1);
                        if (params != null) {
                            try {
                                MessageCustomParamsHelper.readLocalParams(msg, params);
                            } catch (Throwable ignore) {
                            } finally {
                                params.reuse();
                            }
                        }
                        long senderId = MessageObject.getFromChatId(msg);
                        String senderName = resolveName(account, dialogId, senderId, msg.out);
                        String text = msg.message != null ? msg.message : "";
                        String mediaLabel = describeMedia(msg);
                        if (TextUtils.isEmpty(text) && TextUtils.isEmpty(mediaLabel)) {
                            continue;
                        }
                        messages.add(new ExportMessage(msg.id, msg.date, senderId, senderName, msg.out, msg.kronoDeleted, text, mediaLabel));
                    }
                }
            } catch (Throwable t) {
                FileLog.e(t);
            } finally {
                if (cursor != null) {
                    try {
                        cursor.dispose();
                    } catch (Throwable ignore) {
                    }
                }
            }

            Collections.reverse(messages);

            if (messages.isEmpty()) {
                AndroidUtilities.runOnUIThread(() -> {
                    dismissQuietly(progressDialog);
                    if (fragment.getParentActivity() != null && fragment.getFragmentView() != null && BulletinFactory.canShowBulletin(fragment)) {
                        BulletinFactory.of(fragment).createErrorBulletin(LocaleController.getString(R.string.KronoExportEmpty)).show();
                    }
                });
                return;
            }

            // Offload formatting & disk I/O off Telegram's SQLite storage queue
            Utilities.globalQueue.postRunnable(() -> {
                File outFile = writeExportFile(chatTitle, dialogId, format, messages);
                AndroidUtilities.runOnUIThread(() -> {
                    dismissQuietly(progressDialog);
                    Activity act = fragment.getParentActivity();
                    if (act == null) {
                        return;
                    }
                    if (outFile == null || !outFile.exists()) {
                        if (fragment.getFragmentView() != null && BulletinFactory.canShowBulletin(fragment)) {
                            BulletinFactory.of(fragment).createErrorBulletin(LocaleController.getString(R.string.KronoExportError)).show();
                        }
                        return;
                    }
                    shareExportFile(act, outFile, format, messages.size(), fragment);
                });
            });
        });
    }

    private static File writeExportFile(String chatTitle, long dialogId, int format, ArrayList<ExportMessage> messages) {
        try {
            File cacheDir = FileLoader.getDirectory(FileLoader.MEDIA_DIR_CACHE);
            File exportDir = new File(cacheDir, "krono_exports");
            if (!exportDir.exists()) {
                //noinspection ResultOfMethodCallIgnored
                exportDir.mkdirs();
            } else {
                pruneOldExports(exportDir);
            }
            String safeName = chatTitle.replaceAll("[^a-zA-Z0-9._-]", "_");
            if (safeName.length() > 36) {
                safeName = safeName.substring(0, 36);
            }
            if (TextUtils.isEmpty(safeName)) {
                safeName = "chat_" + dialogId;
            }
            String stamp = new SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(new Date());
            String ext = getExtension(format);
            File file = new File(exportDir, "KronoGram_" + safeName + "_" + stamp + "." + ext);

            Locale appLocale = LocaleController.getInstance().getCurrentLocale();
            SimpleDateFormat tsFmt = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", appLocale != null ? appLocale : Locale.getDefault());
            try (BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8))) {
                if (format == FORMAT_HTML) {
                    writeHtml(writer, chatTitle, dialogId, messages, tsFmt);
                } else if (format == FORMAT_MARKDOWN) {
                    writeMarkdown(writer, chatTitle, dialogId, messages, tsFmt);
                } else if (format == FORMAT_JSON) {
                    writeJson(writer, chatTitle, dialogId, messages, tsFmt);
                } else {
                    writeTxt(writer, chatTitle, dialogId, messages, tsFmt);
                }
            }
            return file;
        } catch (Throwable t) {
            FileLog.e(t);
            return null;
        }
    }

    public static void clearAllExports() {
        try {
            File cacheDir = FileLoader.getDirectory(FileLoader.MEDIA_DIR_CACHE);
            if (cacheDir == null) {
                return;
            }
            File exportDir = new File(cacheDir, "krono_exports");
            File[] files = exportDir.listFiles();
            if (files != null) {
                for (File f : files) {
                    if (f != null && f.isFile()) {
                        //noinspection ResultOfMethodCallIgnored
                        f.delete();
                    }
                }
            }
        } catch (Throwable ignore) {
        }
    }

    private static void writeHtml(BufferedWriter w, String chatTitle, long dialogId, ArrayList<ExportMessage> messages, SimpleDateFormat tsFmt) throws Exception {
        String deletedBadge = LocaleController.getString(R.string.KronoExportDeletedBadge);
        String metaLine = LocaleController.formatString(R.string.KronoExportMessagesMeta, String.valueOf(dialogId), messages.size());
        w.write("<!DOCTYPE html><html><head><meta charset=\"UTF-8\">");
        w.write("<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">");
        w.write("<title>" + escapeHtml(chatTitle) + " - KronoGram</title>");
        w.write("<style>body{font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif;max-width:760px;margin:24px auto;padding:0 16px;background:#f5f6fa;color:#1b1f23;}");
        w.write("@media(prefers-color-scheme:dark){body{background:#121417;color:#e6edf3;}.msg{background:#1c2128;border-color:#30363d;}.msg.out{background:#17324d;}.meta{color:#8b949e;}}");
        w.write("h1{font-size:20px;margin-bottom:4px;}.sub{color:#6e7781;font-size:13px;margin-bottom:20px;}");
        w.write(".msg{background:#fff;border:1px solid #e1e4e8;border-radius:12px;padding:10px 14px;margin-bottom:10px;}.msg.out{background:#e7f3ff;}");
        w.write(".sender{font-weight:600;font-size:13px;color:#0969da;}.meta{font-size:11px;color:#6e7781;margin-left:8px;}.del{color:#cf222e;font-weight:600;margin-left:6px;}");
        w.write(".body{white-space:pre-wrap;word-wrap:break-word;margin-top:4px;font-size:14px;line-height:1.45;}.media{font-style:italic;color:#57606a;font-size:13px;}</style></head><body>");
        w.write("<h1>" + escapeHtml(chatTitle) + "</h1>");
        w.write("<div class=\"sub\">" + escapeHtml(metaLine) + "</div>");
        for (ExportMessage m : messages) {
            w.write("<div class=\"msg" + (m.out ? " out" : "") + "\">");
            w.write("<div><span class=\"sender\">" + escapeHtml(m.senderName) + "</span>");
            w.write("<span class=\"meta\">" + escapeHtml(tsFmt.format(new Date(m.date * 1000L))) + "</span>");
            if (m.deleted) {
                w.write("<span class=\"del\">[" + escapeHtml(deletedBadge) + "]</span>");
            }
            w.write("</div>");
            if (!TextUtils.isEmpty(m.mediaLabel)) {
                w.write("<div class=\"media\">[" + escapeHtml(m.mediaLabel) + "]</div>");
            }
            if (!TextUtils.isEmpty(m.text)) {
                w.write("<div class=\"body\">" + escapeHtml(m.text) + "</div>");
            }
            w.write("</div>\n");
        }
        w.write("</body></html>");
    }

    private static void writeMarkdown(BufferedWriter w, String chatTitle, long dialogId, ArrayList<ExportMessage> messages, SimpleDateFormat tsFmt) throws Exception {
        String deletedBadge = LocaleController.getString(R.string.KronoExportDeletedBadge);
        String metaLine = LocaleController.formatString(R.string.KronoExportMessagesMeta, String.valueOf(dialogId), messages.size());
        w.write("# " + chatTitle + "\n\n");
        w.write("_" + metaLine + "_\n\n---\n\n");
        for (ExportMessage m : messages) {
            w.write("**" + m.senderName + "** `" + tsFmt.format(new Date(m.date * 1000L)) + "`");
            if (m.deleted) {
                w.write(" `[" + deletedBadge + "]`");
            }
            w.write("\n");
            if (!TextUtils.isEmpty(m.mediaLabel)) {
                w.write("> _[" + m.mediaLabel + "]_\n");
            }
            if (!TextUtils.isEmpty(m.text)) {
                w.write(m.text + "\n");
            }
            w.write("\n");
        }
    }

    private static void writeJson(BufferedWriter w, String chatTitle, long dialogId, ArrayList<ExportMessage> messages, SimpleDateFormat tsFmt) throws Exception {
        JsonWriter jw = new JsonWriter(w);
        jw.setIndent("  ");
        jw.beginObject();
        jw.name("exporter").value("KronoGram");
        jw.name("chatTitle").value(chatTitle != null ? chatTitle : "");
        jw.name("dialogId").value(dialogId);
        jw.name("messageCount").value(messages.size());
        jw.name("exportedAt").value(tsFmt.format(new Date()));
        jw.name("messages");
        jw.beginArray();
        for (ExportMessage m : messages) {
            jw.beginObject();
            jw.name("id").value(m.id);
            jw.name("date").value(m.date);
            jw.name("dateFormatted").value(tsFmt.format(new Date(m.date * 1000L)));
            jw.name("senderId").value(m.senderId);
            jw.name("sender").value(m.senderName != null ? m.senderName : "");
            jw.name("outgoing").value(m.out);
            if (m.deleted) {
                jw.name("deleted").value(true);
            }
            if (!TextUtils.isEmpty(m.mediaLabel)) {
                jw.name("media").value(m.mediaLabel);
            }
            jw.name("text").value(m.text != null ? m.text : "");
            jw.endObject();
        }
        jw.endArray();
        jw.endObject();
        jw.flush();
    }

    private static void writeTxt(BufferedWriter w, String chatTitle, long dialogId, ArrayList<ExportMessage> messages, SimpleDateFormat tsFmt) throws Exception {
        String deletedBadge = LocaleController.getString(R.string.KronoExportDeletedBadge);
        String metaLine = LocaleController.formatString(R.string.KronoExportMessagesMeta, String.valueOf(dialogId), messages.size());
        w.write(chatTitle + "\n");
        w.write(metaLine + "\n");
        w.write("========================================\n\n");
        for (ExportMessage m : messages) {
            w.write("[" + tsFmt.format(new Date(m.date * 1000L)) + "] " + m.senderName);
            if (m.deleted) {
                w.write(" [" + deletedBadge + "]");
            }
            w.write(":\n");
            if (!TextUtils.isEmpty(m.mediaLabel)) {
                w.write("[" + m.mediaLabel + "]\n");
            }
            if (!TextUtils.isEmpty(m.text)) {
                w.write(m.text + "\n");
            }
            w.write("\n");
        }
    }

    private static void shareExportFile(Activity activity, File file, int format, int count, BaseFragment fragment) {
        try {
            Uri uri = FileProvider.getUriForFile(activity, ApplicationLoader.getApplicationId() + ".provider", file);
            Intent intent = new Intent(Intent.ACTION_SEND);
            intent.setType(getMimeType(format));
            intent.putExtra(Intent.EXTRA_STREAM, uri);
            intent.putExtra(Intent.EXTRA_SUBJECT, file.getName());
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            activity.startActivity(Intent.createChooser(intent, LocaleController.formatString(R.string.KronoExportShareTitle, count)));
        } catch (Throwable t) {
            FileLog.e(t);
            if (fragment.getFragmentView() != null && BulletinFactory.canShowBulletin(fragment)) {
                BulletinFactory.of(fragment).createErrorBulletin(LocaleController.getString(R.string.KronoExportError)).show();
            }
        }
    }

    private static String getExtension(int format) {
        switch (format) {
            case FORMAT_HTML: return "html";
            case FORMAT_MARKDOWN: return "md";
            case FORMAT_JSON: return "json";
            default: return "txt";
        }
    }

    private static String getMimeType(int format) {
        switch (format) {
            case FORMAT_HTML: return "text/html";
            case FORMAT_MARKDOWN: return "text/markdown";
            case FORMAT_JSON: return "application/json";
            default: return "text/plain";
        }
    }

    private static void pruneOldExports(File exportDir) {
        try {
            File[] existing = exportDir.listFiles();
            if (existing == null || existing.length == 0) {
                return;
            }
            long cutoffMs = System.currentTimeMillis() - 24L * 60L * 60L * 1000L;
            for (File f : existing) {
                if (f != null && f.isFile() && f.lastModified() > 0L && f.lastModified() < cutoffMs) {
                    //noinspection ResultOfMethodCallIgnored
                    f.delete();
                }
            }
        } catch (Throwable ignore) {
        }
    }

    private static String escapeHtml(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }

    private static String resolveName(int account, long dialogId, long senderId, boolean out) {
        if (out) {
            TLGen_User self = UserConfig.getInstance(account).getCurrentUser();
            if (self != null) {
                return UserObject.getUserName(self);
            }
            return LocaleController.getString(R.string.KronoAiSenderYou);
        }
        long id = senderId != 0 ? senderId : dialogId;
        try {
            MessagesController mc = MessagesController.getInstance(account);
            if (DialogObject.isUserDialog(id)) {
                TLGen_User u = mc.getUser(id);
                if (u != null) return UserObject.getUserName(u);
            } else if (DialogObject.isChatDialog(id)) {
                TLGen_Chat c = mc.getChat(-id);
                if (c != null && !TextUtils.isEmpty(c.title)) return c.title;
            }
        } catch (Throwable ignore) {
        }
        return String.valueOf(id);
    }

    private static String describeMedia(TLRPC.Message msg) {
        if (msg == null || msg.media == null || msg.media instanceof TLRPC.TL_messageMediaEmpty) {
            return "";
        }
        if (msg.media instanceof TLRPC.TL_messageMediaPhoto) {
            return LocaleController.getString(R.string.KronoMediaPhoto);
        }
        if (msg.media instanceof TLRPC.TL_messageMediaDocument) {
            TLRPC.Document doc = msg.media.document;
            if (doc != null) {
                if (MessageObject.isVoiceDocument(doc)) return LocaleController.getString(R.string.KronoMediaVoice);
                if (MessageObject.isRoundVideoDocument(doc)) return LocaleController.getString(R.string.KronoMediaVideoNote);
                if (MessageObject.isVideoDocument(doc)) return LocaleController.getString(R.string.KronoMediaVideo);
                if (MessageObject.isStickerDocument(doc)) return LocaleController.getString(R.string.KronoMediaSticker);
                if (MessageObject.isGifDocument(doc)) return LocaleController.getString(R.string.KronoMediaGif);
                if (MessageObject.isMusicDocument(doc)) return LocaleController.getString(R.string.KronoMediaAudio);
                String name = FileLoader.getDocumentFileName(doc);
                return !TextUtils.isEmpty(name)
                        ? LocaleController.formatString(R.string.KronoMediaFileNamed, name)
                        : LocaleController.getString(R.string.KronoMediaDocument);
            }
            return LocaleController.getString(R.string.KronoMediaDocument);
        }
        if (msg.media instanceof TLRPC.TL_messageMediaGeo || msg.media instanceof TLRPC.TL_messageMediaGeoLive || msg.media instanceof TLRPC.TL_messageMediaVenue) {
            return LocaleController.getString(R.string.KronoMediaLocation);
        }
        if (msg.media instanceof TLRPC.TL_messageMediaContact) {
            return LocaleController.getString(R.string.KronoMediaContact);
        }
        if (msg.media instanceof TLRPC.TL_messageMediaPoll) {
            return LocaleController.getString(R.string.KronoMediaPoll);
        }
        return LocaleController.getString(R.string.KronoMediaGeneric);
    }

    private static void dismissQuietly(AlertDialog d) {
        if (d != null) {
            try {
                d.dismiss();
            } catch (Throwable ignore) {
            }
        }
    }
}
