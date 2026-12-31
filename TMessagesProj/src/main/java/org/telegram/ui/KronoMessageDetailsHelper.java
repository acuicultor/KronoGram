package org.telegram.ui;

import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.os.PersistableBundle;
import android.text.TextUtils;
import android.util.TypedValue;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.FileProvider;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.KronoConfig;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Helper for KronoGram message inspection (Details dialog) and copying downloaded photos to clipboard.
 */
public final class KronoMessageDetailsHelper {

    private KronoMessageDetailsHelper() {
    }

    public static void clearClipboardCacheAsync(Context context) {
        if (context == null) {
            return;
        }
        final Context appContext = context.getApplicationContext();
        Utilities.globalQueue.postRunnable(() -> {
            try {
                File clipDir = new File(appContext.getCacheDir(), "krono_clipboard");
                if (clipDir.exists() && clipDir.isDirectory()) {
                    File[] files = clipDir.listFiles();
                    if (files != null) {
                        for (File f : files) {
                            //noinspection ResultOfMethodCallIgnored
                            f.delete();
                        }
                    }
                }
            } catch (Throwable ignore) {
            }
        });
    }

    private static boolean isSensitiveDialog(int account, long dialogId) {
        return dialogId != 0 && (DialogObject.isEncryptedDialog(dialogId)
                || KronoConfig.isDialogOrFolderHidden(account, dialogId)
                || KronoConfig.isDialogLocked(account, dialogId));
    }

