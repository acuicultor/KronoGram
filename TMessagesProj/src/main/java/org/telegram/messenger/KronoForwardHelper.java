package org.telegram.messenger;

import org.telegram.tlgen.*;

import android.text.TextUtils;

import org.telegram.tgnet.TLRPC;

import java.util.ArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class KronoForwardHelper {

    private static final Pattern RAW_URL_PATTERN = Pattern.compile(
            "(?i)(?:https?://|www\\.|t\\.me/|telegram\\.me/|telegram\\.dog/)[^\\s<>\"'()\\[\\]{}]+"
    );

    private KronoForwardHelper() {
    }

    public static final class StrippedText {
        public final String text;
        public final ArrayList<TLRPC.MessageEntity> entities;

        public StrippedText(String text, ArrayList<TLRPC.MessageEntity> entities) {
            this.text = text;
            this.entities = entities;
        }
    }

    public static boolean messageHasLinksOrWebPage(MessageObject msg) {
        if (msg == null || msg.messageOwner == null) {
            return false;
        }
        if (msg.messageOwner.media instanceof TLRPC.TL_messageMediaWebPage) {
            return true;
        }
        if (msg.messageOwner.entities != null) {
            for (int i = 0; i < msg.messageOwner.entities.size(); i++) {
                TLRPC.MessageEntity e = msg.messageOwner.entities.get(i);
                if (e instanceof TLRPC.TL_messageEntityUrl || e instanceof TLRPC.TL_messageEntityTextUrl) {
                    return true;
                }
            }
        }
        String raw = msg.messageOwner.message;
        return !TextUtils.isEmpty(raw) && RAW_URL_PATTERN.matcher(raw).find();
    }

    public static StrippedText stripLinks(String source, ArrayList<TLRPC.MessageEntity> sourceEntities) {
        if (TextUtils.isEmpty(source)) {
            return new StrippedText("", new ArrayList<>());
        }
        int len = source.length();
        boolean[] removeMask = new boolean[len];

        if (sourceEntities != null) {
            for (int i = 0; i < sourceEntities.size(); i++) {
                TLRPC.MessageEntity e = sourceEntities.get(i);
                if (e instanceof TLRPC.TL_messageEntityUrl) {
                    int start = Math.max(0, Math.min(len, e.offset));
                    int end = Math.max(start, Math.min(len, e.offset + e.length));
                    for (int k = start; k < end; k++) {
                        removeMask[k] = true;
                    }
                }
            }
        }

        Matcher matcher = RAW_URL_PATTERN.matcher(source);
        while (matcher.find()) {
            int start = Math.max(0, matcher.start());
            int end = Math.min(len, matcher.end());
            for (int k = start; k < end; k++) {
                removeMask[k] = true;
            }
        }

        int[] newIndexMap = new int[len + 1];
        StringBuilder out = new StringBuilder(len);
        boolean lastWasSpace = false;
        for (int i = 0; i < len; i++) {
            newIndexMap[i] = out.length();
            if (removeMask[i]) {
                continue;
            }
            char c = source.charAt(i);
            if (c == ' ' && lastWasSpace) {
                continue;
            }
            out.append(c);
            lastWasSpace = (c == ' ');
        }
        newIndexMap[len] = out.length();

        String rawOut = out.toString();
        int trimStart = 0;
        while (trimStart < rawOut.length() && Character.isWhitespace(rawOut.charAt(trimStart))) {
            trimStart++;
        }
        int trimEnd = rawOut.length();
        while (trimEnd > trimStart && Character.isWhitespace(rawOut.charAt(trimEnd - 1))) {
            trimEnd--;
        }
        String finalOut = rawOut.substring(trimStart, trimEnd);

        ArrayList<TLRPC.MessageEntity> cleanedEntities = new ArrayList<>();
        if (sourceEntities != null && !finalOut.isEmpty()) {
            for (int i = 0; i < sourceEntities.size(); i++) {
                TLRPC.MessageEntity e = sourceEntities.get(i);
                if (e == null || e instanceof TLRPC.TL_messageEntityUrl || e instanceof TLRPC.TL_messageEntityTextUrl) {
                    continue;
                }
                int oldStart = Math.max(0, Math.min(len, e.offset));
                int oldEnd = Math.max(oldStart, Math.min(len, e.offset + e.length));
                int mappedStart = Math.max(0, newIndexMap[oldStart] - trimStart);
                int mappedEnd = Math.min(finalOut.length(), newIndexMap[oldEnd] - trimStart);
                int newLen = mappedEnd - mappedStart;
                if (newLen > 0) {
                    TLRPC.MessageEntity copy = cloneEntity(e, mappedStart, newLen);
                    if (copy != null) {
                        cleanedEntities.add(copy);
                    }
                }
            }
        }
        return new StrippedText(finalOut, cleanedEntities);
    }

    private static TLRPC.MessageEntity cloneEntity(TLRPC.MessageEntity src, int offset, int length) {
        TLRPC.MessageEntity copy = null;
        if (src instanceof TLRPC.TL_messageEntityBold) {
            copy = new TLRPC.TL_messageEntityBold();
        } else if (src instanceof TLRPC.TL_messageEntityItalic) {
            copy = new TLRPC.TL_messageEntityItalic();
        } else if (src instanceof TLRPC.TL_messageEntityUnderline) {
            copy = new TLRPC.TL_messageEntityUnderline();
        } else if (src instanceof TLRPC.TL_messageEntityStrike) {
            copy = new TLRPC.TL_messageEntityStrike();
        } else if (src instanceof TLRPC.TL_messageEntitySpoiler) {
            copy = new TLRPC.TL_messageEntitySpoiler();
        } else if (src instanceof TLRPC.TL_messageEntityCode) {
            copy = new TLRPC.TL_messageEntityCode();
        } else if (src instanceof TLRPC.TL_messageEntityPre) {
            TLRPC.TL_messageEntityPre pre = new TLRPC.TL_messageEntityPre();
            pre.language = ((TLRPC.TL_messageEntityPre) src).language;
            copy = pre;
        } else if (src instanceof TLRPC.TL_messageEntityBlockquote) {
            TLRPC.TL_messageEntityBlockquote bq = new TLRPC.TL_messageEntityBlockquote();
            bq.collapsed = ((TLRPC.TL_messageEntityBlockquote) src).collapsed;
            copy = bq;
        } else if (src instanceof TLRPC.TL_messageEntityCustomEmoji) {
            TLRPC.TL_messageEntityCustomEmoji ce = new TLRPC.TL_messageEntityCustomEmoji();
            ce.document_id = ((TLRPC.TL_messageEntityCustomEmoji) src).document_id;
            ce.document = ((TLRPC.TL_messageEntityCustomEmoji) src).document;
            copy = ce;
        } else if (src instanceof TLRPC.TL_messageEntityMention) {
            copy = new TLRPC.TL_messageEntityMention();
        } else if (src instanceof TLRPC.TL_messageEntityHashtag) {
            copy = new TLRPC.TL_messageEntityHashtag();
        }
        if (copy != null) {
            copy.offset = offset;
            copy.length = length;
        }
        return copy;
    }

    public static int sendForward(
            int currentAccount,
            ArrayList<MessageObject> messages,
            long peer,
            boolean forwardFromMyName,
            boolean hideCaption,
            boolean stripLinks,
            boolean notify,
            int scheduleDate,
            int scheduleRepeatPeriod,
            MessageObject replyToTopMsg,
            int videoTimestamp,
            long payStars,
            long monoForumPeerId,
            MessageSuggestionParams suggestionParams
    ) {
        SendMessagesHelper helper = SendMessagesHelper.getInstance(currentAccount);
        if (messages == null || messages.isEmpty()) {
            return 0;
        }
        if (!stripLinks) {
            return helper.sendMessage(
                    messages,
                    peer,
                    forwardFromMyName,
                    hideCaption,
                    notify,
                    scheduleDate,
                    scheduleRepeatPeriod,
                    replyToTopMsg,
                    videoTimestamp,
                    payStars,
                    monoForumPeerId,
                    suggestionParams
            );
        }

        int lastError = 0;
        ArrayList<MessageObject> passthroughBatch = new ArrayList<>();
        for (int i = 0; i < messages.size(); i++) {
            MessageObject msg = messages.get(i);
            if (msg == null || msg.messageOwner == null) {
                continue;
            }
            boolean hasLinks = messageHasLinksOrWebPage(msg);
            if (!hasLinks) {
                passthroughBatch.add(msg);
                continue;
            }
            if (!passthroughBatch.isEmpty()) {
                int res = helper.sendMessage(
                        new ArrayList<>(passthroughBatch),
                        peer,
                        forwardFromMyName,
                        hideCaption,
                        notify,
                        scheduleDate,
                        scheduleRepeatPeriod,
                        replyToTopMsg,
                        videoTimestamp,
                        payStars,
                        monoForumPeerId,
                        suggestionParams
                );
                if (res != 0) lastError = res;
                passthroughBatch.clear();
            }

            TLRPC.MessageMedia media = msg.messageOwner.media;
            boolean isPureTextOrWebPage = media == null
                    || media instanceof TLRPC.TL_messageMediaEmpty
                    || media instanceof TLRPC.TL_messageMediaWebPage;
            StrippedText stripped = hideCaption && !isPureTextOrWebPage
                    ? new StrippedText("", new ArrayList<>())
                    : stripLinks(msg.messageOwner.message, msg.messageOwner.entities);

            if (isPureTextOrWebPage) {
                if (!TextUtils.isEmpty(stripped.text)) {
                    SendMessagesHelper.SendMessageParams params = SendMessagesHelper.SendMessageParams.of(
                            stripped.text,
                            peer,
                            null,
                            replyToTopMsg,
                            new TLGen_WebPage_webPageEmpty(),
                            false,
                            stripped.entities.isEmpty() ? null : stripped.entities,
                            null,
                            null,
                            notify,
                            scheduleDate,
                            scheduleRepeatPeriod,
                            null,
                            false
                    );
                    params.payStars = payStars;
                    params.monoForumPeer = monoForumPeerId;
                    params.suggestionParams = suggestionParams;
                    helper.sendMessage(params);
                }
            } else if (media instanceof TLRPC.TL_messageMediaPhoto && media.photo instanceof TLRPC.TL_photo) {
                SendMessagesHelper.SendMessageParams params = SendMessagesHelper.SendMessageParams.of(
                        (TLRPC.TL_photo) media.photo,
                        null,
                        peer,
                        null,
                        replyToTopMsg,
                        TextUtils.isEmpty(stripped.text) ? null : stripped.text,
                        stripped.entities.isEmpty() ? null : stripped.entities,
                        null,
                        null,
                        notify,
                        scheduleDate,
                        scheduleRepeatPeriod,
                        0,
                        msg,
                        false,
                        media.spoiler
                );
                params.payStars = payStars;
                params.monoForumPeer = monoForumPeerId;
                params.suggestionParams = suggestionParams;
                helper.sendMessage(params);
            } else if (media instanceof TLRPC.TL_messageMediaDocument && media.document instanceof TLRPC.TL_document) {
                SendMessagesHelper.SendMessageParams params = SendMessagesHelper.SendMessageParams.of(
                        (TLRPC.TL_document) media.document,
                        null,
                        null,
                        peer,
                        null,
                        replyToTopMsg,
                        TextUtils.isEmpty(stripped.text) ? null : stripped.text,
                        stripped.entities.isEmpty() ? null : stripped.entities,
                        null,
                        null,
                        notify,
                        scheduleDate,
                        scheduleRepeatPeriod,
                        0,
                        msg,
                        null,
                        false,
                        media.spoiler
                );
                params.payStars = payStars;
                params.monoForumPeer = monoForumPeerId;
                params.suggestionParams = suggestionParams;
                helper.sendMessage(params);
            } else {
                passthroughBatch.add(msg);
            }
        }

        if (!passthroughBatch.isEmpty()) {
            int res = helper.sendMessage(
                    passthroughBatch,
                    peer,
                    forwardFromMyName,
                    hideCaption,
                    notify,
                    scheduleDate,
                    scheduleRepeatPeriod,
                    replyToTopMsg,
                    videoTimestamp,
                    payStars,
                    monoForumPeerId,
                    suggestionParams
            );
            if (res != 0) lastError = res;
        }
        return lastError;
    }
}
