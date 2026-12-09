package org.telegram.ui.hfx;

import android.text.TextUtils;

import org.telegram.messenger.ChatObject;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.Components.AlertsCreator;
import org.telegram.ui.Components.BulletinFactory;

import java.util.ArrayList;

/**
 * "Message Reminder": the chosen message is forwarded to Saved Messages as a scheduled message.
 * Telegram itself then shows a reminder notification at that time, on every device of the account.
 * For chats that forbid forwarding, a scheduled note with the text and a link is sent instead.
 */
public final class MessageReminder {

    private MessageReminder() {
    }

    public static boolean canRemind(MessageObject message) {
        return message != null && message.getId() > 0 && !message.scheduled && message.messageOwner != null
                && message.messageOwner.action == null;
    }

    public static void pick(ChatActivity fragment, MessageObject message, MessageObject.GroupedMessages group) {
        if (fragment == null || fragment.getParentActivity() == null || !canRemind(message)) {
            return;
        }
        final int account = fragment.getCurrentAccount();
        final long selfId = UserConfig.getInstance(account).getClientUserId();
        final ArrayList<MessageObject> messages = new ArrayList<>();
        if (group != null && group.messages != null && !group.messages.isEmpty()) {
            messages.addAll(group.messages);
        } else {
            messages.add(message);
        }
        AlertsCreator.createScheduleDatePickerDialog(fragment.getParentActivity(), selfId, (notify, scheduleDate, scheduleRepeatPeriod) -> {
            if (scheduleDate <= 0) {
                return;
            }
            send(fragment, account, selfId, message, messages, scheduleDate);
        });
    }

    private static void send(ChatActivity fragment, int account, long selfId, MessageObject message, ArrayList<MessageObject> messages, int scheduleDate) {
        final MessagesController controller = MessagesController.getInstance(account);
        final TLRPC.Chat chat = fragment.getCurrentChat();
        final boolean noForwards = message.messageOwner.noforwards || (chat != null && controller.isChatNoForwards(chat));
        if (!noForwards) {
            SendMessagesHelper.getInstance(account).sendMessage(messages, selfId, false, false, true, scheduleDate, 0);
        } else {
            StringBuilder text = new StringBuilder("⏰ Eslatma");
            String from = chatTitle(fragment);
            if (!TextUtils.isEmpty(from)) {
                text.append(" — ").append(from);
            }
            CharSequence body = message.messageText;
            if (!TextUtils.isEmpty(body)) {
                String s = body.toString();
                if (s.length() > 500) {
                    s = s.substring(0, 500) + "…";
                }
                text.append("\n\n").append(s);
            }
            String link = messageLink(chat, message);
            if (link != null) {
                text.append("\n\n").append(link);
            }
            SendMessagesHelper.SendMessageParams params = SendMessagesHelper.SendMessageParams.of(text.toString(), selfId);
            params.scheduleDate = scheduleDate;
            SendMessagesHelper.getInstance(account).sendMessage(params);
        }
        try {
            BulletinFactory.of(fragment).createSimpleBulletin(R.raw.info, "⏰ Eslatma qo'yildi",
                    "Belgilangan vaqtda \"Saqlangan xabarlar\"ga keladi").show();
        } catch (Exception ignore) {
        }
    }

    private static String chatTitle(ChatActivity fragment) {
        TLRPC.Chat chat = fragment.getCurrentChat();
        if (chat != null) {
            return chat.title;
        }
        TLRPC.User user = fragment.getCurrentUser();
        if (user != null) {
            return UserObject.getUserName(user);
        }
        return null;
    }

    private static String messageLink(TLRPC.Chat chat, MessageObject message) {
        if (chat == null || !ChatObject.isChannel(chat)) {
            return null;
        }
        String username = ChatObject.getPublicUsername(chat);
        if (!TextUtils.isEmpty(username)) {
            return "https://t.me/" + username + "/" + message.getId();
        }
        return "https://t.me/c/" + chat.id + "/" + message.getId();
    }
}
