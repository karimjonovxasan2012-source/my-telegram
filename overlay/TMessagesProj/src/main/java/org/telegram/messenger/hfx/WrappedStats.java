package org.telegram.messenger.hfx;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.DispatchQueue;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * "Telegram Wrapped": yearly statistics computed from the account's own history on the server.
 *
 * Exact numbers: messages per chat (sent / received), calls (count, duration, video), media counts.
 * Estimated numbers: time spent writing (sessions built from message timestamps of the top chats,
 * extrapolated to all messages), activity by hour / weekday / month, reply speed.
 * Everything is computed on the phone; nothing is sent anywhere except normal Telegram API requests.
 */
public final class WrappedStats {

    public interface Listener {
        void onProgress(float progress, String stage);

        void onDone(Result result);

        void onError(String error);
    }

    public static final class Person {
        public long dialogId;
        public String name;
        public int sent;
        public int received;
        public int calls;
        public int callSeconds;
        public long writeSeconds; // estimated
        public int avgReplySeconds; // -1 unknown

        public int total() {
            return sent + received;
        }

        JSONObject toJson() throws Exception {
            JSONObject o = new JSONObject();
            o.put("d", dialogId);
            o.put("n", name == null ? "" : name);
            o.put("s", sent);
            o.put("r", received);
            o.put("c", calls);
            o.put("cs", callSeconds);
            o.put("w", writeSeconds);
            o.put("ar", avgReplySeconds);
            return o;
        }

        static Person fromJson(JSONObject o) {
            Person p = new Person();
            p.dialogId = o.optLong("d");
            p.name = o.optString("n");
            p.sent = o.optInt("s");
            p.received = o.optInt("r");
            p.calls = o.optInt("c");
            p.callSeconds = o.optInt("cs");
            p.writeSeconds = o.optLong("w");
            p.avgReplySeconds = o.optInt("ar", -1);
            return p;
        }
    }

    public static final class Result {
        public int year;
        public long computedAt;
        public int sentMessages;
        public int receivedMessages; // private chats only
        public int groupMessagesSent;
        public int calls;
        public int videoCalls;
        public int missedCalls;
        public int callSeconds;
        public int longestCallSeconds;
        public String longestCallWith;
        public int voiceMessages;
        public int roundMessages;
        public int photos;
        public int videos;
        public long estimatedWriteSeconds;
        public int[] byHour = new int[24];
        public int[] byWeekday = new int[7]; // 0 = Monday
        public int[] byMonth = new int[12];
        public String busiestDay; // "12.03"
        public int busiestDayCount;
        public String topEmoji;
        public int topEmojiCount;
        public ArrayList<Person> top = new ArrayList<>();
        public int chatsCount;

        public String toJson() {
            try {
                JSONObject o = new JSONObject();
                o.put("year", year);
                o.put("at", computedAt);
                o.put("sent", sentMessages);
                o.put("recv", receivedMessages);
                o.put("gsent", groupMessagesSent);
                o.put("calls", calls);
                o.put("vcalls", videoCalls);
                o.put("mcalls", missedCalls);
                o.put("csec", callSeconds);
                o.put("lcsec", longestCallSeconds);
                o.put("lcw", longestCallWith == null ? "" : longestCallWith);
                o.put("voice", voiceMessages);
                o.put("round", roundMessages);
                o.put("photos", photos);
                o.put("videos", videos);
                o.put("write", estimatedWriteSeconds);
                o.put("hour", toArray(byHour));
                o.put("wday", toArray(byWeekday));
                o.put("month", toArray(byMonth));
                o.put("bday", busiestDay == null ? "" : busiestDay);
                o.put("bdayc", busiestDayCount);
                o.put("emoji", topEmoji == null ? "" : topEmoji);
                o.put("emojic", topEmojiCount);
                o.put("chats", chatsCount);
                JSONArray t = new JSONArray();
                for (Person p : top) {
                    t.put(p.toJson());
                }
                o.put("top", t);
                return o.toString();
            } catch (Exception e) {
                FileLog.e(e);
                return null;
            }
        }

