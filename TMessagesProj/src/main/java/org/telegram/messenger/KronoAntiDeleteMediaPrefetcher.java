package org.telegram.messenger;

import org.telegram.tlgen.*;

import android.text.TextUtils;

import org.telegram.tgnet.TLRPC;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Low-priority background pre-downloader for incoming multimedia when Anti-Delete is enabled.
 * Ensures incoming photos, voice/video notes, videos/GIFs, or documents matching user filters
 * are already cached locally before a sender can delete them, and watches in-flight downloads
 * if a message is deleted before completion.
 */
public final class KronoAntiDeleteMediaPrefetcher {

    private static final long PENDING_WATCH_TIMEOUT_MS = 45_000L;
    private static final long PENDING_WATCH_LARGE_TIMEOUT_MS = 300_000L;
    private static final int MAX_CONCURRENT_PREFETCHES = 3;
    private static final long IN_FLIGHT_SLOT_TTL_MS = 60_000L;
    private static final LinkedHashMap<String, Long> activePrefetchSlots = new LinkedHashMap<>();

    private KronoAntiDeleteMediaPrefetcher() {
    }

    private static boolean tryAcquirePrefetchSlot(int account, String fileName) {
        if (TextUtils.isEmpty(fileName)) {
            return true;
        }
        long now = android.os.SystemClock.elapsedRealtime();
        String slotKey = account + ":" + fileName;
        synchronized (activePrefetchSlots) {
            Iterator<Map.Entry<String, Long>> it = activePrefetchSlots.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<String, Long> e = it.next();
                String existingKey = e.getKey();
                long startedAt = e.getValue() != null ? e.getValue() : 0L;
                boolean expired = (now - startedAt) > IN_FLIGHT_SLOT_TTL_MS;
                boolean stillLoading = false;
                if (!expired && existingKey != null) {
                    int sep = existingKey.indexOf(':');
                    if (sep > 0 && sep < existingKey.length() - 1) {
                        try {
                            int existingAcc = Integer.parseInt(existingKey.substring(0, sep));
                            String existingName = existingKey.substring(sep + 1);
                            stillLoading = FileLoader.getInstance(existingAcc).isLoadingFile(existingName);
                        } catch (Throwable ignore) {
                        }
                    }
                }
                if (expired || !stillLoading) {
                    it.remove();
                }
            }
            if (activePrefetchSlots.containsKey(slotKey)) {
                return false;
            }
            if (activePrefetchSlots.size() >= MAX_CONCURRENT_PREFETCHES) {
                return false;
            }
            activePrefetchSlots.put(slotKey, now);
            return true;
        }
    }

    public static void onIncomingMessage(int account, long dialogId, MessageObject messageObject) {
        if (!KronoConfig.antiDeleteMessages) {
            return;
        }
        int mode = KronoConfig.antiDeleteMediaPrefetchMode;
        if (mode == KronoConfig.ANTI_DELETE_PREFETCH_OFF) {
            return;
        }
        if (messageObject == null || messageObject.messageOwner == null || dialogId == 0 || messageObject.getId() <= 0) {
            return;
        }
        if (messageObject.isOut() || messageObject.isOutOwner() || messageObject.isSending() || messageObject.isSponsored()) {
            return;
        }
        if (DialogObject.isEncryptedDialog(dialogId)
                || KronoConfig.isDialogOrFolderHidden(account, dialogId)
                || KronoConfig.isDialogLocked(account, dialogId)) {
            return;
        }
        if (!isNetworkAllowed(mode)) {
            return;
        }
        if (!isDialogAllowed(account, dialogId)) {
            return;
        }

        TLRPC.Message message = messageObject.messageOwner;
        if (KronoAntiDeleteStore.isSelfDestructingMedia(message)) {
            return;
        }
        TLRPC.MessageMedia media = MessageObject.getMedia(message);
        if (media == null || media instanceof TLRPC.TL_messageMediaEmpty || media.ttl_seconds != 0) {
            return;
        }

        int typesMask = KronoConfig.antiDeleteMediaPrefetchTypes;
        if (typesMask == 0) {
            return;
        }
        long maxBytes = (KronoConfig.antiDeleteMediaUnlimitedOnWifi && ApplicationLoader.isConnectedOrConnectingToWiFi())
                ? Long.MAX_VALUE
                : Math.max(5, Math.min(50, KronoConfig.antiDeleteMediaMaxSizeMb)) * 1024L * 1024L;
        int cacheType = 0;

        if (media instanceof TLRPC.TL_messageMediaPhoto && media.photo != null) {
            if ((typesMask & KronoConfig.ANTI_DELETE_PREFETCH_MEDIA_PHOTOS) == 0) {
                return;
            }
            ArrayList<TLRPC.PhotoSize> sizes = media.photo.sizes;
            if (sizes == null || sizes.isEmpty()) {
                return;
            }
            TLRPC.PhotoSize sizeFull = FileLoader.getClosestPhotoSizeWithSize(sizes, AndroidUtilities.getPhotoSize(true), false, null, true);
            if (sizeFull == null) {
                sizeFull = FileLoader.getClosestPhotoSizeWithSize(sizes, AndroidUtilities.getPhotoSize());
            }
            if (sizeFull == null || (sizeFull.size > 0 && sizeFull.size > maxBytes)) {
                return;
            }
            final TLRPC.PhotoSize targetSize = sizeFull;
            final TLRPC.Photo targetPhoto = media.photo;
            final int targetCacheType = cacheType;
            Utilities.globalQueue.postRunnable(() -> {
                try {
                    FileLoader loader = FileLoader.getInstance(account);
                    File normal = loader.getPathToAttach(targetSize, null, targetCacheType != 0, false);
                    if (normal != null && normal.exists() && normal.length() > 0) {
                        return;
                    }
                    File cached = loader.getPathToAttach(targetSize, null, true, false);
                    if (cached != null && cached.exists() && cached.length() > 0) {
                        return;
                    }
                    String fileName = FileLoader.getAttachFileName(targetSize);
                    if (!TextUtils.isEmpty(fileName) && loader.isLoadingFile(fileName)) {
                        return;
                    }
                    if (!tryAcquirePrefetchSlot(account, fileName)) {
                        return;
                    }
                    ImageLocation location = ImageLocation.getForPhoto(targetSize, targetPhoto);
                    if (location != null) {
                        loader.loadFile(location, messageObject, null, FileLoader.PRIORITY_LOW, targetCacheType);
                    }
                } catch (Throwable ignore) {
                }
            });
            return;
        }

        if (media instanceof TLRPC.TL_messageMediaDocument && media.document != null) {
            TLRPC.Document doc = media.document;
            if (MessageObject.isStickerDocument(doc)) {
                return;
            }
            int requiredFlag;
            if (MessageObject.isVoiceDocument(doc) || MessageObject.isRoundVideoDocument(doc)) {
                requiredFlag = KronoConfig.ANTI_DELETE_PREFETCH_MEDIA_VOICE;
            } else if (MessageObject.isVideoDocument(doc) || MessageObject.isGifDocument(doc)) {
                requiredFlag = KronoConfig.ANTI_DELETE_PREFETCH_MEDIA_VIDEO;
            } else {
                requiredFlag = KronoConfig.ANTI_DELETE_PREFETCH_MEDIA_DOCS;
            }
            if ((typesMask & requiredFlag) == 0) {
                return;
            }
            if (doc.size > maxBytes) {
                return;
            }
            final TLRPC.Document targetDoc = doc;
            final int targetCacheType = cacheType;
            Utilities.globalQueue.postRunnable(() -> {
                try {
                    FileLoader loader = FileLoader.getInstance(account);
                    File normal = loader.getPathToAttach(targetDoc, null, targetCacheType != 0, false);
                    if (normal != null && normal.exists() && normal.length() > 0) {
                        return;
                    }
                    File cached = loader.getPathToAttach(targetDoc, null, true, false);
                    if (cached != null && cached.exists() && cached.length() > 0) {
                        return;
                    }
                    String fileName = FileLoader.getAttachFileName(targetDoc);
                    if (!TextUtils.isEmpty(fileName) && loader.isLoadingFile(fileName)) {
                        return;
                    }
                    if (!tryAcquirePrefetchSlot(account, fileName)) {
                        return;
                    }
                    loader.loadFile(targetDoc, messageObject, FileLoader.PRIORITY_LOW, targetCacheType);
                } catch (Throwable ignore) {
                }
            });
        }
    }

    /**
     * If a deleted message's media file is currently in flight (being downloaded/prefetched),
     * watch for its completion and immediately copy it into KronoAntiDeleteStore once finished.
     */
    public static void watchPendingDeletedMedia(int account, long dialogId, TLRPC.Message message) {
        if (message == null || dialogId == 0 || message.id <= 0 || KronoAntiDeleteStore.isSelfDestructingMedia(message)) {
            return;
        }
        FileLoader loader = FileLoader.getInstance(account);
        HashSet<String> activeNames = resolveActiveLoadingFileNames(loader, message);
        if (activeNames.isEmpty()) {
            return;
        }

        final int msgId = message.id;
        final HashSet<String> pendingNames = activeNames;
        final long watchTimeoutMs = computeWatchTimeoutMs(message);
        AndroidUtilities.runOnUIThread(() -> {
            final NotificationCenter center = NotificationCenter.getInstance(account);
            final boolean[] finished = new boolean[]{false};
            final long[] bestAttachedLen = new long[]{0L};
            final NotificationCenter.NotificationCenterDelegate[] holder = new NotificationCenter.NotificationCenterDelegate[1];
            final Runnable timeoutRunnable = () -> {
                if (finished[0]) {
                    return;
                }
                finished[0] = true;
                if (holder[0] != null) {
                    center.removeObserver(holder[0], NotificationCenter.fileLoaded);
                    center.removeObserver(holder[0], NotificationCenter.fileLoadFailed);
                }
            };
            holder[0] = (id, acc, args) -> {
                if (finished[0] || args == null || args.length == 0 || !(args[0] instanceof String)) {
                    return;
                }
                String fileName = (String) args[0];
                if (!pendingNames.remove(fileName)) {
                    return;
                }

                if (id == NotificationCenter.fileLoaded) {
                    File loadedFile = args.length > 1 && args[1] instanceof File ? (File) args[1] : null;
                    if (loadedFile == null || !loadedFile.exists()) {
                        loadedFile = KronoAntiDeleteStore.findExistingMediaFile(account, message, KronoAntiDeleteStore.getMaxPreserveMediaBytes());
                    }
                    if (loadedFile != null && loadedFile.exists() && loadedFile.length() > bestAttachedLen[0]) {
                        bestAttachedLen[0] = loadedFile.length();
                        KronoAntiDeleteStore.attachLatePreservedMedia(account, dialogId, msgId, loadedFile);
                    }
                }

                if (pendingNames.isEmpty()) {
                    finished[0] = true;
                    AndroidUtilities.cancelRunOnUIThread(timeoutRunnable);
                    center.removeObserver(holder[0], NotificationCenter.fileLoaded);
                    center.removeObserver(holder[0], NotificationCenter.fileLoadFailed);
                }
            };
            center.addObserver(holder[0], NotificationCenter.fileLoaded);
            center.addObserver(holder[0], NotificationCenter.fileLoadFailed);
            AndroidUtilities.runOnUIThread(timeoutRunnable, watchTimeoutMs);
        });
    }

    private static long computeWatchTimeoutMs(TLRPC.Message message) {
        TLRPC.MessageMedia media = MessageObject.getMedia(message);
        if (media instanceof TLRPC.TL_messageMediaDocument && media.document != null && media.document.size > 0) {
            long sizeMb = media.document.size / (1024L * 1024L);
            if (sizeMb >= 10) {
                long scaled = PENDING_WATCH_TIMEOUT_MS + sizeMb * 2_000L;
                return Math.min(PENDING_WATCH_LARGE_TIMEOUT_MS, scaled);
            }
        }
        return PENDING_WATCH_TIMEOUT_MS;
    }

    private static boolean isNetworkAllowed(int mode) {
        if (mode == KronoConfig.ANTI_DELETE_PREFETCH_WIFI) {
            return ApplicationLoader.isConnectedOrConnectingToWiFi();
        }
        if (mode == KronoConfig.ANTI_DELETE_PREFETCH_ALL) {
            return ApplicationLoader.isNetworkOnlineFast();
        }
        return false;
    }

    private static boolean isDialogAllowed(int account, long dialogId) {
        int chatsMask = KronoConfig.antiDeleteMediaPrefetchChats;
        if (chatsMask == 0) {
            return false;
        }
        MessagesController mc = MessagesController.getInstance(account);
        if (DialogObject.isUserDialog(dialogId)) {
            TLGen_User user = mc.getUser(dialogId);
            if (user != null && user.bot) {
                return (chatsMask & KronoConfig.ANTI_DELETE_PREFETCH_CHAT_BOTS) != 0;
            }
            return (chatsMask & KronoConfig.ANTI_DELETE_PREFETCH_CHAT_PRIVATE) != 0;
        }
        if (DialogObject.isChatDialog(dialogId)) {
            TLGen_Chat chat = mc.getChat(-dialogId);
            if (chat != null && ChatObject.isChannel(chat) && chat.broadcast && !chat.megagroup) {
                if (KronoConfig.antiDeleteExcludeChannels) {
                    return false;
                }
                return (chatsMask & KronoConfig.ANTI_DELETE_PREFETCH_CHAT_CHANNELS) != 0;
            }
            return (chatsMask & KronoConfig.ANTI_DELETE_PREFETCH_CHAT_GROUPS) != 0;
        }
        return false;
    }

    private static HashSet<String> resolveActiveLoadingFileNames(FileLoader loader, TLRPC.Message message) {
        HashSet<String> names = new HashSet<>();
        if (loader == null || message == null) {
            return names;
        }
        TLRPC.MessageMedia media = MessageObject.getMedia(message);
        if (media instanceof TLRPC.TL_messageMediaDocument && media.document != null) {
            String name = FileLoader.getAttachFileName(media.document);
            if (!TextUtils.isEmpty(name) && loader.isLoadingFile(name)) {
                names.add(name);
            }
            return names;
        }
        TLRPC.Photo photo = MessageObject.getPhoto(message);
        if (photo != null && photo.sizes != null) {
            for (int i = 0; i < photo.sizes.size(); i++) {
                TLRPC.PhotoSize ps = photo.sizes.get(i);
                if (ps == null || ps instanceof TLRPC.TL_photoStrippedSize || ps instanceof TLRPC.TL_photoPathSize) {
                    continue;
                }
                String name = FileLoader.getAttachFileName(ps);
                if (!TextUtils.isEmpty(name) && loader.isLoadingFile(name)) {
                    names.add(name);
                }
            }
        }
        return names;
    }
}
