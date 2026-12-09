package org.telegram.messenger.hfx;

import android.text.Spannable;
import android.text.Spanned;
import android.text.style.CharacterStyle;

import org.telegram.messenger.FileLog;
import org.telegram.ui.Components.URLSpanNoUnderline;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "Aqlli aniqlash": makes card numbers and Uzbek phone numbers in message text clickable.
 * Upstream already handles "card:" (copy menu) and "tel:" (call / copy menu) links,
 * so this only adds the spans.
 */
public final class SmartLinks {

    private SmartLinks() {
    }

    /** 16-digit cards: Uzcard 8600, Humo 9860, 5614/6262, Visa, Mastercard. Spaces or dashes allowed between groups. */
    private static final Pattern CARD = Pattern.compile(
            "(?<![\\d+])(?:8600|9860|5614|6262|4\\d{3}|5[1-5]\\d{2}|2[2-7]\\d{2})(?:[ \\-]?\\d{4}){3}(?![\\d])");

    /** +998 / 998 followed by 9 digits, with optional separators and brackets. */
    private static final Pattern PHONE_INTL = Pattern.compile(
            "(?<![\\d])\\+?998[ \\-]?\\(?\\d{2}\\)?[ \\-]?\\d{3}[ \\-]?\\d{2}[ \\-]?\\d{2}(?![\\d])");

    /** Local form like "90 123 45 67", "(90) 123-45-67": separators required so plain numbers are not touched. */
    private static final Pattern PHONE_LOCAL = Pattern.compile(
            "(?<![\\d+])\\(?(?:20|33|50|55|61|62|65|66|67|69|70|71|72|73|74|75|76|77|78|79|88|90|91|93|94|95|97|98|99)\\)?[ \\-]\\d{3}[ \\-]\\d{2}[ \\-]\\d{2}(?![\\d])");

    public static void apply(CharSequence text) {
        if (!(text instanceof Spannable) || text.length() < 9 || text.length() > 20 * 1024) {
            return;
        }
        if (!hasEnoughDigits(text)) {
            return;
        }
        Spannable spannable = (Spannable) text;
        try {
            Matcher m = CARD.matcher(text);
            while (m.find()) {
                String digits = digitsOnly(m.group());
                if (digits.length() == 16 && luhn(digits)) {
                    addSpan(spannable, m.start(), m.end(), "card:" + digits);
                }
            }
            m = PHONE_INTL.matcher(text);
            while (m.find()) {
                String digits = digitsOnly(m.group());
                if (digits.length() == 12) {
                    addSpan(spannable, m.start(), m.end(), "tel:+" + digits);
                }
            }
            m = PHONE_LOCAL.matcher(text);
            while (m.find()) {
                String digits = digitsOnly(m.group());
                if (digits.length() == 9) {
                    addSpan(spannable, m.start(), m.end(), "tel:+998" + digits);
                }
            }
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    private static boolean hasEnoughDigits(CharSequence text) {
        int digits = 0;
        for (int i = 0, n = text.length(); i < n; i++) {
            char c = text.charAt(i);
            if (c >= '0' && c <= '9' && ++digits >= 9) {
                return true;
            }
        }
        return false;
    }

    private static void addSpan(Spannable spannable, int start, int end, String url) {
        CharacterStyle[] existing = spannable.getSpans(start, end, CharacterStyle.class);
        if (existing != null) {
            for (CharacterStyle s : existing) {
                if (s instanceof android.text.style.URLSpan || s instanceof android.text.style.ClickableSpan) {
                    return; // already a link (url, mention, server entity...)
                }
            }
        }
        spannable.setSpan(new URLSpanNoUnderline(url), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    private static String digitsOnly(String s) {
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '0' && c <= '9') {
                b.append(c);
            }
        }
        return b.toString();
    }

    private static boolean luhn(String digits) {
        int sum = 0;
        boolean alt = false;
        for (int i = digits.length() - 1; i >= 0; i--) {
            int n = digits.charAt(i) - '0';
            if (alt) {
                n *= 2;
                if (n > 9) {
                    n -= 9;
                }
            }
            sum += n;
            alt = !alt;
        }
        return sum % 10 == 0;
    }
}
