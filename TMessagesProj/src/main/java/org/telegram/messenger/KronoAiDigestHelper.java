package org.telegram.messenger;

import org.telegram.tlgen.*;

import android.text.TextUtils;

import org.telegram.SQLite.SQLiteCursor;
import org.telegram.SQLite.SQLiteDatabase;
import org.telegram.tgnet.NativeByteBuffer;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.KronoAiBottomSheet;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Daily Unread Digest helper for Krono AI 2.0.
 * Gathers recent unread messages across top unread chats locally from MessagesStorage SQLite
 * (strictly excluding Secret Chats, Hidden Vault chats, Locked chats, and private chats when
 * aiBlockInPrivateChats is active with a cloud endpoint), then streams an executive briefing
 * inside KronoAiBottomSheet with multi-turn follow-up support.
 */
public final class KronoAiDigestHelper {

    private static final int MAX_DIALOGS = 14;
    private static final int MAX_MESSAGES_PER_DIALOG = 12;
    private static final int MAX_CHUNK_CHARS = 18000;

    private KronoAiDigestHelper() {
    }

    private static final class DialogDigestTarget {
        final long dialogId;
        final String title;
        final int unreadCount;
        final int readInboxMaxId;
        final int fetchLimit;

        DialogDigestTarget(long dialogId, String title, int unreadCount, int readInboxMaxId) {
            this.dialogId = dialogId;
            this.title = title;
            this.unreadCount = unreadCount;
            this.readInboxMaxId = readInboxMaxId;
            this.fetchLimit = Math.max(1, Math.min(unreadCount, MAX_MESSAGES_PER_DIALOG));
        }
    }

    public static void openUnreadDigest(BaseFragment fragment, int account) {
        if (fragment == null || fragment.getParentActivity() == null) {
            return;
        }
        KronoConfig.loadConfig();
        if (!KronoConfig.isAiAssistantEnabled()) {
            if (BulletinFactory.canShowBulletin(fragment)) {
                BulletinFactory.of(fragment).createSimpleBulletin(
                        R.drawable.input_ai,
                        LocaleController.getString(R.string.KronoAiEnableDesc)
                ).show();
            }
            return;
        }

        final boolean blockPrivate = KronoConfig.aiBlockInPrivateChats
                && !KronoConfig.isAiProviderLocal(KronoConfig.aiProviderPreset)
                && !KronoAiManager.isEndpointLocal(KronoConfig.getEffectiveAiBaseUrl());
        final boolean anonymize = KronoConfig.aiAnonymizeSenders;

        MessagesController mc = MessagesController.getInstance(account);
        ArrayList<TLGen_Dialog> allDialogs = new ArrayList<>(mc.getAllDialogs());
        ArrayList<DialogDigestTarget> targets = new ArrayList<>();

        for (int i = 0; i < allDialogs.size() && targets.size() < MAX_DIALOGS; i++) {
            TLGen_Dialog d = allDialogs.get(i);
            if (d == null || d.unread_count <= 0) {
                continue;
            }
            long dialogId = d.id;
            if (dialogId == 0 || DialogObject.isEncryptedDialog(dialogId)) {
                continue;
            }
            if (KronoConfig.isDialogOrFolderHidden(account, dialogId) || KronoConfig.isDialogLocked(account, dialogId)) {
                continue;
            }
            if (blockPrivate && dialogId > 0) {
                // Skip private 1-on-1 user chats when privacy guard blocks private chats on cloud endpoints
                continue;
            }
            String title = resolveDialogTitle(mc, dialogId, anonymize, targets.size());
            targets.add(new DialogDigestTarget(dialogId, title, d.unread_count, d.read_inbox_max_id));
        }

        if (targets.isEmpty()) {
            if (BulletinFactory.canShowBulletin(fragment)) {
                BulletinFactory.of(fragment).createSimpleBulletin(
                        R.drawable.input_ai,
                        LocaleController.getString(R.string.KronoAiDigestNoUnread)
                ).show();
            }
            return;
        }

        final KronoAiBottomSheet sheet = new KronoAiBottomSheet(
                fragment.getParentActivity(),
                fragment.getResourceProvider(),
                KronoAiBottomSheet.MODE_CHAT_SUMMARY,
                LocaleController.getString(R.string.KronoAiDigestTitle),
                "unread_digest",
                null,
                LocaleController.formatString(R.string.KronoAiDigestScanning, targets.size()),
                null,
                null
        );
        sheet.show();

        MessagesStorage storage = MessagesStorage.getInstance(account);
        storage.getStorageQueue().postRunnable(() -> {
            ArrayList<String> chunks = new ArrayList<>();
            StringBuilder currentChunk = new StringBuilder();
            int totalMessages = 0;
            int totalDialogsIncluded = 0;
            long selfId = UserConfig.getInstance(account).getClientUserId();
            Map<Long, String> anonSenders = new HashMap<>();
            int[] nextAnonIdx = new int[]{0};

            SQLiteDatabase db = storage.getDatabase();
            if (db != null) {
                for (int tIdx = 0; tIdx < targets.size(); tIdx++) {
                    if (sheet.isDismissedOrCancelled()) {
                        return;
                    }
                    DialogDigestTarget target = targets.get(tIdx);
                    ArrayList<String> lines = readRecentLines(db, mc, selfId, target, anonymize, anonSenders, nextAnonIdx);
                    if (lines.isEmpty()) {
                        continue;
                    }
                    totalDialogsIncluded++;
                    totalMessages += lines.size();

                    StringBuilder section = new StringBuilder();
                    section.append("=== ")
                            .append(target.title)
                            .append(" (")
                            .append(target.unreadCount)
                            .append(" unread) ===\n");
                    for (int l = 0; l < lines.size(); l++) {
                        section.append(lines.get(l)).append('\n');
                    }
                    section.append('\n');

                    if (currentChunk.length() > 0 && currentChunk.length() + section.length() > MAX_CHUNK_CHARS) {
                        chunks.add(currentChunk.toString().trim());
                        currentChunk.setLength(0);
                    }
                    currentChunk.append(section);
                }
            }

            if (currentChunk.length() > 0) {
                chunks.add(currentChunk.toString().trim());
            }

            final int finalDialogs = totalDialogsIncluded;
            final int finalMessages = totalMessages;
            AndroidUtilities.runOnUIThread(() -> {
                if (sheet.isDismissedOrCancelled()) {
                    return;
                }
                if (chunks.isEmpty() || finalMessages == 0) {
                    sheet.showDeferredError(LocaleController.getString(R.string.KronoAiDigestNoUnread));
                    return;
                }
                String title = LocaleController.formatString(R.string.KronoAiDigestHeaderCount, finalDialogs, finalMessages);
                sheet.startWithChunks(title, chunks);
            });
        });
    }

