package org.telegram.messenger;

import android.text.TextUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class FolderIconHelper {

    public static class IconOption {
        public final String emoticon;
        public final int resId;
        public final int labelRes;

        public IconOption(String emoticon, int resId, int labelRes) {
            this.emoticon = emoticon;
            this.resId = resId;
            this.labelRes = labelRes;
        }

        public String getLabel() {
            return LocaleController.getString(labelRes);
        }
    }

    public static final List<IconOption> FOLDER_ICONS = new ArrayList<>();
    private static final Map<String, Integer> EMOTICON_TO_RES = new HashMap<>();
    private static final Map<String, Integer> EMOTICON_TO_LABEL_RES = new HashMap<>();

    static {
        addOption("📁", R.drawable.msg_folders, R.string.KronoFolderIconFolder);
        addOption("💬", R.drawable.msg_discuss, R.string.KronoFolderIconChats);
        addOption("👤", R.drawable.msg_folders_private, R.string.KronoFolderIconPrivate);
        addOption("👥", R.drawable.msg_folders_groups, R.string.KronoFolderIconGroups);
        addOption("📢", R.drawable.msg_folders_channels, R.string.KronoFolderIconChannels);
        addOption("🤖", R.drawable.msg_folders_bots, R.string.KronoFolderIconBots);
        addOption("✅", R.drawable.msg_folders_read, R.string.KronoFolderIconUnread);
        addOption("🔕", R.drawable.msg_folders_muted, R.string.KronoFolderIconMuted);
        addOption("📦", R.drawable.msg_folders_archive, R.string.KronoFolderIconArchived);
        addOption("⭐", R.drawable.msg_fave, R.string.KronoFavoritesFolderName);
        addOption("🏠", R.drawable.msg_home, R.string.KronoFolderIconHome);
        addOption("💼", R.drawable.msg_work, R.string.KronoFolderIconWork);
        addOption("📌", R.drawable.msg_pin, R.string.KronoFolderIconPinned);
        addOption("🔒", R.drawable.msg_secret, R.string.KronoFolderIconSecret);
        addOption("🎭", R.drawable.msg_mask, R.string.KronoFolderIconPersonal);
        addOption("🙋", R.drawable.msg_folders_requests, R.string.KronoFolderIconRequests);

        // Common Telegram / Desktop folder emoticon aliases
        addAlias("🗂️", R.drawable.msg_folders);
        addAlias("🗂", R.drawable.msg_folders);
        addAlias("📂", R.drawable.msg_folders);
        addAlias("🗨️", R.drawable.msg_discuss);
        addAlias("🗨", R.drawable.msg_discuss);
        addAlias("💭", R.drawable.msg_discuss);
        addAlias("👨", R.drawable.msg_folders_private);
        addAlias("👩", R.drawable.msg_folders_private);
        addAlias("🧑", R.drawable.msg_folders_private);
        addAlias("👪", R.drawable.msg_folders_groups);
        addAlias("👨‍👩‍👧‍👦", R.drawable.msg_folders_groups);
        addAlias("📣", R.drawable.msg_folders_channels);
        addAlias("🔊", R.drawable.msg_folders_channels);
        addAlias("👾", R.drawable.msg_folders_bots);
        addAlias("✔", R.drawable.msg_folders_read);
        addAlias("✔️", R.drawable.msg_folders_read);
        addAlias("☑", R.drawable.msg_folders_read);
        addAlias("☑️", R.drawable.msg_folders_read);
        addAlias("🔇", R.drawable.msg_folders_muted);
        addAlias("❤", R.drawable.msg_fave);
        addAlias("❤️", R.drawable.msg_fave);
        addAlias("🌟", R.drawable.msg_fave);
        addAlias("🔥", R.drawable.msg_fave);
        addAlias("🏡", R.drawable.msg_home);
        addAlias("🏢", R.drawable.msg_work);
        addAlias("📍", R.drawable.msg_pin);
        addAlias("🔐", R.drawable.msg_secret);
        addAlias("🔑", R.drawable.msg_secret);
        addAlias("😎", R.drawable.msg_mask);
        addAlias("🎮", R.drawable.msg_mask);
        addAlias("🤝", R.drawable.msg_folders_requests);
    }

    private static void addOption(String emoticon, int resId, int labelRes) {
        FOLDER_ICONS.add(new IconOption(emoticon, resId, labelRes));
        EMOTICON_TO_RES.put(emoticon, resId);
        EMOTICON_TO_RES.put(stripVariation(emoticon), resId);
        EMOTICON_TO_LABEL_RES.put(emoticon, labelRes);
        EMOTICON_TO_LABEL_RES.put(stripVariation(emoticon), labelRes);
    }

    private static void addAlias(String emoticon, int resId) {
        EMOTICON_TO_RES.put(emoticon, resId);
        EMOTICON_TO_RES.put(stripVariation(emoticon), resId);
    }

    private static String stripVariation(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("\uFE0F", "");
    }

    public static String getDefaultEmoticonForFlags(int flags) {
        boolean contacts = (flags & MessagesController.DIALOG_FILTER_FLAG_CONTACTS) != 0;
        boolean nonContacts = (flags & MessagesController.DIALOG_FILTER_FLAG_NON_CONTACTS) != 0;
        boolean groups = (flags & MessagesController.DIALOG_FILTER_FLAG_GROUPS) != 0;
        boolean channels = (flags & MessagesController.DIALOG_FILTER_FLAG_CHANNELS) != 0;
        boolean bots = (flags & MessagesController.DIALOG_FILTER_FLAG_BOTS) != 0;

        if ((contacts || nonContacts) && !groups && !channels && !bots) {
            return "👤";
        }
        if (groups && !contacts && !nonContacts && !channels && !bots) {
            return "👥";
        }
        if (channels && !contacts && !nonContacts && !groups && !bots) {
            return "📢";
        }
        if (bots && !contacts && !nonContacts && !groups && !channels) {
            return "🤖";
        }
        if ((flags & MessagesController.DIALOG_FILTER_FLAG_EXCLUDE_READ) != 0) {
            return "✅";
        }
        if ((flags & MessagesController.DIALOG_FILTER_FLAG_EXCLUDE_MUTED) != 0) {
            return "🔕";
        }
        if ((flags & MessagesController.DIALOG_FILTER_FLAG_EXCLUDE_ARCHIVED) != 0) {
            return "📦";
        }
        return "📁";
    }

    public static int getIconResId(String emoticon, int flags, boolean isDefault) {
        if (isDefault) {
            return R.drawable.msg_discuss;
        }
        if (!TextUtils.isEmpty(emoticon)) {
            Integer res = EMOTICON_TO_RES.get(emoticon);
            if (res == null) {
                res = EMOTICON_TO_RES.get(stripVariation(emoticon));
            }
            if (res != null) {
                return res;
            }
        }
        String fallback = getDefaultEmoticonForFlags(flags);
        Integer res = EMOTICON_TO_RES.get(fallback);
        return res != null ? res : R.drawable.msg_folders;
    }

    public static int getTabIconResId(int currentAccount, MessagesController.DialogFilter filter, boolean isDefault) {
        if (isDefault || filter == null || filter.isDefault()) {
            return R.drawable.msg_discuss;
        }
        String custom = KronoConfig.getFilterCustomIcon(currentAccount, filter.id);
        String emoticon = !TextUtils.isEmpty(custom) ? custom : filter.emoticon;
        return getIconResId(emoticon, filter.flags, false);
    }

    public static String getLabelForEmoticon(String emoticon) {
        if (TextUtils.isEmpty(emoticon)) {
            return LocaleController.getString(R.string.KronoFolderIconAuto);
        }
        Integer labelRes = EMOTICON_TO_LABEL_RES.get(emoticon);
        if (labelRes == null) {
            labelRes = EMOTICON_TO_LABEL_RES.get(stripVariation(emoticon));
        }
        return labelRes != null ? LocaleController.getString(labelRes) : emoticon;
    }
}