        public static Result fromJson(String s) {
            if (s == null) {
                return null;
            }
            try {
                JSONObject o = new JSONObject(s);
                Result r = new Result();
                r.year = o.optInt("year");
                r.computedAt = o.optLong("at");
                r.sentMessages = o.optInt("sent");
                r.receivedMessages = o.optInt("recv");
                r.groupMessagesSent = o.optInt("gsent");
                r.calls = o.optInt("calls");
                r.videoCalls = o.optInt("vcalls");
                r.missedCalls = o.optInt("mcalls");
                r.callSeconds = o.optInt("csec");
                r.longestCallSeconds = o.optInt("lcsec");
                r.longestCallWith = o.optString("lcw");
                r.voiceMessages = o.optInt("voice");
                r.roundMessages = o.optInt("round");
                r.photos = o.optInt("photos");
                r.videos = o.optInt("videos");
                r.estimatedWriteSeconds = o.optLong("write");
                fromArray(o.optJSONArray("hour"), r.byHour);
                fromArray(o.optJSONArray("wday"), r.byWeekday);
                fromArray(o.optJSONArray("month"), r.byMonth);
                r.busiestDay = o.optString("bday");
                r.busiestDayCount = o.optInt("bdayc");
                r.topEmoji = o.optString("emoji");
                r.topEmojiCount = o.optInt("emojic");
                r.chatsCount = o.optInt("chats");
                JSONArray t = o.optJSONArray("top");
                if (t != null) {
                    for (int i = 0; i < t.length(); i++) {
                        r.top.add(Person.fromJson(t.getJSONObject(i)));
                    }
                }
                return r;
            } catch (Exception e) {
                FileLog.e(e);
                return null;
            }
        }

        private static JSONArray toArray(int[] a) {
            JSONArray arr = new JSONArray();
            for (int v : a) {
                arr.put(v);
            }
            return arr;
        }

        private static void fromArray(JSONArray arr, int[] out) {
            if (arr == null) {
                return;
            }
            for (int i = 0; i < out.length && i < arr.length(); i++) {
                out[i] = arr.optInt(i);
            }
        }
    }

    // ------------------------------------------------------------------ cache

    private static SharedPreferences prefs(int account) {
        return ApplicationLoader.applicationContext.getSharedPreferences("hfx_wrapped_" + account, Context.MODE_PRIVATE);
    }

    public static Result getCached(int account) {
        Result r = Result.fromJson(prefs(account).getString("result", null));
        if (r != null && r.year != Calendar.getInstance().get(Calendar.YEAR)) {
            return null;
        }
        return r;
    }

    private static void saveCached(int account, Result r) {
        String json = r.toJson();
        if (json != null) {
            prefs(account).edit().putString("result", json).apply();
        }
    }

    // ------------------------------------------------------------------ engine

    private static final int MAX_DIALOGS = 120;
    private static final int TOP_SAMPLE_CHATS = 6;
    private static final int SAMPLE_PAGES_PER_CHAT = 15; // x100 messages
    private static final long REQUEST_GAP_MS = 120;

    private static DispatchQueue queue;
    private static volatile boolean running;
    private static volatile boolean cancelled;

    public static boolean isRunning() {
        return running;
    }

    public static void cancel() {
        cancelled = true;
    }

    public static void compute(int account, Listener listener) {
        if (running) {
            return;
        }
        running = true;
        cancelled = false;
        if (queue == null) {
            queue = new DispatchQueue("hfxWrapped");
        }
        // dialogs must be read on the UI thread
        AndroidUtilities.runOnUIThread(() -> {
            ArrayList<TLRPC.Dialog> all = new ArrayList<>(MessagesController.getInstance(account).getAllDialogs());
            queue.postRunnable(() -> new Job(account, all, listener).start());
        });
    }

    private static final class Job {
        final int account;
        final ArrayList<TLRPC.Dialog> dialogs;
        final Listener listener;
        final Result result = new Result();
        final int yearStart;
        final int now;
        final long selfId;
        final HashMap<Long, Person> people = new HashMap<>();
        final ArrayList<Long> privateChats = new ArrayList<>();
        final ArrayList<Long> groupChats = new ArrayList<>();
        final HashMap<String, Integer> dayCounts = new HashMap<>();
        final HashMap<String, Integer> emojiCounts = new HashMap<>();
        int sampledMessages;
        long sampledWriteSeconds;
        int totalSteps = 1;
        int doneSteps;

