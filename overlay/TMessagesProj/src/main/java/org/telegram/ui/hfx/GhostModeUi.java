package org.telegram.ui.hfx;

import android.content.Context;

import org.telegram.messenger.R;
import org.telegram.messenger.hfx.GhostMode;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.BulletinFactory;

/** Shared UI actions for ghost mode (main screen button and settings page). */
public final class GhostModeUi {

    private GhostModeUi() {
    }

    /** Toggles the master switch, asking about held-back read receipts when turning it off. */
    public static void toggle(BaseFragment fragment) {
        if (fragment == null) {
            return;
        }
        final int account = fragment.getCurrentAccount();
        final boolean enable = !GhostMode.isEnabled(account);
        if (enable) {
            GhostMode.setEnabled(account, true);
            showBulletin(fragment, "👻 Sharpa rejimi yoqildi");
            return;
        }
        final int pending = GhostMode.getPendingCount(account);
        if (pending <= 0) {
            GhostMode.setEnabled(account, false);
            showBulletin(fragment, "Sharpa rejimi o'chirildi");
            return;
        }
        Context context = fragment.getParentActivity();
        if (context == null) {
            GhostMode.setEnabled(account, false);
            return;
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle("Sharpa rejimini o'chirish");
        builder.setMessage("Sharpa rejimida " + pending + " ta chatdagi xabarlarni o'qidingiz. "
                + "Ularga hozir \"o'qildi\" belgisi yuborilsinmi?");
        builder.setPositiveButton("Yuborish", (dialog, which) -> {
            GhostMode.setEnabled(account, false);
            GhostMode.sendPendingReads(account);
            showBulletin(fragment, "Sharpa rejimi o'chirildi, \"o'qildi\" yuborildi");
        });
        builder.setNegativeButton("Yubormaslik", (dialog, which) -> {
            GhostMode.setEnabled(account, false);
            GhostMode.clearPendingReads(account);
            showBulletin(fragment, "Sharpa rejimi o'chirildi");
        });
        builder.setNeutralButton("Bekor qilish", null);
        fragment.showDialog(builder.create());
    }

    static void showBulletin(BaseFragment fragment, CharSequence text) {
        try {
            BulletinFactory.of(fragment).createSimpleBulletin(R.raw.info, text).show();
        } catch (Exception ignore) {
        }
    }
}
