package org.telegram.ui.hfx;

import android.view.View;

import org.telegram.messenger.hfx.GhostMode;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

import java.util.ArrayList;

/** Settings page for HasFattohX ghost mode. */
public class GhostModeActivity extends UniversalFragment {

    private static final int ID_MASTER = 1;
    private static final int ID_READ = 2;
    private static final int ID_TYPING = 3;
    private static final int ID_ONLINE = 4;
    private static final int ID_STORIES = 5;
    private static final int ID_CONTENT = 6;
    private static final int ID_VIEWS = 7;
    private static final int ID_SEND_PENDING = 8;
    private static final int ID_CLEAR_PENDING = 9;
    private static final int ID_CLEAR_EXCEPTIONS = 10;

    private final Runnable listener = () -> {
        if (listView != null) {
            listView.adapter.update(true);
        }
    };

    @Override
    public boolean onFragmentCreate() {
        GhostMode.addListener(listener);
        return super.onFragmentCreate();
    }

    @Override
    public void onFragmentDestroy() {
        GhostMode.removeListener(listener);
        super.onFragmentDestroy();
    }

    @Override
    public boolean isSupportEdgeToEdge() {
        return true;
    }

    @Override
    protected CharSequence getTitle() {
        return "Sharpa rejimi";
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        final int account = currentAccount;
        final boolean enabled = GhostMode.isEnabled(account);

        items.add(UItem.asCheck(ID_MASTER, "👻 Sharpa rejimi").setChecked(enabled));
        items.add(UItem.asShadow("Yoqilganda quyidagi belgilangan narsalar suhbatdoshlaringizga yuborilmaydi. "
                + "Tezkor yoqish uchun bosh ekrandagi 👻 tugmasini bosing."));

        items.add(UItem.asHeader("Nimalar yashiriladi"));
        items.add(UItem.asButtonCheck(ID_READ, "O'qildi belgisi", "Xabarlar faqat sizda o'qilgan bo'ladi")
                .setChecked(GhostMode.getOption(account, GhostMode.KEY_READ)));
        items.add(UItem.asButtonCheck(ID_TYPING, "\"Yozmoqda...\" holati", "Yozish, ovoz va video yozish, fayl yuklash")
                .setChecked(GhostMode.getOption(account, GhostMode.KEY_TYPING)));
        items.add(UItem.asButtonCheck(ID_ONLINE, "Online holat", "Ilova ochiq bo'lsa ham offline ko'rinasiz")
                .setChecked(GhostMode.getOption(account, GhostMode.KEY_ONLINE)));
        items.add(UItem.asButtonCheck(ID_STORIES, "Story ko'rish", "Ko'rganlar ro'yxatida chiqmaysiz")
                .setChecked(GhostMode.getOption(account, GhostMode.KEY_STORIES)));
        items.add(UItem.asButtonCheck(ID_CONTENT, "Ovozli va video xabar", "Yuboruvchida \"eshitilmagan\" bo'lib qoladi")
                .setChecked(GhostMode.getOption(account, GhostMode.KEY_CONTENT)));
        items.add(UItem.asButtonCheck(ID_VIEWS, "Kanal ko'rishlari", "Post ko'rishlar soniga qo'shilmaysiz")
                .setChecked(GhostMode.getOption(account, GhostMode.KEY_VIEWS)));
        items.add(UItem.asShadow("Telegram serveri qoidasi: chatga xabar yozsangiz, o'sha chatdagi oldingi xabarlar "
                + "avtomatik \"o'qildi\" bo'ladi va bir lahzaga online ko'rinishingiz mumkin. "
                + "Bir martalik (view-once) media hech qachon yashirilmaydi."));

        final int pending = GhostMode.getPendingCount(account);
        items.add(UItem.asHeader("Kutilayotgan \"o'qildi\" belgilari"));
        items.add(UItem.asButton(ID_SEND_PENDING, "Hozir yuborish", pending + " ta chat").setEnabled(pending > 0));
        items.add(UItem.asButton(ID_CLEAR_PENDING, "Unutish (yubormaslik)").red().setEnabled(pending > 0));
        items.add(UItem.asShadow("Sharpa rejimida o'qigan chatlaringiz shu yerda saqlanadi. "
                + "Rejimni o'chirganingizda ham so'raladi."));

        final int exceptions = GhostMode.getExceptions(account).size();
        items.add(UItem.asHeader("Istisnolar"));
        items.add(UItem.asButton(ID_CLEAR_EXCEPTIONS, "Istisnolarni tozalash", exceptions + " ta chat").setEnabled(exceptions > 0));
        items.add(UItem.asShadow("Istisno qilingan chatlarda sharpa rejimi ishlamaydi. "
                + "Chatni istisno qilish uchun chat ichidagi ⋮ menyusidan \"Sharpa istisnosi\" ni tanlang."));
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        final int account = currentAccount;
        switch (item.id) {
            case ID_MASTER:
                GhostModeUi.toggle(this);
                break;
            case ID_READ:
                toggleOption(account, GhostMode.KEY_READ);
                break;
            case ID_TYPING:
                toggleOption(account, GhostMode.KEY_TYPING);
                break;
            case ID_ONLINE:
                toggleOption(account, GhostMode.KEY_ONLINE);
                break;
            case ID_STORIES:
                toggleOption(account, GhostMode.KEY_STORIES);
                break;
            case ID_CONTENT:
                toggleOption(account, GhostMode.KEY_CONTENT);
                break;
            case ID_VIEWS:
                toggleOption(account, GhostMode.KEY_VIEWS);
                break;
            case ID_SEND_PENDING:
                if (GhostMode.getPendingCount(account) > 0) {
                    GhostMode.sendPendingReads(account);
                    GhostModeUi.showBulletin(this, "\"O'qildi\" belgilari yuborildi");
                }
                break;
            case ID_CLEAR_PENDING:
                if (GhostMode.getPendingCount(account) > 0) {
                    GhostMode.clearPendingReads(account);
                    GhostModeUi.showBulletin(this, "Kutilayotgan belgilar o'chirildi");
                }
                break;
            case ID_CLEAR_EXCEPTIONS:
                for (Long dialogId : GhostMode.getExceptions(account)) {
                    GhostMode.setException(account, dialogId, false);
                }
                break;
        }
        if (listView != null) {
            listView.adapter.update(true);
        }
    }

    private static void toggleOption(int account, String key) {
        GhostMode.setOption(account, key, !GhostMode.getOption(account, key));
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }
}
