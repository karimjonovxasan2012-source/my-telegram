package org.telegram.messenger.hfx;

import android.content.Context;
import android.content.SharedPreferences;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.UserConfig;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * HasFattohX "Sharpa rejimi" (ghost mode).
 *
 * All decisions are per account. Every check returns false when the master switch is off,
 * so upstream behaviour is untouched unless the user turns ghost mode on.
 *
 * What it can hide (client side only, Telegram server rules still apply):
 *  - read receipts (messages.readHistory / channels.readHistory / readDiscussion / secret chats);
 *    messages are still marked read locally, the server is told later (or never)
 *  - typing / recording / uploading / emoji-interaction statuses
 *  - online status (the client always reports "offline")
 *  - story views (stories.readStories / stories.incrementStoryViews)
 *  - "listened" state of voice and round video messages (never for self-destructing media)
 *  - channel post view counters (messages.getMessagesViews increment=false)
 */
public final class GhostMode {

    public static final String KEY_ENABLED = "enabled";
    public static final String KEY_READ = "read";
    public static final String KEY_TYPING = "typing";
    public static final String KEY_ONLINE = "online";
    public static final String KEY_STORIES = "stories";
    public static final String KEY_CONTENT = "content";
    public static final String KEY_VIEWS = "views";
    private static final String KEY_EXCEPTIONS = "exceptions";
    private static final String KEY_PENDING = "pending_reads";

    private static final CopyOnWriteArrayList<Runnable> listeners = new CopyOnWriteArrayList<>();
    private static final HashMap<Integer, HashMap<String, PendingRead>> pendingCache = new HashMap<>();

    private GhostMode() {
    }

    // ---------------------------------------------------------------- settings

    private static SharedPreferences prefs(int account) {
        return ApplicationLoader.applicationContext.getSharedPreferences("hfx_ghost_" + account, Context.MODE_PRIVATE);
    }

    public static boolean isEnabled(int account) {
        return prefs(account).getBoolean(KEY_ENABLED, false);
    }

    public static boolean getOption(int account, String key) {
        return prefs(account).getBoolean(key, true);
    }

    public static void setOption(int account, String key, boolean value) {
        prefs(account).edit().putBoolean(key, value).apply();
        if (KEY_ONLINE.equals(key)) {
            resetStatus(account);
        }
        notifyChanged();
    }

    /** Turns the master switch on or off. Pending reads are not touched here (see {@link #sendPendingReads}). */
    public static void setEnabled(int account, boolean enabled) {
        prefs(account).edit().putBoolean(KEY_ENABLED, enabled).apply();
        resetStatus(account);
        notifyChanged();
    }

    public static boolean isException(int account, long dialogId) {
        Set<String> set = prefs(account).getStringSet(KEY_EXCEPTIONS, null);
        return set != null && set.contains(String.valueOf(dialogId));
    }

    public static void setException(int account, long dialogId, boolean exception) {
        Set<String> old = prefs(account).getStringSet(KEY_EXCEPTIONS, null);
        HashSet<String> set = old == null ? new HashSet<>() : new HashSet<>(old);
        if (exception) {
            set.add(String.valueOf(dialogId));
        } else {
            set.remove(String.valueOf(dialogId));
        }
        prefs(account).edit().putStringSet(KEY_EXCEPTIONS, set).apply();
        notifyChanged();
    }

    public static ArrayList<Long> getExceptions(int account) {
        ArrayList<Long> result = new ArrayList<>();
        Set<String> set = prefs(account).getStringSet(KEY_EXCEPTIONS, null);
        if (set != null) {
            for (String s : set) {
                try {
                    result.add(Long.parseLong(s));
                } catch (NumberFormatException ignore) {
                }
            }
        }
        return result;
    }

    // ---------------------------------------------------------------- checks used by patched upstream code

    private static boolean active(int account, String key, long dialogId) {
        if (!isEnabled(account) || !getOption(account, key)) {
            return false;
        }
        return dialogId == 0 || !isException(account, dialogId);
    }

    public static boolean blockTyping(int account, long dialogId) {
        return active(account, KEY_TYPING, dialogId);
    }

    public static boolean hideOnline(int account) {
        return active(account, KEY_ONLINE, 0);
    }

    public static boolean blockStoryView(int account, long dialogId) {
        return active(account, KEY_STORIES, dialogId);
    }

    public static boolean blockContentRead(int account, long dialogId) {
        return active(account, KEY_CONTENT, dialogId);
    }

    public static boolean blockChannelViews(int account) {
        return active(account, KEY_VIEWS, 0);
    }

