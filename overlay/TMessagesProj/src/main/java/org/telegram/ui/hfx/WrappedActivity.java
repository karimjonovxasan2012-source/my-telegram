package org.telegram.ui.hfx;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.content.FileProvider;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.R;
import org.telegram.messenger.hfx.ScreenTime;
import org.telegram.messenger.hfx.WrappedStats;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BackDrawable;
import org.telegram.ui.ActionBar.BaseFragment;

import java.io.File;
import java.io.FileOutputStream;
import java.util.Locale;

/** "Telegram Wrapped": yearly statistics as shareable cards. */
public class WrappedActivity extends BaseFragment {

    private static final int MENU_REFRESH = 1;

    private static final int[][] GRADIENTS = {
            {0xFF6A11CB, 0xFF2575FC},
            {0xFFFF512F, 0xFFDD2476},
            {0xFF11998E, 0xFF38EF7D},
            {0xFFFC4A1A, 0xFFF7B733},
            {0xFF8E2DE2, 0xFF4A00E0},
            {0xFF00B4DB, 0xFF0083B0},
            {0xFFEE0979, 0xFFFF6A00},
    };

    private static final String[] MONTHS = {"Yanvar", "Fevral", "Mart", "Aprel", "May", "Iyun",
            "Iyul", "Avgust", "Sentabr", "Oktabr", "Noyabr", "Dekabr"};
    private static final String[] WEEKDAYS = {"Dushanba", "Seshanba", "Chorshanba", "Payshanba", "Juma", "Shanba", "Yakshanba"};

