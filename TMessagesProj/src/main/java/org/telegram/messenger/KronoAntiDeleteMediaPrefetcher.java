package org.telegram.messenger;

import android.text.TextUtils;

import org.telegram.tgnet.TLRPC;

import java.io.File;
import java.util.ArrayList;

/**
 * Low-priority background pre-downloader for incoming multimedia when Anti-Delete is enabled.
 * Ensures incoming photos, voice/video notes, videos/GIFs, or documents matching user filters
 * are already cached locally before a sender can delete them, and watches in-flight downloads
 * if a message is deleted before completion.
 */
public final class KronoAntiDeleteMediaPrefetcher {

    private static final long PENDING_WATCH_TIMEOUT_MS = 45_000L;

    private KronoAntiDeleteMediaPrefetcher() {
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
        if (DialogObject.isEncryptedDialog(dialogId) || KronoConfig.isDialogOrFolderHidden(account, dialogId)) {
            return;
        }
        if (!isNetworkAllowed(mode)) {
            return;
        }
        if (!isDialogAllowed(account, dialogId)) {
            return;
        }

        TLRPC.Message message = messageObject.messageOwner;
        TLRPC.MessageMedia media = MessageObject.getMedia(message);
        if (media == null || media instanceof TLRPC.TL_messageMediaEmpty) {
            return;
        }

        int typesMask = KronoConfig.antiDeleteMediaPrefetchTypes;
        if (typesMask == 0) {
            return;
        }
        long maxBytes = (KronoConfig.antiDeleteMediaUnlimitedOnWifi && ApplicationLoader.isConnectedOrConnectingToWiFi())
                ? Long.MAX_VALUE
                : Math.max(5, Math.min(50, KronoConfig.antiDeleteMediaMaxSizeMb)) * 1024L * 1024L;
        int cacheType = media.ttl_seconds != 0 ? 1 : 0;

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
        if (message == null || dialogId == 0 || message.id <= 0) {
            return;
        }
        String expectedFileName = resolveExpectedFileName(message);
        if (TextUtils.isEmpty(expectedFileName)) {
            return;
        }
        FileLoader loader = FileLoader.getInstance(account);
        if (!loader.isLoadingFile(expectedFileName)) {
            return;
        }

        final int msgId = message.id;
        final String targetName = expectedFileName;
        AndroidUtilities.runOnUIThread(() -> {
            final NotificationCenter center = NotificationCenter.getInstance(account);
            final boolean[] finished = new boolean[]{false};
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
                if (!targetName.equals(fileName)) {
                    return;
                }
                finished[0] = true;
                AndroidUtilities.cancelRunOnUIThread(timeoutRunnable);
                center.removeObserver(holder[0], NotificationCenter.fileLoaded);
                center.removeObserver(holder[0], NotificationCenter.fileLoadFailed);

                if (id == NotificationCenter.fileLoaded) {
                    File loadedFile = args.length > 1 && args[1] instanceof File ? (File) args[1] : null;
                    if (loadedFile == null || !loadedFile.exists()) {
                        loadedFile = KronoAntiDeleteStore.findExistingMediaFile(account, message, KronoAntiDeleteStore.getMaxPreserveMediaBytes());
                    }
                    if (loadedFile != null && loadedFile.exists() && loadedFile.length() > 0) {
                        KronoAntiDeleteStore.attachLatePreservedMedia(account, dialogId, msgId, loadedFile);
                    }
                }
            };
            center.addObserver(holder[0], NotificationCenter.fileLoaded);
            center.addObserver(holder[0], NotificationCenter.fileLoadFailed);
            AndroidUtilities.runOnUIThread(timeoutRunnable, PENDING_WATCH_TIMEOUT_MS);
        });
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
            TLRPC.User user = mc.getUser(dialogId);
            if (user != null && user.bot) {
                return (chatsMask & KronoConfig.ANTI_DELETE_PREFETCH_CHAT_BOTS) != 0;
            }
            return (chatsMask & KronoConfig.ANTI_DELETE_PREFETCH_CHAT_PRIVATE) != 0;
        }
        if (DialogObject.isChatDialog(dialogId)) {
            TLRPC.Chat chat = mc.getChat(-dialogId);
            if (chat != null && ChatObject.isChannel(chat) && !chat.megagroup) {
                if (KronoConfig.antiDeleteExcludeChannels) {
                    return false;
                }
                return (chatsMask & KronoConfig.ANTI_DELETE_PREFETCH_CHAT_CHANNELS) != 0;
            }
            return (chatsMask & KronoConfig.ANTI_DELETE_PREFETCH_CHAT_GROUPS) != 0;
        }
        return false;
    }

    private static String resolveExpectedFileName(TLRPC.Message message) {
        TLRPC.MessageMedia media = MessageObject.getMedia(message);
        if (media instanceof TLRPC.TL_messageMediaDocument && media.document != null) {
            return FileLoader.getAttachFileName(media.document);
        }
        if (media instanceof TLRPC.TL_messageMediaPhoto && media.photo != null && media.photo.sizes != null && !media.photo.sizes.isEmpty()) {
            TLRPC.PhotoSize sizeFull = FileLoader.getClosestPhotoSizeWithSize(media.photo.sizes, AndroidUtilities.getPhotoSize(true), false, null, true);
            if (sizeFull == null) {
                sizeFull = FileLoader.getClosestPhotoSizeWithSize(media.photo.sizes, AndroidUtilities.getPhotoSize());
            }
            if (sizeFull != null) {
                return FileLoader.getAttachFileName(sizeFull);
            }
        }
        return null;
    }
}
