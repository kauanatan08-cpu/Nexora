package com.neh.nexora;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;
import android.widget.Toast;

/** Atalho no painel de notificações: liga a depuração e inicia o Shizuku. */
public class ShizukuTile extends TileService {
    private static volatile boolean running;
    private static volatile String status = "";

    @Override
    public void onStartListening() {
        show(Shell.running() ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
    }

    private void show(int state) {
        Tile t = getQsTile();
        if (t == null) return;
        t.setState(state);
        t.setSubtitle(running ? "Ligando…" : status);
        t.updateTile();
    }

    @Override
    public void onClick() {
        Context app = getApplicationContext();
        String token = app.getSharedPreferences("nexora", MODE_PRIVATE).getString(Reactivate.TOKEN, "");
        if (token.isEmpty()) {
            status = "Falta a senha";
            show(Tile.STATE_INACTIVE);
            say(app, "Abra o Nexora e salve a senha do Shizuku em Ajustes.");
            return;
        }
        if (!Reactivate.permitted(app) && !Shell.allowed()) {
            status = "Abra o app antes";
            show(Tile.STATE_INACTIVE);
            say(app, "Primeiro ligue o Shizuku e abra o Nexora uma vez.");
            return;
        }
        if (running) return;
        running = true;
        show(Tile.STATE_ACTIVE);
        say(app, "Ligando o Shizuku…");
        new Thread(() -> {
            Reactivate.grant(app);
            String result = Reactivate.run(app, token);
            running = false;
            boolean on = Shell.running();
            status = on ? "Ligado" : "Não deu";
            new Handler(Looper.getMainLooper()).post(() -> {
                show(on ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
                say(app, result);
            });
        }).start();
    }

    private static void say(Context c, String text) {
        Toast.makeText(c, text, Toast.LENGTH_LONG).show();
    }
}
