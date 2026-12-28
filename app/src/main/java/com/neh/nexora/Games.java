package com.neh.nexora;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Biblioteca: quais apps instalados são jogos. */
final class Games {
    static final class Game {
        final String pkg, name;
        final Drawable icon;

        Game(String pkg, String name, Drawable icon) {
            this.pkg = pkg;
            this.name = name;
            this.icon = icon;
        }
    }

    /** games = true devolve a biblioteca; false devolve os apps que ficaram de fora. */
    static List<Game> list(Context c, boolean games) {
        PackageManager pm = c.getPackageManager();
        SharedPreferences p = c.getSharedPreferences("nexora", Context.MODE_PRIVATE);
        Set<String> added = p.getStringSet("added_games", new HashSet<>());
        Set<String> hidden = p.getStringSet("hidden_games", new HashSet<>());
        List<Game> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        for (ResolveInfo r : pm.queryIntentActivities(launcher, 0)) {
            ApplicationInfo a = r.activityInfo.applicationInfo;
            if (a.packageName.equals(c.getPackageName()) || !seen.add(a.packageName)) continue;
            @SuppressWarnings("deprecation")
            boolean flagged = a.category == ApplicationInfo.CATEGORY_GAME || (a.flags & ApplicationInfo.FLAG_IS_GAME) != 0;
            boolean game = !hidden.contains(a.packageName)
                    && (flagged || added.contains(a.packageName) || a.packageName.equals(Tweaks.FORTNITE));
            if (game == games) out.add(new Game(a.packageName, a.loadLabel(pm).toString(), a.loadIcon(pm)));
        }
        out.sort((x, y) -> x.pkg.equals(Tweaks.FORTNITE) ? -1 : y.pkg.equals(Tweaks.FORTNITE) ? 1
                : x.name.compareToIgnoreCase(y.name));
        return out;
    }

    static void set(Context c, String pkg, boolean inLibrary) {
        SharedPreferences p = c.getSharedPreferences("nexora", Context.MODE_PRIVATE);
        Set<String> added = new HashSet<>(p.getStringSet("added_games", new HashSet<>()));
        Set<String> hidden = new HashSet<>(p.getStringSet("hidden_games", new HashSet<>()));
        if (inLibrary) {
            added.add(pkg);
            hidden.remove(pkg);
        } else {
            added.remove(pkg);
            hidden.add(pkg);
        }
        p.edit().putStringSet("added_games", added).putStringSet("hidden_games", hidden).apply();
    }

    static final class Memory {
        final String pkg;
        final long mb;

        Memory(String pkg, long mb) {
            this.pkg = pkg;
            this.mb = mb;
        }
    }

    /** Apps instalados por você que estão na memória, do maior para o menor. Precisa do Shizuku. */
    static List<Memory> memory() {
        List<Memory> found = new ArrayList<>();
        String third = "\n" + Shell.run("pm list packages -3").out + "\n";
        String out = Shell.run("dumpsys meminfo").out;
        int from = out.indexOf("Total PSS by process");
        if (from < 0) return found;
        Matcher m = Pattern.compile("([0-9,]+)K: (\\S+) \\(pid").matcher(out.substring(from));
        Set<String> seen = new HashSet<>();
        while (m.find()) {
            String pkg = m.group(2).split(":")[0];
            if (!third.contains("\npackage:" + pkg + "\n") || !seen.add(pkg)) continue;
            found.add(new Memory(pkg, Long.parseLong(m.group(1).replace(",", "")) / 1024));
        }
        return found;
    }

    static String name(Context c, String pkg) {
        try {
            PackageManager pm = c.getPackageManager();
            return pm.getApplicationInfo(pkg, 0).loadLabel(pm).toString();
        } catch (PackageManager.NameNotFoundException e) {
            return pkg;
        }
    }
}
