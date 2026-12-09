package org.telegram.ui.hfx;

import android.content.Context;

import org.telegram.messenger.ChatObject;
import org.telegram.messenger.hfx.HfxSettings;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ChatActivity;

/** "Katta guruhga yuborishdan oldin tasdiq": asks before a message goes to a big group or channel. */
public final class SendGuard {

    private SendGuard() {
    }

    public static int getMembersCount(ChatActivity fragment) {
        if (fragment == null) {
            return 0;
        }
        TLRPC.Chat chat = fragment.getCurrentChat();
        if (chat == null) {
            return 0;
        }
        int count = chat.participants_count;
        TLRPC.ChatFull full = fragment.getCurrentChatInfo();
        if (full != null && full.participants_count > count) {
            count = full.participants_count;
        }
        return count;
    }

    public static boolean needsConfirm(ChatActivity fragment) {
        if (fragment == null || !HfxSettings.sendGuard()) {
            return false;
        }
        if (fragment.isInScheduleMode()) {
            return false;
        }
        TLRPC.Chat chat = fragment.getCurrentChat();
        if (chat == null) {
            return false;
        }
        return getMembersCount(fragment) >= HfxSettings.sendGuardMinMembers();
    }

    public static void confirm(ChatActivity fragment, Runnable onConfirmed) {
        Context context = fragment.getParentActivity();
        if (context == null) {
            onConfirmed.run();
            return;
        }
        TLRPC.Chat chat = fragment.getCurrentChat();
        final boolean channel = ChatObject.isChannelAndNotMegaGroup(chat);
        final String title = chat != null && chat.title != null ? chat.title : "";
        final int members = getMembersCount(fragment);
        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle(channel ? "Kanalga yuborilsinmi?" : "Guruhga yuborilsinmi?");
        builder.setMessage("\"" + title + "\" — " + members + (channel ? " ta obunachi" : " ta a'zo")
                + ". Xabarni haqiqatan shu yerga yubormoqchimisiz?");
        builder.setPositiveButton("Yuborish", (dialog, which) -> onConfirmed.run());
        builder.setNegativeButton("Bekor qilish", null);
        fragment.showDialog(builder.create());
    }
}