        Job(int account, ArrayList<TLRPC.Dialog> dialogs, Listener listener) {
            this.account = account;
            this.dialogs = dialogs;
            this.listener = listener;
            Calendar c = Calendar.getInstance();
            result.year = c.get(Calendar.YEAR);
            c.set(c.get(Calendar.YEAR), Calendar.JANUARY, 1, 0, 0, 0);
            c.set(Calendar.MILLISECOND, 0);
            yearStart = (int) (c.getTimeInMillis() / 1000);
            now = ConnectionsManager.getInstance(account).getCurrentTime();
            selfId = UserConfig.getInstance(account).getClientUserId();
        }

        void start() {
            for (TLRPC.Dialog d : dialogs) {
                if (d == null || d.id == selfId || d.last_message_date < yearStart) {
                    continue;
                }
                if (DialogObject.isEncryptedDialog(d.id)) {
                    continue;
                }
                if (DialogObject.isUserDialog(d.id)) {
                    TLRPC.User user = MessagesController.getInstance(account).getUser(d.id);
                    if (user == null || UserObject.isBot(user) || user.support || UserObject.isReplyUser(user) || UserObject.isService(d.id)) {
                        continue;
                    }
                    if (privateChats.size() < MAX_DIALOGS) {
                        privateChats.add(d.id);
                    }
                } else {
                    TLRPC.Chat chat = MessagesController.getInstance(account).getChat(-d.id);
                    if (chat == null || (org.telegram.messenger.ChatObject.isChannelAndNotMegaGroup(chat) && !chat.creator)) {
                        continue;
                    }
                    if (groupChats.size() < MAX_DIALOGS / 2) {
                        groupChats.add(d.id);
                    }
                }
            }
            result.chatsCount = privateChats.size() + groupChats.size();
            // steps: calls + 4 media + 2 per private chat + 1 per group + sample chats
            totalSteps = 1 + 4 + privateChats.size() * 2 + groupChats.size() + TOP_SAMPLE_CHATS * SAMPLE_PAGES_PER_CHAT / 3;
            loadCalls(0);
        }

        // -------------------------------------------------- helpers

        void progress(String stage) {
            doneSteps++;
            final float p = Math.min(0.99f, doneSteps / (float) Math.max(1, totalSteps));
            AndroidUtilities.runOnUIThread(() -> listener.onProgress(p, stage));
        }

        void fail(String error) {
            running = false;
            AndroidUtilities.runOnUIThread(() -> listener.onError(error));
        }

        interface OnResponse {
            void run(TLObject response);
        }

        /** Sends a request with flood-wait handling; continues on the stats queue. */
        void request(TLObject req, OnResponse onResponse) {
            if (cancelled) {
                running = false;
                return;
            }
            ConnectionsManager.getInstance(account).sendRequest(req, (response, error) -> queue.postRunnable(() -> {
                if (cancelled) {
                    running = false;
                    return;
                }
                if (error != null && error.text != null && error.text.startsWith("FLOOD_WAIT_")) {
                    int seconds = 5;
                    try {
                        seconds = Integer.parseInt(error.text.substring("FLOOD_WAIT_".length()));
                    } catch (Exception ignore) {
                    }
                    if (seconds > 120) {
                        fail("Telegram juda ko'p so'rov sababli " + seconds + " soniya kutishni so'radi. Keyinroq urinib ko'ring.");
                        return;
                    }
                    queue.postRunnable(() -> request(req, onResponse), seconds * 1000L + 500);
                    return;
                }
                if (response instanceof TLRPC.messages_Messages) {
                    TLRPC.messages_Messages res = (TLRPC.messages_Messages) response;
                    AndroidUtilities.runOnUIThread(() -> {
                        MessagesController.getInstance(account).putUsers(res.users, false);
                        MessagesController.getInstance(account).putChats(res.chats, false);
                    });
                }
                final TLObject r = error == null ? response : null;
                queue.postRunnable(() -> onResponse.run(r), REQUEST_GAP_MS);
            }));
        }

