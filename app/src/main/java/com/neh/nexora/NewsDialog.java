package com.neh.nexora;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.Window;
import android.view.animation.DecelerateInterpolator;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** A janela de novidades: a Luli em cima e um cartão para cada coisa nova. */
final class NewsDialog {
    static void show(Activity a, Runnable closed) {
        Dialog dialog = new Dialog(a);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout panel = new LinearLayout(a);
        panel.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(a, 18);
        panel.setPadding(pad, pad, pad, pad);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF2A0B4F, 0xFF13072A, 0xFF07040D});
        bg.setCornerRadius(Ui.dp(a, 32));
        bg.setStroke(Ui.dp(a, 1), (Ui.LIGHT & 0x00FFFFFF) | 0x99000000);
        panel.setBackground(bg);
        panel.setClipToOutline(true);

        LinearLayout list = new LinearLayout(a);
        list.setOrientation(LinearLayout.VERTICAL);

        list.addView(MascotView.still(a, Ui.dp(a, 128), 0), MainActivity.lp(-2, -2, 0));
        TextView over = Ui.text(a, "NOVIDADES", 12, Ui.LIGHT, 700, .5f);
        over.setGravity(Gravity.CENTER);
        list.addView(over, MainActivity.lp(-1, -2, Ui.dp(a, 6)));
        TextView version = Ui.text(a, Changelog.VERSION, 46, Ui.TEXT, 200, 0);
        version.setGravity(Gravity.CENTER);
        list.addView(version, MainActivity.lp(-1, -2, 0));

        for (int i = 0; i < Changelog.NOTES.length; i++) {
            LinearLayout row = new LinearLayout(a);
            row.setPadding(Ui.dp(a, 12), Ui.dp(a, 12), Ui.dp(a, 12), Ui.dp(a, 12));
            GradientDrawable card = new GradientDrawable();
            card.setColor(0x17FFFFFF);
            card.setCornerRadius(Ui.dp(a, 20));
            card.setStroke(Ui.dp(a, 1), 0x1FFFFFFF);
            row.setBackground(card);

            TextView number = Ui.text(a, String.valueOf(i + 1), 13, Color.WHITE, 700, 0);
            number.setGravity(Gravity.CENTER);
            GradientDrawable dot = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    new int[]{Ui.LIGHT, Ui.DEEP});
            dot.setShape(GradientDrawable.OVAL);
            number.setBackground(dot);
            row.addView(number, new LinearLayout.LayoutParams(Ui.dp(a, 30), Ui.dp(a, 30)));

            LinearLayout words = new LinearLayout(a);
            words.setOrientation(LinearLayout.VERTICAL);
            words.addView(left(Ui.text(a, Changelog.NOTES[i][0], 15, Ui.TEXT, 700, 0)));
            words.addView(left(Ui.text(a, Changelog.NOTES[i][1], 12.5f, Ui.MUTED, 500, 0)));
            LinearLayout.LayoutParams w = new LinearLayout.LayoutParams(0, -2, 1);
            w.leftMargin = Ui.dp(a, 12);
            row.addView(words, w);
            list.addView(row, MainActivity.lp(-1, -2, Ui.dp(a, 10)));

            row.setAlpha(0);
            row.setTranslationY(Ui.dp(a, 24));
            row.animate().alpha(1).translationY(0).setStartDelay(120 + i * 70L).setDuration(320)
                    .setInterpolator(new DecelerateInterpolator());
        }

        LinearLayout old = new LinearLayout(a);
        old.setOrientation(LinearLayout.VERTICAL);
        old.setVisibility(android.view.View.GONE);
        for (String[] release : Changelog.HISTORY) {
            old.addView(left(Ui.text(a, release[0], 13, Ui.LIGHT, 700, 0)), MainActivity.lp(-1, -2, Ui.dp(a, 10)));
            old.addView(left(Ui.text(a, release[1], 12.5f, Ui.MUTED, 500, 0)));
        }
        TextView more = Ui.label(a, "VERSÕES ANTERIORES ▾");
        more.setPadding(0, Ui.dp(a, 18), 0, Ui.dp(a, 6));
        more.setOnClickListener(v -> {
            boolean open = old.getVisibility() != android.view.View.VISIBLE;
            old.setVisibility(open ? android.view.View.VISIBLE : android.view.View.GONE);
            more.setText(open ? "VERSÕES ANTERIORES ▴" : "VERSÕES ANTERIORES ▾");
        });
        list.addView(more);
        list.addView(old);

        ScrollView scroll = new ScrollView(a);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(list);
        panel.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        TextView go = Ui.button(a, "BORA JOGAR", v -> dialog.dismiss());
        ((LinearLayout.LayoutParams) go.getLayoutParams()).topMargin = Ui.dp(a, 12);
        panel.addView(go);

        dialog.setContentView(panel);
        dialog.setOnDismissListener(d -> closed.run());
        dialog.show();
        Window window = dialog.getWindow();
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        android.graphics.Rect screen = a.getWindowManager().getCurrentWindowMetrics().getBounds();
        window.setLayout((int) (screen.width() * .92f), (int) (screen.height() * .86f));
    }

    private static TextView left(TextView t) {
        t.setGravity(Gravity.START);
        return t;
    }
}