    private static void markClipSensitiveIfNeeded(ClipData clip, boolean isSensitive) {
        if (!isSensitive || clip == null) {
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            PersistableBundle extras = new PersistableBundle();
            extras.putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true);
            clip.getDescription().setExtras(extras);
        }
    }

    public static void showMessageDetailsDialog(BaseFragment fragment, int account, MessageObject messageObject, long dialogId) {
        if (fragment == null || fragment.getParentActivity() == null || messageObject == null || messageObject.messageOwner == null) {
            return;
        }
        Context context = fragment.getParentActivity();
        Theme.ResourcesProvider rp = fragment.getResourceProvider();
        TLRPC.Message msg = messageObject.messageOwner;
        Locale appLoc = LocaleController.getInstance().getCurrentLocale();
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", appLoc != null ? appLoc : Locale.getDefault());

        StringBuilder sb = new StringBuilder();
        appendLine(sb, LocaleController.getString(R.string.KronoDetailsMessageId), String.valueOf(msg.id));
        long resolvedDialog = dialogId != 0 ? dialogId : messageObject.getDialogId();
        if (resolvedDialog != 0) {
            appendLine(sb, LocaleController.getString(R.string.KronoDetailsChatId), String.valueOf(resolvedDialog));
        }
        long senderId = messageObject.getFromChatId();
        if (senderId != 0 && senderId != resolvedDialog) {
            appendLine(sb, LocaleController.getString(R.string.KronoDetailsSenderId), String.valueOf(senderId));
        }
        long ageUserId = senderId > 0 ? senderId : (resolvedDialog > 0 ? resolvedDialog : 0);
        if (ageUserId > 0) {
            String approxAge = org.telegram.messenger.KronoAccountAgeHelper.estimateCreationDate(ageUserId);
            if (!TextUtils.isEmpty(approxAge)) {
                appendLine(sb, LocaleController.getString(R.string.KronoDetailsSenderCreated), approxAge);
            }
        }
        if (msg.date > 0) {
            appendLine(sb, LocaleController.getString(R.string.KronoDetailsSentDate), fmt.format(new Date(msg.date * 1000L)));
        }
        if (msg.edit_date > 0) {
            appendLine(sb, LocaleController.getString(R.string.KronoDetailsEditedDate), fmt.format(new Date(msg.edit_date * 1000L)));
        }
        if (msg.reply_to != null && msg.reply_to.reply_to_msg_id > 0) {
            appendLine(sb, LocaleController.getString(R.string.KronoDetailsReplyToId), String.valueOf(msg.reply_to.reply_to_msg_id));
        }
        if (msg.grouped_id != 0) {
            appendLine(sb, LocaleController.getString(R.string.KronoDetailsGroupedId), String.valueOf(msg.grouped_id));
        }
        if (msg.fwd_from != null) {
            String fwdOrigin = null;
            if (msg.fwd_from.from_id != null) {
                long fwdPeerId = DialogObject.getPeerDialogId(msg.fwd_from.from_id);
                if (fwdPeerId != 0) {
                    fwdOrigin = String.valueOf(fwdPeerId);
                }
            }
            if (TextUtils.isEmpty(fwdOrigin) && !TextUtils.isEmpty(msg.fwd_from.from_name)) {
                fwdOrigin = msg.fwd_from.from_name;
            }
            if (!TextUtils.isEmpty(fwdOrigin)) {
                appendLine(sb, LocaleController.getString(R.string.KronoDetailsForwardedFrom), fwdOrigin);
            }
            if (msg.fwd_from.date > 0) {
                appendLine(sb, LocaleController.getString(R.string.KronoDetailsForwardedDate), fmt.format(new Date(msg.fwd_from.date * 1000L)));
            }
        }
        if (msg.views > 0) {
            appendLine(sb, LocaleController.getString(R.string.KronoDetailsViews), String.valueOf(msg.views));
        }
        if (msg.forwards > 0) {
            appendLine(sb, LocaleController.getString(R.string.KronoDetailsForwards), String.valueOf(msg.forwards));
        }

        if (msg.media != null) {
            TLRPC.Document doc = messageObject.getDocument();
            if (doc != null) {
                String fileName = FileLoader.getDocumentFileName(doc);
                if (!TextUtils.isEmpty(fileName)) {
                    appendLine(sb, LocaleController.getString(R.string.KronoDetailsFileName), fileName);
                }
                if (doc.size > 0) {
                    appendLine(sb, LocaleController.getString(R.string.KronoDetailsFileSize), AndroidUtilities.formatFileSize(doc.size));
                }
                if (!TextUtils.isEmpty(doc.mime_type)) {
                    appendLine(sb, LocaleController.getString(R.string.KronoDetailsMimeType), doc.mime_type);
                }
                int w = 0, h = 0;
                double duration = 0;
                String audioMeta = null;
                String videoCodec = null;
                if (doc.attributes != null) {
                    for (TLRPC.DocumentAttribute attr : doc.attributes) {
                        if (attr instanceof TLRPC.TL_documentAttributeVideo) {
                            w = attr.w;
                            h = attr.h;
                            duration = attr.duration;
                            if (!TextUtils.isEmpty(attr.video_codec)) {
                                videoCodec = attr.video_codec;
                            }
                        } else if (attr instanceof TLRPC.TL_documentAttributeImageSize) {
                            if (w == 0) w = attr.w;
                            if (h == 0) h = attr.h;
                        } else if (attr instanceof TLRPC.TL_documentAttributeAudio) {
                            if (duration <= 0) duration = attr.duration;
                            if (!TextUtils.isEmpty(attr.title) || !TextUtils.isEmpty(attr.performer)) {
                                String t = attr.title != null ? attr.title.trim() : "";
                                String p = attr.performer != null ? attr.performer.trim() : "";
                                audioMeta = (!TextUtils.isEmpty(p) && !TextUtils.isEmpty(t)) ? (p + " — " + t) : (!TextUtils.isEmpty(t) ? t : p);
                            }
                        }
                    }
                }
                if (w > 0 && h > 0) {
                    appendLine(sb, LocaleController.getString(R.string.KronoDetailsResolution), w + " × " + h);
                }
                if (duration > 0) {
                    appendLine(sb, LocaleController.getString(R.string.KronoDetailsDuration), AndroidUtilities.formatLongDuration((int) Math.round(duration)));
                }
                if (!TextUtils.isEmpty(videoCodec)) {
                    appendLine(sb, LocaleController.getString(R.string.KronoDetailsCodec), videoCodec);
                }
                if (!TextUtils.isEmpty(audioMeta)) {
                    appendLine(sb, LocaleController.getString(R.string.KronoDetailsAudioTrack), audioMeta);
                }
                if (doc.dc_id > 0) {
                    appendLine(sb, LocaleController.getString(R.string.KronoDetailsDc), "DC" + doc.dc_id);
                }
            } else if (msg.media.photo != null) {
                TLRPC.Photo photo = msg.media.photo;
                TLRPC.PhotoSize best = FileLoader.getClosestPhotoSizeWithSize(photo.sizes, AndroidUtilities.getPhotoSize());
                if (best != null) {
                    if (best.w > 0 && best.h > 0) {
                        appendLine(sb, LocaleController.getString(R.string.KronoDetailsResolution), best.w + " × " + best.h);
                    }
                    if (best.size > 0) {
                        appendLine(sb, LocaleController.getString(R.string.KronoDetailsFileSize), AndroidUtilities.formatFileSize(best.size));
                    }
                }
                if (photo.dc_id > 0) {
                    appendLine(sb, LocaleController.getString(R.string.KronoDetailsDc), "DC" + photo.dc_id);
                }
            }
            try {
                File localFile = FileLoader.getInstance(account).getPathToMessage(msg);
                if (localFile != null && localFile.exists() && localFile.length() > 0) {
                    appendLine(sb, LocaleController.getString(R.string.KronoDetailsLocalPath), localFile.getAbsolutePath());
                }
            } catch (Throwable ignore) {
            }
        }

        final String detailsText = sb.toString().trim();

        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(AndroidUtilities.dp(22), AndroidUtilities.dp(10), AndroidUtilities.dp(22), AndroidUtilities.dp(8));

        TextView tv = new TextView(context);
        tv.setText(detailsText);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        tv.setLineSpacing(AndroidUtilities.dp(4), 1.0f);
        tv.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, rp));
        tv.setTextIsSelectable(true);
        layout.addView(tv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        final boolean isSensitive = isSensitiveDialog(account, resolvedDialog);
        AlertDialog.Builder builder = new AlertDialog.Builder(context, rp);
        builder.setTitle(LocaleController.getString(R.string.KronoMessageDetails));
        builder.setView(layout);
        builder.setNeutralButton(LocaleController.getString(R.string.Copy), (d, w) -> {
            if (isSensitive) {
                ClipboardManager cm = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) {
                    ClipData clip = ClipData.newPlainText("MessageDetails", detailsText);
                    markClipSensitiveIfNeeded(clip, true);
                    cm.setPrimaryClip(clip);
                } else {
                    AndroidUtilities.addToClipboard(detailsText);
                }
            } else {
                AndroidUtilities.addToClipboard(detailsText);
            }
            if (fragment.getParentActivity() != null && fragment.getFragmentView() != null && BulletinFactory.canShowBulletin(fragment)) {
                BulletinFactory.of(fragment).createCopyBulletin(LocaleController.getString(R.string.TextCopied)).show();
            }
        });
        builder.setPositiveButton(LocaleController.getString(R.string.Close), null);
        fragment.showDialog(builder.create());
    }

    private static void appendLine(StringBuilder sb, String label, String value) {
        if (TextUtils.isEmpty(value)) {
            return;
        }
        sb.append(label).append(": ").append(value).append("\n");
    }

    public static boolean canCopyPhoto(int account, MessageObject messageObject) {
        if (messageObject == null || messageObject.messageOwner == null) {
            return false;
        }
        if (!messageObject.isPhoto()) {
            return false;
        }
        try {
            File file = FileLoader.getInstance(account).getPathToMessage(messageObject.messageOwner);
            return file != null && file.exists() && file.length() > 0;
        } catch (Throwable ignore) {
            return false;
        }
    }

    public static void copyPhotoToClipboard(BaseFragment fragment, int account, MessageObject messageObject) {
        if (fragment == null || fragment.getParentActivity() == null || messageObject == null || messageObject.messageOwner == null) {
            return;
        }
        final Context context = fragment.getParentActivity().getApplicationContext();
        Utilities.globalQueue.postRunnable(() -> {
            try {
                File src = FileLoader.getInstance(account).getPathToMessage(messageObject.messageOwner);
                if (src == null || !src.exists() || src.length() == 0) {
                    AndroidUtilities.runOnUIThread(() -> {
                        if (fragment.getParentActivity() != null && fragment.getFragmentView() != null && BulletinFactory.canShowBulletin(fragment)) {
                            BulletinFactory.of(fragment).createSimpleBulletin(R.raw.error, LocaleController.getString(R.string.KronoCopyPhotoNotDownloaded)).show();
                        }
                    });
                    return;
                }
                File clipDir = new File(context.getCacheDir(), "krono_clipboard");
                if (!clipDir.exists()) {
                    clipDir.mkdirs();
                }
                // Keep only the latest copied photo to avoid cache bloat
                File[] oldFiles = clipDir.listFiles();
                if (oldFiles != null) {
                    for (File f : oldFiles) {
                        f.delete();
                    }
                }
                File dst = new File(clipDir, "photo_" + System.currentTimeMillis() + ".jpg");
                try (FileInputStream in = new FileInputStream(src); FileOutputStream out = new FileOutputStream(dst)) {
                    byte[] buf = new byte[16384];
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        out.write(buf, 0, n);
                    }
                }
                final boolean isSensitive = isSensitiveDialog(account, messageObject.getDialogId());
                Uri uri = FileProvider.getUriForFile(context, ApplicationLoader.getApplicationId() + ".provider", dst);
                AndroidUtilities.runOnUIThread(() -> {
                    try {
                        ClipboardManager cm = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
                        if (cm != null) {
                            ClipData clip = ClipData.newUri(context.getContentResolver(), "Image", uri);
                            markClipSensitiveIfNeeded(clip, isSensitive);
                            cm.setPrimaryClip(clip);
                            if (fragment.getParentActivity() != null && fragment.getFragmentView() != null && BulletinFactory.canShowBulletin(fragment)) {
                                BulletinFactory.of(fragment).createCopyBulletin(LocaleController.getString(R.string.KronoPhotoCopied)).show();
                            }
                        }
                    } catch (Throwable e) {
                        FileLog.e(e);
                    }
                });
            } catch (Throwable e) {
                FileLog.e(e);
                AndroidUtilities.runOnUIThread(() -> {
                    if (fragment.getParentActivity() != null && fragment.getFragmentView() != null && BulletinFactory.canShowBulletin(fragment)) {
                        BulletinFactory.of(fragment).createSimpleBulletin(R.raw.error, LocaleController.getString(R.string.ErrorOccurred)).show();
                    }
                });
            }
        });
    }

    public static void clearClipboardCache() {
        try {
            Context ctx = ApplicationLoader.applicationContext;
            if (ctx == null) {
                return;
            }
            File clipDir = new File(ctx.getCacheDir(), "krono_clipboard");
            File[] files = clipDir.listFiles();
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
}