        static int countOf(TLObject response) {
            if (response instanceof TLRPC.messages_Messages) {
                TLRPC.messages_Messages res = (TLRPC.messages_Messages) response;
                if (res instanceof TLRPC.TL_messages_messages) {
                    return res.messages.size();
                }
                return Math.max(res.count, res.messages.size());
            }
            return 0;
        }

        Person person(long dialogId) {
            Person p = people.get(dialogId);
            if (p == null) {
                p = new Person();
                p.dialogId = dialogId;
                p.avgReplySeconds = -1;
                TLRPC.User user = MessagesController.getInstance(account).getUser(dialogId);
                p.name = user != null ? UserObject.getUserName(user) : String.valueOf(dialogId);
                people.put(dialogId, p);
            }
            return p;
        }

        TLRPC.TL_messages_search search(long dialogId, TLRPC.MessagesFilter filter, boolean fromSelf, int limit, int offsetId) {
            TLRPC.TL_messages_search req = new TLRPC.TL_messages_search();
            req.peer = dialogId == 0 ? new TLRPC.TL_inputPeerEmpty() : MessagesController.getInstance(account).getInputPeer(dialogId);
            req.q = "";
            req.filter = filter;
            req.min_date = yearStart;
            req.max_date = now + 60;
            req.limit = limit;
            req.offset_id = offsetId;
            if (fromSelf) {
                req.from_id = new TLRPC.TL_inputPeerSelf();
            }
            return req;
        }

        // -------------------------------------------------- 1. calls

        void loadCalls(int offsetId) {
            TLRPC.TL_inputMessagesFilterPhoneCalls filter = new TLRPC.TL_inputMessagesFilterPhoneCalls();
            request(search(0, filter, false, 100, offsetId), response -> {
                if (!(response instanceof TLRPC.messages_Messages)) {
                    progress("Qo'ng'iroqlar");
                    loadMedia(0);
                    return;
                }
                TLRPC.messages_Messages res = (TLRPC.messages_Messages) response;
                int minId = 0;
                for (TLRPC.Message m : res.messages) {
                    minId = minId == 0 ? m.id : Math.min(minId, m.id);
                    if (m.date < yearStart || !(m.action instanceof TLRPC.TL_messageActionPhoneCall)) {
                        continue;
                    }
                    TLRPC.TL_messageActionPhoneCall call = (TLRPC.TL_messageActionPhoneCall) m.action;
                    long dialogId = MessageObject.getDialogId(m);
                    boolean missed = call.reason instanceof TLRPC.TL_phoneCallDiscardReasonMissed
                            || call.reason instanceof TLRPC.TL_phoneCallDiscardReasonBusy;
                    if (missed && !m.out) {
                        result.missedCalls++;
                    }
                    if (call.duration <= 0) {
                        continue;
                    }
                    result.calls++;
                    if (call.video) {
                        result.videoCalls++;
                    }
                    result.callSeconds += call.duration;
                    Person p = person(dialogId);
                    p.calls++;
                    p.callSeconds += call.duration;
                    if (call.duration > result.longestCallSeconds) {
                        result.longestCallSeconds = call.duration;
                        result.longestCallWith = p.name;
                    }
                    addActivity(m.date, 1);
                }
                boolean more = res.messages.size() >= 100 && minId > 0 && !(res instanceof TLRPC.TL_messages_messages);
                if (more) {
                    loadCalls(minId);
                } else {
                    progress("Qo'ng'iroqlar");
                    loadMedia(0);
                }
            });
        }

        // -------------------------------------------------- 2. media counts (all chats)

        void loadMedia(int index) {
            if (index >= 4) {
                loadPrivate(0);
                return;
            }
            TLRPC.MessagesFilter filter;
            switch (index) {
                case 0:
                    filter = new TLRPC.TL_inputMessagesFilterVoice();
                    break;
                case 1:
                    filter = new TLRPC.TL_inputMessagesFilterRoundVideo();
                    break;
                case 2:
                    filter = new TLRPC.TL_inputMessagesFilterPhotos();
                    break;
                default:
                    filter = new TLRPC.TL_inputMessagesFilterVideo();
                    break;
            }
            TLRPC.TL_messages_search req = search(0, filter, true, 1, 0);
            request(req, response -> {
                int c = countOf(response);
                switch (index) {
                    case 0:
                        result.voiceMessages = c;
                        break;
                    case 1:
                        result.roundMessages = c;
                        break;
                    case 2:
                        result.photos = c;
                        break;
                    default:
                        result.videos = c;
                        break;
                }
                progress("Media");
                loadMedia(index + 1);
            });
        }