    private static ArrayList<String> readRecentLines(
            SQLiteDatabase db,
            MessagesController mc,
            long selfId,
            DialogDigestTarget target,
            boolean anonymize,
            Map<Long, String> anonSenders,
            int[] nextAnonIdx
    ) {
        ArrayList<String> lines = new ArrayList<>();
        SQLiteCursor cursor = null;
        try {
            if (target.readInboxMaxId > 0) {
                cursor = db.queryFinalized(String.format(Locale.US,
                        "SELECT data FROM messages_v2 WHERE uid = %d AND mid > %d ORDER BY date DESC, mid DESC LIMIT %d",
                        target.dialogId, target.readInboxMaxId, target.fetchLimit));
            } else {
                cursor = db.queryFinalized(String.format(Locale.US,
                        "SELECT data FROM messages_v2 WHERE uid = %d ORDER BY date DESC, mid DESC LIMIT %d",
                        target.dialogId, target.fetchLimit));
            }
            while (cursor.next()) {
                NativeByteBuffer data = cursor.byteBufferValue(0);
                if (data == null) {
                    continue;
                }
                TLRPC.Message msg = null;
                try {
                    msg = TLRPC.Message.TLdeserialize(data, data.readInt32(false), false);
                } catch (Throwable ignore) {
                } finally {
                    data.reuse();
                }
                if (msg == null || msg.out) {
                    continue;
                }
                String text = msg.message != null ? msg.message.trim() : "";
                if (TextUtils.isEmpty(text)) {
                    continue;
                }
                if (text.length() > 600) {
                    text = text.substring(0, 600) + "…";
                }
                long fromId = MessageObject.getFromChatId(msg);
                String sender = resolveSender(mc, fromId, selfId, anonymize, anonSenders, nextAnonIdx);
                lines.add(sender + ": " + text);
            }
        } catch (Throwable e) {
            FileLog.e(e);
        } finally {
            if (cursor != null) {
                try {
                    cursor.dispose();
                } catch (Throwable ignore) {
                }
            }
        }
        Collections.reverse(lines);
        return lines;
    }

    private static String resolveDialogTitle(MessagesController mc, long dialogId, boolean anonymize, int idx) {
        if (anonymize) {
            return (dialogId < 0 ? "Group #" : "Chat #") + (idx + 1);
        }
        if (dialogId < 0) {
            TLGen_Chat chat = mc.getChat(-dialogId);
            if (chat != null && !TextUtils.isEmpty(chat.title)) {
                return chat.title;
            }
        } else if (dialogId > 0) {
            TLGen_User user = mc.getUser(dialogId);
            if (user != null) {
                String name = UserObject.getUserName(user);
                if (!TextUtils.isEmpty(name)) {
                    return name;
                }
            }
        }
        return "Chat " + dialogId;
    }

    private static String resolveSender(
            MessagesController mc,
            long fromId,
            long selfId,
            boolean anonymize,
            Map<Long, String> anonMap,
            int[] nextIdx
    ) {
        if (fromId == selfId) {
            return LocaleController.getString(R.string.KronoAiSenderYou);
        }
        if (anonymize) {
            String existing = anonMap.get(fromId);
            if (existing != null) {
                return existing;
            }
            int i = nextIdx[0]++;
            char letter = (char) ('A' + (i % 26));
            int suffix = i / 26;
            String label = suffix == 0
                    ? LocaleController.formatString(R.string.KronoAiSenderAnon, String.valueOf(letter))
                    : LocaleController.formatString(R.string.KronoAiSenderAnon, letter + String.valueOf(suffix + 1));
            anonMap.put(fromId, label);
            return label;
        }
        if (fromId > 0) {
            TLGen_User u = mc.getUser(fromId);
            if (u != null) {
                String name = UserObject.getUserName(u);
                if (!TextUtils.isEmpty(name)) {
                    return name;
                }
            }
        } else if (fromId < 0) {
            TLGen_Chat c = mc.getChat(-fromId);
            if (c != null && !TextUtils.isEmpty(c.title)) {
                return c.title;
            }
        }
        return LocaleController.formatString(R.string.KronoAiSenderAnon, "?");
    }
}
