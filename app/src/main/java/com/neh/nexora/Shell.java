package com.neh.nexora;

import android.content.ComponentName;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.os.IBinder;

import rikka.shizuku.Shizuku;

/** Ponte com o Shizuku. */
final class Shell {
    static final class Result {
        final int code;
        final String out;

        Result(int code, String out) {
            this.code = code;
            this.out = out;
        }

        boolean ok() {
            return code == 0;
        }
    }

    private static volatile IShell service;
    private static final Object LOCK = new Object();
    static Runnable onChange = () -> {};

    private static final Shizuku.UserServiceArgs ARGS = new Shizuku.UserServiceArgs(
            new ComponentName(BuildConfig.APPLICATION_ID, ShellService.class.getName()))
            .daemon(false).processNameSuffix("shell").version(BuildConfig.VERSION_CODE);

    private static final ServiceConnection CONNECTION = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder binder) {
            synchronized (LOCK) {
                service = IShell.Stub.asInterface(binder);
                LOCK.notifyAll();
            }
            onChange.run();
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            service = null;
            onChange.run();
        }
    };

    static boolean running() {
        try {
            return Shizuku.pingBinder();
        } catch (Throwable e) {
            return false;
        }
    }

    static boolean allowed() {
        return running() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
    }

    static void connect() {
        if (allowed() && service == null) {
            try {
                Shizuku.bindUserService(ARGS, CONNECTION);
            } catch (Throwable ignored) {
            }
        }
    }

    static String status() {
        if (!running()) return "Shizuku desligado · toque para ajuda";
        if (!allowed()) return "Toque para permitir o Shizuku";
        return "Shizuku conectado";
    }

    /** Chame fora da thread da interface. */
    static Result run(String command) {
        if (!allowed()) return new Result(-1, "Shizuku sem permissão ou desligado.");
        try {
            synchronized (LOCK) {
                if (service == null) {
                    connect();
                    LOCK.wait(8000);
                }
            }
            if (service == null) return new Result(-1, "O Shizuku não respondeu.");
            String raw = service.run(command);
            int cut = raw.indexOf('\n');
            return new Result(Integer.parseInt(raw.substring(0, cut)), raw.substring(cut + 1));
        } catch (Exception e) {
            return new Result(-1, e.toString());
        }
    }
}