    private LinearLayout content;
    private TextView progressText;
    private ProgressBar progressBar;

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonDrawable(new BackDrawable(false));
        actionBar.setAllowOverlayTitle(true);
        actionBar.setTitle("📊 Yil yakunlari");
        actionBar.createMenu().addItem(MENU_REFRESH, R.drawable.msg_retry);
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                } else if (id == MENU_REFRESH) {
                    startCompute();
                }
            }
        });

        FrameLayout root = new FrameLayout(context);
        root.setBackgroundColor(0xFF0F0F1A);
        ScrollView scrollView = new ScrollView(context);
        content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(14), dp(14), dp(14), dp(24));
        scrollView.addView(content, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scrollView, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        fragmentView = root;

        WrappedStats.Result cached = WrappedStats.getCached(currentAccount);
        if (cached != null) {
            showResult(cached);
        } else {
            showIntro();
        }
        return fragmentView;
    }

    @Override
    public void onFragmentDestroy() {
        if (WrappedStats.isRunning()) {
            WrappedStats.cancel();
        }
        super.onFragmentDestroy();
    }

    private static int dp(float v) {
        return AndroidUtilities.dp(v);
    }

    // ------------------------------------------------------------ states

    private void showIntro() {
        content.removeAllViews();
        Context context = getContext();
        LinearLayout card = card(context, 0);
        card.addView(text(context, "Sizning " + java.util.Calendar.getInstance().get(java.util.Calendar.YEAR) + " yilingiz Telegram'da", 24, true));
        card.addView(text(context, "Kim bilan eng ko'p yozishdingiz, necha soat qo'ng'iroqda gaplashdingiz, "
                + "qaysi soatlarda eng faol bo'ldingiz — barchasini hisoblab beraman.\n\n"
                + "Hisoblash 1–3 daqiqa davom etadi. Hammasi telefoningizda hisoblanadi.", 15, false));
        TextView button = button(context, "Hisoblash");
        button.setOnClickListener(v -> startCompute());
        card.addView(button);
        addCard(card);
    }

    private void showProgress() {
        content.removeAllViews();
        Context context = getContext();
        LinearLayout card = card(context, 4);
        card.addView(text(context, "Hisoblanmoqda…", 24, true));
        progressText = text(context, "Tayyorlanmoqda", 15, false);
        card.addView(progressText);
        progressBar = new ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(1000);
        progressBar.setProgress(0);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(8));
        lp.topMargin = dp(16);
        card.addView(progressBar, lp);
        addCard(card);
    }

    private void startCompute() {
        if (WrappedStats.isRunning()) {
            return;
        }
        showProgress();
        WrappedStats.compute(currentAccount, new WrappedStats.Listener() {
            @Override
            public void onProgress(float progress, String stage) {
                if (progressBar != null) {
                    progressBar.setProgress((int) (progress * 1000));
                }
                if (progressText != null) {
                    progressText.setText(stage + " — " + Math.round(progress * 100) + "%");
                }
            }

            @Override
            public void onDone(WrappedStats.Result result) {
                if (fragmentView != null) {
                    showResult(result);
                }
            }

            @Override
            public void onError(String error) {
                if (fragmentView == null) {
                    return;
                }
                showIntro();
                GhostModeUi.showBulletin(WrappedActivity.this, error);
            }
        });
    }

    private void showResult(WrappedStats.Result r) {
        content.removeAllViews();
        Context context = getContext();
        int g = 0;

        // 1. messages
        LinearLayout c1 = card(context, g++);
        c1.addView(text(context, r.year + " — xabarlar", 15, true));
        c1.addView(big(context, formatNumber(r.sentMessages + r.receivedMessages)));
        c1.addView(text(context, "ta xabar", 16, false));
        c1.addView(text(context, "✉️ Yubordingiz: " + formatNumber(r.sentMessages)
                + "\n📥 Oldingiz (shaxsiy chatlar): " + formatNumber(r.receivedMessages)
                + "\n👥 Guruhlarda yozganingiz: " + formatNumber(r.groupMessagesSent), 15, false));
        addShareable(c1);

        // 2. calls
        LinearLayout c2 = card(context, g++);
        c2.addView(text(context, "Qo'ng'iroqlar", 15, true));
        c2.addView(big(context, formatHours(r.callSeconds)));
        c2.addView(text(context, "qo'ng'iroqda gaplashdingiz", 16, false));
        StringBuilder calls = new StringBuilder();
        calls.append("📞 ").append(formatNumber(r.calls)).append(" ta qo'ng'iroq");
        if (r.videoCalls > 0) {
            calls.append(", shundan ").append(formatNumber(r.videoCalls)).append(" ta video");
        }
        if (r.longestCallSeconds > 0 && !TextUtils.isEmpty(r.longestCallWith)) {
            calls.append("\n⏱ Eng uzun qo'ng'iroq: ").append(formatDuration(r.longestCallSeconds)).append(" — ").append(r.longestCallWith);
        }
        if (r.missedCalls > 0) {
            calls.append("\n📵 O'tkazib yuborilgan: ").append(formatNumber(r.missedCalls));
        }
        c2.addView(text(context, calls.toString(), 15, false));
        addShareable(c2);

        // 3. time
        LinearLayout c3 = card(context, g++);
        c3.addView(text(context, "Yozishgan vaqtingiz", 15, true));
        c3.addView(big(context, "≈ " + formatHours(r.estimatedWriteSeconds)));
        c3.addView(text(context, "taxminan yozishdingiz", 16, false));
        StringBuilder time = new StringBuilder("Xabarlar vaqtiga qarab hisoblangan taxminiy qiymat.");
        long screen = ScreenTime.thisYear();
        if (screen > 0) {
            time.append("\n\n📱 Telegram ochiq turgan vaqt: ").append(formatHours(screen / 1000))
                    .append("\n(HasFattohX o'rnatilgandan beri, bugun: ").append(formatDuration((int) (ScreenTime.today() / 1000))).append(")");
        }
        c3.addView(text(context, time.toString(), 14, false));
        addShareable(c3);

        // 4. top people
        if (!r.top.isEmpty()) {
            LinearLayout c4 = card(context, g++);
            c4.addView(text(context, "Eng ko'p muloqot qilganlaringiz", 15, true));
            WrappedStats.Person first = r.top.get(0);
            c4.addView(big(context, "🏆 " + first.name));
            StringBuilder list = new StringBuilder();
            for (int i = 0; i < r.top.size() && i < 5; i++) {
                WrappedStats.Person p = r.top.get(i);
                list.append(i + 1).append(". ").append(p.name).append("\n    ")
                        .append(formatNumber(p.total())).append(" xabar");
                if (p.callSeconds > 0) {
                    list.append(" · ").append(formatDuration(p.callSeconds)).append(" qo'ng'iroq");
                }
                if (p.writeSeconds > 0) {
                    list.append(" · ≈").append(formatHours(p.writeSeconds)).append(" yozishuv");
                }
                if (p.avgReplySeconds >= 0) {
                    list.append("\n    o'rtacha javobingiz: ").append(formatDuration(Math.max(1, p.avgReplySeconds)));
                }
                if (i < 4) {
                    list.append("\n");
                }
            }
            c4.addView(text(context, list.toString(), 14, false));
            addShareable(c4);
        }

        // 5. activity
        LinearLayout c5 = card(context, g++);
        c5.addView(text(context, "Faollik", 15, true));
        int peakHour = argMax(r.byHour);
        c5.addView(big(context, String.format(Locale.US, "%02d:00", peakHour)));
        c5.addView(text(context, "eng faol soatingiz", 16, false));
        c5.addView(new BarsView(context, r.byHour), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(90)));
        StringBuilder act = new StringBuilder();
        act.append("📅 Eng faol kun: ").append(WEEKDAYS[argMax(r.byWeekday)])
                .append("\n🗓 Eng faol oy: ").append(MONTHS[argMax(r.byMonth)]);
        if (!TextUtils.isEmpty(r.busiestDay)) {
            act.append("\n🔥 Eng qizg'in kun: ").append(r.busiestDay).append(" (").append(formatNumber(r.busiestDayCount)).append(" ta xabar)");
        }
        c5.addView(text(context, act.toString(), 15, false));
        addShareable(c5);

        // 6. media
        LinearLayout c6 = card(context, g++);
        c6.addView(text(context, "Media va emoji", 15, true));
        c6.addView(big(context, TextUtils.isEmpty(r.topEmoji) ? "🎙 " + formatNumber(r.voiceMessages) : r.topEmoji));
        c6.addView(text(context, TextUtils.isEmpty(r.topEmoji) ? "ovozli xabar" : "eng ko'p ishlatgan emojingiz (" + formatNumber(r.topEmojiCount) + " marta)", 16, false));
        c6.addView(text(context, "🎙 Ovozli xabarlar: " + formatNumber(r.voiceMessages)
                + "\n⭕ Video xabarlar: " + formatNumber(r.roundMessages)
                + "\n🖼 Rasmlar: " + formatNumber(r.photos)
                + "\n🎬 Videolar: " + formatNumber(r.videos)
                + "\n💬 Faol chatlar: " + formatNumber(r.chatsCount), 15, false));
        addShareable(c6);

        TextView footer = text(context, "Hisoblangan: " + android.text.format.DateFormat.format("dd.MM.yyyy HH:mm", r.computedAt)
                + "\nYangilash uchun yuqoridagi ⟳ tugmasini bosing.", 12, false);
        footer.setTextColor(0x99FFFFFF);
        footer.setGravity(Gravity.CENTER);
        content.addView(footer, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    // ------------------------------------------------------------ views

    private LinearLayout card(Context context, int gradientIndex) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(22), dp(20), dp(22), dp(20));
        int[] colors = GRADIENTS[gradientIndex % GRADIENTS.length];
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, colors);
        bg.setCornerRadius(dp(24));
        card.setBackground(bg);
        return card;
    }

    private void addCard(View card) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(14);
        content.addView(card, lp);
    }

    private void addShareable(LinearLayout card) {
        TextView share = text(getContext(), "↗ Ulashish", 14, true);
        share.setGravity(Gravity.END);
        share.setPadding(0, dp(14), 0, 0);
        share.setOnClickListener(v -> {
            share.setVisibility(View.INVISIBLE);
            shareCard(card);
            share.setVisibility(View.VISIBLE);
        });
        card.addView(share, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        addCard(card);
    }

    private TextView text(Context context, String s, int sizeSp, boolean bold) {
        TextView tv = new TextView(context);
        tv.setText(s);
        tv.setTextColor(Color.WHITE);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        tv.setLineSpacing(dp(2), 1f);
        if (bold) {
            tv.setTypeface(AndroidUtilities.bold());
        }
        tv.setPadding(0, dp(4), 0, dp(4));
        return tv;
    }

    private TextView big(Context context, String s) {
        TextView tv = text(context, s, 40, true);
        tv.setPadding(0, dp(10), 0, 0);
        tv.setMaxLines(2);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        return tv;
    }

    private TextView button(Context context, String s) {
        TextView tv = text(context, s, 16, true);
        tv.setGravity(Gravity.CENTER);
        tv.setTextColor(0xFF2575FC);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setCornerRadius(dp(14));
        tv.setBackground(bg);
        tv.setPadding(dp(16), dp(14), dp(16), dp(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(18);
        tv.setLayoutParams(lp);
        return tv;
    }

    private static class BarsView extends View {
        private final int[] values;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();

        BarsView(Context context, int[] values) {
            super(context);
            this.values = values;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int max = 1;
            for (int v : values) {
                max = Math.max(max, v);
            }
            float w = getWidth() / (float) values.length;
            float h = getHeight() - AndroidUtilities.dp(14);
            int peak = argMax(values);
            for (int i = 0; i < values.length; i++) {
                float bh = Math.max(AndroidUtilities.dp(2), h * values[i] / max);
                rect.set(i * w + w * 0.18f, h - bh, (i + 1) * w - w * 0.18f, h);
                paint.setColor(i == peak ? Color.WHITE : 0x88FFFFFF);
                canvas.drawRoundRect(rect, AndroidUtilities.dp(2), AndroidUtilities.dp(2), paint);
            }
            paint.setColor(0xBBFFFFFF);
            paint.setTextSize(AndroidUtilities.dp(10));
            for (int i = 0; i < values.length; i += 6) {
                canvas.drawText(String.format(Locale.US, "%02d", i), i * w, getHeight() - AndroidUtilities.dp(1), paint);
            }
        }
    }

    // ------------------------------------------------------------ share

    private void shareCard(View card) {
        Activity activity = getParentActivity();
        if (activity == null || card.getWidth() <= 0 || card.getHeight() <= 0) {
            return;
        }
        try {
            int pad = dp(24);
            Bitmap bitmap = Bitmap.createBitmap(card.getWidth() + pad * 2, card.getHeight() + pad * 2 + dp(30), Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(bitmap);
            canvas.drawColor(0xFF0F0F1A);
            canvas.save();
            canvas.translate(pad, pad);
            card.draw(canvas);
            canvas.restore();
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(0xAAFFFFFF);
            p.setTextSize(dp(13));
            p.setTypeface(Typeface.DEFAULT_BOLD);
            canvas.drawText("HasFattohX · Yil yakunlari", pad, bitmap.getHeight() - dp(16), p);

            File dir = new File(ApplicationLoader.applicationContext.getFilesDir(), "cache");
            if (!dir.exists()) {
                dir.mkdirs();
            }
            File file = new File(dir, "hfx_wrapped.png");
            try (FileOutputStream out = new FileOutputStream(file)) {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
            }
            bitmap.recycle();
            Uri uri = FileProvider.getUriForFile(activity, ApplicationLoader.getApplicationId() + ".provider", file);
            Intent intent = new Intent(Intent.ACTION_SEND);
            intent.setType("image/png");
            intent.putExtra(Intent.EXTRA_STREAM, uri);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            activity.startActivity(Intent.createChooser(intent, "Ulashish"));
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    // ------------------------------------------------------------ format

    static int argMax(int[] a) {
        int best = 0;
        for (int i = 1; i < a.length; i++) {
            if (a[i] > a[best]) {
                best = i;
            }
        }
        return best;
    }

    static String formatNumber(long n) {
        return String.format(Locale.US, "%,d", n).replace(',', ' ');
    }

    static String formatHours(long seconds) {
        long hours = seconds / 3600;
        long minutes = (seconds % 3600) / 60;
        if (hours <= 0) {
            return minutes + " daqiqa";
        }
        return formatNumber(hours) + " soat" + (minutes > 0 && hours < 100 ? " " + minutes + " daq" : "");
    }

    static String formatDuration(int seconds) {
        if (seconds < 60) {
            return seconds + " soniya";
        }
        int h = seconds / 3600;
        int m = (seconds % 3600) / 60;
        if (h > 0) {
            return h + " soat " + m + " daqiqa";
        }
        return m + " daqiqa";
    }
}
