package org.telegram.messenger.hfx;

import android.content.Context;
import android.content.SharedPreferences;

import org.telegram.messenger.ApplicationLoader;

/** Global (not per account) HasFattohX feature switches. */
public final class HfxSettings {

    private static final String KEY_HD_MEDIA = "hd_media";
    private static final String KEY_SEND_GUARD = "send_guard";
    private static final String KEY_SEND_GUARD_MIN = "send_guard_min";
    private static final String KEY_SKIP_SILENCE = "skip_silence";

    public static final int[] SEND_GUARD_STEPS = {50, 100, 500, 1000};

    private HfxSettings() {
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("hfx_settings", Context.MODE_PRIVATE);
    }

    /** Photos are sent in HD (2560px) and videos in the best offered quality by default. */
    public static boolean hdMedia() {
        return prefs().getBoolean(KEY_HD_MEDIA, true);
    }

    public static void setHdMedia(boolean value) {
        prefs().edit().putBoolean(KEY_HD_MEDIA, value).apply();
    }

    /** Ask before sending to a group or channel with many members. */
    public static boolean sendGuard() {
        return prefs().getBoolean(KEY_SEND_GUARD, true);
    }

    public static void setSendGuard(boolean value) {
        prefs().edit().putBoolean(KEY_SEND_GUARD, value).apply();
    }

    /** Voice messages: pauses and silence are skipped while playing. */
    public static boolean skipSilence() {
        return prefs().getBoolean(KEY_SKIP_SILENCE, true);
    }

    public static void setSkipSilence(boolean value) {
        prefs().edit().putBoolean(KEY_SKIP_SILENCE, value).apply();
    }

    public static int sendGuardMinMembers() {
        return prefs().getInt(KEY_SEND_GUARD_MIN, 100);
    }

    public static void setSendGuardMinMembers(int value) {
        prefs().edit().putInt(KEY_SEND_GUARD_MIN, value).apply();
    }
}