        // -------------------------------------------------- 3. per private chat: total and sent

        void loadPrivate(int index) {
            if (index >= privateChats.size()) {
                loadGroups(0);
                return;
            }
            long dialogId = privateChats.get(index);
            request(search(dialogId, new TLRPC.TL_inputMessagesFilterEmpty(), false, 1, 0), totalResponse -> {
                int total = countOf(totalResponse);
                progress("Suhbatlar");
                request(search(dialogId, new TLRPC.TL_inputMessagesFilterEmpty(), true, 1, 0), sentResponse -> {
                    int sent = Math.min(total, countOf(sentResponse));
                    Person p = person(dialogId);
                    p.sent = sent;
                    p.received = Math.max(0, total - sent);
                    result.sentMessages += sent;
                    result.receivedMessages += p.received;
                    progress("Suhbatlar");
                    loadPrivate(index + 1);
                });
            });
        }

        void loadGroups(int index) {
            if (index >= groupChats.size()) {
                startSampling();
                return;
            }
            long dialogId = groupChats.get(index);
            request(search(dialogId, new TLRPC.TL_inputMessagesFilterEmpty(), true, 1, 0), response -> {
                int sent = countOf(response);
                result.groupMessagesSent += sent;
                result.sentMessages += sent;
                progress("Guruhlar");
                loadGroups(index + 1);
            });
        }

        // -------------------------------------------------- 4. sampling top chats for time patterns

        final ArrayList<Long> sampleChats = new ArrayList<>();

        void startSampling() {
            ArrayList<Person> sorted = new ArrayList<>(people.values());
            Collections.sort(sorted, (a, b) -> Integer.compare(b.total(), a.total()));
            for (Person p : sorted) {
                if (p.total() <= 0) {
                    continue;
                }
                sampleChats.add(p.dialogId);
                if (sampleChats.size() >= TOP_SAMPLE_CHATS) {
                    break;
                }
            }
            sampleChat(0, 0, 0, new ArrayList<>());
        }

        void sampleChat(int chatIndex, int page, int offsetId, ArrayList<TLRPC.Message> collected) {
            if (chatIndex >= sampleChats.size()) {
                finish();
                return;
            }
            long dialogId = sampleChats.get(chatIndex);
            request(search(dialogId, new TLRPC.TL_inputMessagesFilterEmpty(), false, 100, offsetId), response -> {
                int minId = 0;
                boolean more = false;
                if (response instanceof TLRPC.messages_Messages) {
                    TLRPC.messages_Messages res = (TLRPC.messages_Messages) response;
                    for (TLRPC.Message m : res.messages) {
                        minId = minId == 0 ? m.id : Math.min(minId, m.id);
                        if (m.date >= yearStart && m.action == null) {
                            collected.add(m);
                        }
                    }
                    more = res.messages.size() >= 100 && minId > 0 && !(res instanceof TLRPC.TL_messages_messages);
                }
                if (page % 3 == 0) {
                    progress("Faollik vaqtlari");
                }
                if (more && page + 1 < SAMPLE_PAGES_PER_CHAT) {
                    sampleChat(chatIndex, page + 1, minId, collected);
                } else {
                    analyzeChat(dialogId, collected);
                    sampleChat(chatIndex + 1, 0, 0, new ArrayList<>());
                }
            });
        }