    /**
     * Called from MessagesController.completeReadTask before the read request is sent.
     * Returns true when the request must not be sent; the read is then remembered so the user
     * can send it later when ghost mode is turned off.
     */
    public static boolean interceptRead(int account, long dialogId, long replyId, long monoForumPeerId, int maxId, int maxDate) {
        if (!active(account, KEY_READ, dialogId)) {
            return false;
        }
        synchronized (pendingCache) {
            HashMap<String, PendingRead> map = loadPending(account);
            String key = dialogId + "_" + replyId + "_" + monoForumPeerId;
            PendingRead old = map.get(key);
            if (old == null || old.maxId < maxId || old.maxDate < maxDate) {
                PendingRead p = new PendingRead();
                p.dialogId = dialogId;
                p.replyId = replyId;
                p.monoForumPeerId = monoForumPeerId;
                p.maxId = old == null ? maxId : Math.max(old.maxId, maxId);
                p.maxDate = old == null ? maxDate : Math.max(old.maxDate, maxDate);
                map.put(key, p);
                savePending(account, map);
            }
        }
        return true;
    }

    // ---------------------------------------------------------------- pending reads

    public static final class PendingRead {
        public long dialogId;
        public long replyId;
        public long monoForumPeerId;
        public int maxId;
        public int maxDate;

        String serialize() {
            return dialogId + ":" + replyId + ":" + monoForumPeerId + ":" + maxId + ":" + maxDate;
        }

        static PendingRead parse(String s) {
            String[] parts = s.split(":");
            if (parts.length != 5) {
                return null;
            }
            try {
                PendingRead p = new PendingRead();
                p.dialogId = Long.parseLong(parts[0]);
                p.replyId = Long.parseLong(parts[1]);
                p.monoForumPeerId = Long.parseLong(parts[2]);
                p.maxId = Integer.parseInt(parts[3]);
                p.maxDate = Integer.parseInt(parts[4]);
                return p;
            } catch (NumberFormatException e) {
                return null;
            }
        }
    }

    private static HashMap<String, PendingRead> loadPending(int account) {
        HashMap<String, PendingRead> map = pendingCache.get(account);
        if (map != null) {
            return map;
        }
        map = new HashMap<>();
        Set<String> set = prefs(account).getStringSet(KEY_PENDING, null);
        if (set != null) {
            for (String s : set) {
                PendingRead p = PendingRead.parse(s);
                if (p != null) {
                    map.put(p.dialogId + "_" + p.replyId + "_" + p.monoForumPeerId, p);
                }
            }
        }
        pendingCache.put(account, map);
        return map;
    }

    private static void savePending(int account, HashMap<String, PendingRead> map) {
        HashSet<String> set = new HashSet<>();
        for (PendingRead p : map.values()) {
            set.add(p.serialize());
        }
        prefs(account).edit().putStringSet(KEY_PENDING, set).apply();
    }

    /** Number of chats whose read receipts are being held back. */
    public static int getPendingCount(int account) {
        synchronized (pendingCache) {
            return loadPending(account).size();
        }
    }

    /** Forgets held-back reads without sending them. */
    public static void clearPendingReads(int account) {
        synchronized (pendingCache) {
            HashMap<String, PendingRead> map = loadPending(account);
            map.clear();
            savePending(account, map);
        }
        notifyChanged();
    }

    /**
     * Sends every held-back read receipt now. Must be called with ghost mode (read option) off
     * or for exceptions, otherwise the reads are intercepted again.
     */
    public static void sendPendingReads(int account) {
        ArrayList<PendingRead> list;
        synchronized (pendingCache) {
            HashMap<String, PendingRead> map = loadPending(account);
            list = new ArrayList<>(map.values());
            map.clear();
            savePending(account, map);
        }
        MessagesController controller = MessagesController.getInstance(account);
        for (PendingRead p : list) {
            try {
                controller.hfxSendRead(p.dialogId, p.replyId, p.monoForumPeerId, p.maxId, p.maxDate);
            } catch (Exception e) {
                FileLog.e(e);
            }
        }
        notifyChanged();
    }

    // ---------------------------------------------------------------- misc

    private static void resetStatus(int account) {
        if (account < 0 || account >= UserConfig.MAX_ACCOUNT_COUNT) {
            return;
        }
        try {
            MessagesController.getInstance(account).hfxResetStatus();
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    public static void addListener(Runnable r) {
        listeners.addIfAbsent(r);
    }

    public static void removeListener(Runnable r) {
        listeners.remove(r);
    }

    private static void notifyChanged() {
        AndroidUtilities.runOnUIThread(() -> {
            for (Runnable r : listeners) {
                try {
                    r.run();
                } catch (Exception e) {
                    FileLog.e(e);
                }
            }
        });
    }
}
