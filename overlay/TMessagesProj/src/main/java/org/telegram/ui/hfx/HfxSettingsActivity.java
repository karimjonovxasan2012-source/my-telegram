package org.telegram.ui.hfx;

import android.view.View;

import org.telegram.messenger.hfx.GhostMode;
import org.telegram.messenger.hfx.HfxSettings;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

import java.util.ArrayList;

/** "HasFattohX" settings: every feature switch of the fork in one place. */
public class HfxSettingsActivity extends UniversalFragment {

    private static final int ID_GHOST = 1;
    private static final int ID_HD = 2;
    private static final int ID_GUARD = 3;
    private static final int ID_SKIP_SILENCE = 4;
    private static final int ID_GUARD_STEP = 100; // + index

    @Override
    public boolean isSupportEdgeToEdge() {
        return true;
    }

    @Override
    public void onResume() {
        super.onResume();
        if (listView != null) {
            listView.adapter.update(false);
        }
    }

    @Override
    protected CharSequence getTitle() {
        return "HasFattohX";
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        items.add(UItem.asHeader("Maxfiylik"));
        items.add(UItem.asButton(ID_GHOST, "👻 Sharpa rejimi", GhostMode.isEnabled(currentAccount) ? "Yoqilgan" : "O'chirilgan"));
        items.add(UItem.asShadow(null));

        items.add(UItem.asHeader("Media"));
        items.add(UItem.asButtonCheck(ID_HD, "HD media", "Rasmlar 2560px, videolar eng yuqori sifatda yuboriladi")
                .setChecked(HfxSettings.hdMedia()));
        items.add(UItem.asShadow("Yuborish oynasida sifatni har doim qo'lda o'zgartirish mumkin."));

        items.add(UItem.asHeader("Ovozli xabarlar"));
        items.add(UItem.asButtonCheck(ID_SKIP_SILENCE, "Jimlikni kesish", "Pauza va \"eee...\"lar o'tkazib yuboriladi")
                .setChecked(HfxSettings.skipSilence()));
        items.add(UItem.asShadow("Ovozli xabarni tinglaganda jim qismlar avtomatik o'tkazib yuboriladi, xabar tezroq eshitiladi."));

        items.add(UItem.asHeader("Xavfsiz yuborish"));
        final boolean guard = HfxSettings.sendGuard();
        items.add(UItem.asButtonCheck(ID_GUARD, "Katta guruhga yuborishdan oldin so'rash", "Noto'g'ri chatga yozib yuborishdan saqlaydi")
                .setChecked(guard));
        if (guard) {
            final int min = HfxSettings.sendGuardMinMembers();
            for (int i = 0; i < HfxSettings.SEND_GUARD_STEPS.length; i++) {
                final int step = HfxSettings.SEND_GUARD_STEPS[i];
                items.add(UItem.asRadio(ID_GUARD_STEP + i, step + " va undan ko'p a'zo").setChecked(min == step));
            }
        }
        items.add(UItem.asShadow("Guruh yoki kanalda shu sondan ko'p a'zo bo'lsa, xabar yuborishdan oldin tasdiq so'raladi."));
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        if (item.id == ID_GHOST) {
            presentFragment(new GhostModeActivity());
            return;
        } else if (item.id == ID_HD) {
            HfxSettings.setHdMedia(!HfxSettings.hdMedia());
        } else if (item.id == ID_SKIP_SILENCE) {
            HfxSettings.setSkipSilence(!HfxSettings.skipSilence());
        } else if (item.id == ID_GUARD) {
            HfxSettings.setSendGuard(!HfxSettings.sendGuard());
        } else if (item.id >= ID_GUARD_STEP && item.id < ID_GUARD_STEP + HfxSettings.SEND_GUARD_STEPS.length) {
            HfxSettings.setSendGuardMinMembers(HfxSettings.SEND_GUARD_STEPS[item.id - ID_GUARD_STEP]);
        }
        if (listView != null) {
            listView.adapter.update(true);
        }
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }
}