        void analyzeChat(long dialogId, ArrayList<TLRPC.Message> messages) {
            if (messages.isEmpty()) {
                return;
            }
            Collections.sort(messages, (a, b) -> Integer.compare(a.date, b.date));
            Person p = person(dialogId);
            long sessionSeconds = 0;
            int sessionStart = messages.get(0).date;
            int last = sessionStart;
            long replySum = 0;
            int replies = 0;
            int lastIncoming = -1;
            for (TLRPC.Message m : messages) {
                addActivity(m.date, 1);
                if (m.date - last > 5 * 60) {
                    sessionSeconds += (last - sessionStart) + 30;
                    sessionStart = m.date;
                }
                last = m.date;
                if (!m.out) {
                    if (lastIncoming < 0) {
                        lastIncoming = m.date;
                    }
                } else {
                    if (lastIncoming >= 0) {
                        int delta = m.date - lastIncoming;
                        if (delta >= 0 && delta < 6 * 3600) {
                            replySum += delta;
                            replies++;
                        }
                        lastIncoming = -1;
                    }
                    countEmoji(m.message);
                }
            }
            sessionSeconds += (last - sessionStart) + 30;
            sampledMessages += messages.size();
            sampledWriteSeconds += sessionSeconds;
            // the sample may not cover the whole year: scale to the chat's real message count
            double scale = p.total() > 0 ? Math.max(1.0, p.total() / (double) messages.size()) : 1.0;
            p.writeSeconds = (long) (sessionSeconds * scale);
            p.avgReplySeconds = replies > 0 ? (int) (replySum / replies) : -1;
        }

        void addActivity(int date, int weight) {
            Calendar c = Calendar.getInstance();
            c.setTimeInMillis(date * 1000L);
            result.byHour[c.get(Calendar.HOUR_OF_DAY)] += weight;
            int wd = c.get(Calendar.DAY_OF_WEEK); // Sunday = 1
            result.byWeekday[(wd + 5) % 7] += weight;
            result.byMonth[c.get(Calendar.MONTH)] += weight;
            String day = String.format(java.util.Locale.US, "%02d.%02d", c.get(Calendar.DAY_OF_MONTH), c.get(Calendar.MONTH) + 1);
            Integer v = dayCounts.get(day);
            dayCounts.put(day, v == null ? weight : v + weight);
        }

        void countEmoji(String text) {
            if (text == null || text.isEmpty()) {
                return;
            }
            int i = 0;
            int n = text.length();
            while (i < n) {
                int cp = text.codePointAt(i);
                int len = Character.charCount(cp);
                if (isEmoji(cp)) {
                    String e = new String(Character.toChars(cp));
                    Integer v = emojiCounts.get(e);
                    emojiCounts.put(e, v == null ? 1 : v + 1);
                }
                i += len;
            }
        }

        static boolean isEmoji(int cp) {
            return (cp >= 0x1F300 && cp <= 0x1FAFF) || (cp >= 0x2600 && cp <= 0x27BF);
        }

        // -------------------------------------------------- 5. finish

        void finish() {
            // estimated total writing time: sample time scaled by all private messages
            int allPrivate = result.sentMessages - result.groupMessagesSent + result.receivedMessages;
            if (sampledMessages > 0 && allPrivate > 0) {
                double perMessage = sampledWriteSeconds / (double) sampledMessages;
                result.estimatedWriteSeconds = (long) (perMessage * Math.max(allPrivate, sampledMessages)
                        + result.groupMessagesSent * perMessage * 0.5);
            }
            for (Map.Entry<String, Integer> e : dayCounts.entrySet()) {
                if (e.getValue() > result.busiestDayCount) {
                    result.busiestDayCount = e.getValue();
                    result.busiestDay = e.getKey();
                }
            }
            for (Map.Entry<String, Integer> e : emojiCounts.entrySet()) {
                if (e.getValue() > result.topEmojiCount) {
                    result.topEmojiCount = e.getValue();
                    result.topEmoji = e.getKey();
                }
            }
            ArrayList<Person> sorted = new ArrayList<>(people.values());
            Collections.sort(sorted, (a, b) -> {
                long sa = a.total() * 20L + a.callSeconds;
                long sb = b.total() * 20L + b.callSeconds;
                return Long.compare(sb, sa);
            });
            for (int i = 0; i < sorted.size() && i < 10; i++) {
                if (sorted.get(i).total() > 0 || sorted.get(i).calls > 0) {
                    result.top.add(sorted.get(i));
                }
            }
            result.computedAt = System.currentTimeMillis();
            saveCached(account, result);
            running = false;
            AndroidUtilities.runOnUIThread(() -> {
                listener.onProgress(1f, "Tayyor");
                listener.onDone(result);
            });
        }
    }
}
