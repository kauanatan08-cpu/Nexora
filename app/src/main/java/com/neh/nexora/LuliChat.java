package com.neh.nexora;

import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** A conversa com a Luli, dentro do app. */
final class LuliChat {
    private final MainActivity a;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final LuliAi ai = new LuliAi();
    private final Brain brain;
    private Dialog dialog;
    private LinearLayout talk;
    private ScrollView scroll;

    LuliChat(MainActivity activity) {
        a = activity;
        brain = new Brain(activity);
    }

    void show() {
        dialog = new Dialog(a);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout panel = new LinearLayout(a);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(a.dp(14), a.dp(14), a.dp(14), a.dp(14));
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF2A0B4F, 0xFF13072A, 0xFF07040D});
        bg.setCornerRadius(a.dp(28));
        bg.setStroke(a.dp(1), (Ui.LIGHT & 0x00FFFFFF) | 0x99000000);
        panel.setBackground(bg);

        LinearLayout head = new LinearLayout(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(MascotView.still(a, a.dp(52), 0));
        TextView name = Ui.text(a, "Luli", 20, Ui.TEXT, 700, 0);
        name.setGravity(Gravity.START);
        name.setPadding(a.dp(10), 0, 0, 0);
        head.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        TextView x = Ui.text(a, "✕", 20, Ui.TEXT, 700, 0);
        x.setGravity(Gravity.CENTER);
        x.setOnClickListener(v -> dialog.dismiss());
        head.addView(x, new LinearLayout.LayoutParams(a.dp(44), a.dp(44)));
        panel.addView(head);

        talk = new LinearLayout(a);
        talk.setOrientation(LinearLayout.VERTICAL);
        scroll = new ScrollView(a);
        scroll.addView(talk);
        panel.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout quick = new LinearLayout(a);
        for (String topic : new String[]{Brain.LAG, Brain.HOT, Brain.SETTINGS, Brain.MEMORY, Brain.LOWER, Brain.BACK}) {
            TextView chip = chip(topic);
            chip.setOnClickListener(v -> {
                say(topic, true);
                reply(brain.answer(topic));
            });
            quick.addView(chip, spaced());
        }
        HorizontalScrollView row = new HorizontalScrollView(a);
        row.setHorizontalScrollBarEnabled(false);
        row.addView(quick);
        panel.addView(row, MainActivity.lp(-1, -2, a.dp(8)));

        LinearLayout write = new LinearLayout(a);
        write.setGravity(Gravity.CENTER_VERTICAL);
        EditText input = new EditText(a);
        input.setHint("Escreva para a Luli");
        input.setTextColor(Ui.TEXT);
        input.setHintTextColor(Ui.MUTED);
        input.setTextSize(14);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        write.addView(input, new LinearLayout.LayoutParams(0, -2, 1));
        TextView send = chip("Enviar");
        send.setOnClickListener(v -> {
            String question = input.getText().toString().trim();
            if (question.isEmpty()) return;
            input.setText("");
            send(question);
        });
        write.addView(send);
        panel.addView(write);

        dialog.setContentView(panel);
        dialog.setOnDismissListener(d -> {
            // Na mesma fila das perguntas, para não fechar o modelo no meio de uma resposta.
            worker.execute(ai::close);
            worker.shutdown();
        });
        dialog.show();
        Window window = dialog.getWindow();
        window.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        android.graphics.Rect screen = a.getWindowManager().getCurrentWindowMetrics().getBounds();
        window.setLayout((int) (screen.width() * .94f), (int) (screen.height() * .84f));

        say(LuliAi.model(a).exists()
                ? "Oi! Pode escrever ou tocar num botão. A primeira resposta escrita demora mais."
                : "Oi! Toque num botão. Para conversar escrevendo, ligue minha IA em Ajustes.", false);
    }

    void dismiss() {
        if (dialog != null && dialog.isShowing()) dialog.dismiss();
    }

    private void send(String question) {
        say(question, true);
        String topic = Brain.topic(question);
        if (!LuliAi.model(a).exists()) {
            if (topic == null) reply(new Brain.Answer("Sem a IA eu só entendo travamento, calor, memória, "
                    + "resolução e ajustes. Toque num botão aqui embaixo."));
            else reply(brain.answer(topic));
            return;
        }
        // O diagnóstico e o botão vêm das regras; a IA só conversa.
        Brain.Answer rule = topic == null ? null : brain.answer(topic);
        TextView waiting = say("pensando…", false);
        String facts = brain.facts() + (rule == null ? "" : "- Diagnóstico do app: " + rule.text + "\n");
        worker.execute(() -> {
            String out = ai.ask(a, facts, question);
            main.post(() -> {
                if (!dialog.isShowing()) return;
                waiting.setText(out);
                if (rule != null) buttons(rule);
                bottom();
            });
        });
    }

    private void reply(Brain.Answer answer) {
        say(answer.text, false);
        buttons(answer);
    }

    private void buttons(Brain.Answer answer) {
        if (answer.actions.isEmpty()) return;
        LinearLayout row = new LinearLayout(a);
        for (Brain.Action action : answer.actions) {
            TextView b = chip(action.label);
            GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    new int[]{Ui.MAIN, Ui.DEEP});
            g.setCornerRadius(a.dp(18));
            b.setBackground(g);
            b.setOnClickListener(v -> {
                if (worker.isShutdown()) return;
                worker.execute(() -> {
                    String result = brain.apply(action.id, a.tweaks);
                    main.post(() -> {
                        if (!dialog.isShowing()) return;
                        say(result, false);
                        a.rebuildHere();
                    });
                });
            });
            row.addView(b, spaced());
        }
        talk.addView(row, MainActivity.lp(-2, -2, a.dp(6)));
        ((LinearLayout.LayoutParams) row.getLayoutParams()).gravity = Gravity.START;
        bottom();
    }

    private TextView say(String text, boolean mine) {
        TextView t = Ui.text(a, text, 14, Ui.TEXT, 500, 0);
        t.setGravity(Gravity.START);
        t.setPadding(a.dp(14), a.dp(10), a.dp(14), a.dp(10));
        t.setMaxWidth(a.dp(260));
        GradientDrawable g = new GradientDrawable();
        g.setColor(mine ? (Ui.MAIN & 0x00FFFFFF) | 0x99000000 : 0x1FFFFFFF);
        g.setCornerRadius(a.dp(18));
        t.setBackground(g);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.topMargin = a.dp(10);
        p.gravity = mine ? Gravity.END : Gravity.START;
        talk.addView(t, p);
        bottom();
        return t;
    }

    private void bottom() {
        scroll.post(() -> scroll.fullScroll(ScrollView.FOCUS_DOWN));
    }

    private TextView chip(String text) {
        TextView t = Ui.text(a, text, 12, Ui.TEXT, 700, 0);
        t.setGravity(Gravity.CENTER);
        t.setPadding(a.dp(14), a.dp(10), a.dp(14), a.dp(10));
        GradientDrawable g = new GradientDrawable();
        g.setColor(0x26FFFFFF);
        g.setCornerRadius(a.dp(18));
        t.setBackground(g);
        return t;
    }

    private LinearLayout.LayoutParams spaced() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.rightMargin = a.dp(8);
        return p;
    }
}
