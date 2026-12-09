package org.telegram.messenger.hfx;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;

import org.telegram.messenger.ApplicationLoader;

import java.util.Calendar;

/**
 * Local screen-time counter: how long the app (and each chat) was open.
 * Only counts from the moment HasFattohX was installed; nothing leaves the phone.
 */
public final class ScreenTime {

    private static long appResumedAt;
    private static long chatResumedAt;
    private static long chatDialogId;

    private ScreenTime() {
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("hfx_screen_time", Context.MODE_PRIVATE);
    }

    private static String yearKey() {
        return "y" + Calendar.getInstance().get(Calendar.YEAR);
    }

    private static String dayKey() {
        Calendar c = Calendar.getInstance();
        return "d" + c.get(Calendar.YEAR) + "_" + c.get(Calendar.DAY_OF_YEAR);
    }

    public static void onAppResumed() {
        appResumedAt = SystemClock.elapsedRealtime();
        if (prefs().getLong("since", 0) == 0) {
            prefs().edit().putLong("since", System.currentTimeMillis()).apply();
        }
    }

    public static void onAppPaused() {
        if (appResumedAt == 0) {
            return;
        }
        long spent = SystemClock.elapsedRealtime() - appResumedAt;
        appResumedAt = 0;
        if (spent <= 0 || spent > 12L * 60 * 60 * 1000) {
            return;
        }
        SharedPreferences p = prefs();
        String y = yearKey();
        String d = dayKey();
        p.edit()
                .putLong(y, p.getLong(y, 0) + spent)
                .putLong(d, p.getLong(d, 0) + spent)
                .apply();
    }

    public static void onChatResumed(long dialogId) {
        chatDialogId = dialogId;
        chatResumedAt = SystemClock.elapsedRealtime();
    }

    public static void onChatPaused(long dialogId) {
        if (chatResumedAt == 0 || chatDialogId != dialogId) {
            return;
        }
        long spent = SystemClock.elapsedRealtime() - chatResumedAt;
        chatResumedAt = 0;
        if (spent <= 0 || spent > 12L * 60 * 60 * 1000) {
            return;
        }
        SharedPreferences p = prefs();
        String key = yearKey() + "_c" + dialogId;
        p.edit().putLong(key, p.getLong(key, 0) + spent).apply();
    }

    /** Milliseconds the app was open this year. */
    public static long thisYear() {
        return prefs().getLong(yearKey(), 0);
    }

    /** Milliseconds the app was open today. */
    public static long today() {
        return prefs().getLong(dayKey(), 0);
    }

    /** Milliseconds the given chat was open this year. */
    public static long chatThisYear(long dialogId) {
        return prefs().getLong(yearKey() + "_c" + dialogId, 0);
    }

    /** When counting started (0 = never). */
    public static long since() {
        return prefs().getLong("since", 0);
    }
}
