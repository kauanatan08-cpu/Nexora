package com.neh.nexora;

import android.app.ActivityManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.StatFs;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * As regras da Luli: olham o que foi medido no aparelho e respondem, com um ajuste sugerido quando há.
 * Não usa internet nem IA. Também monta o resumo que a IA recebe.
 */
final class Brain {
    static final String LAG = "Tá travando", HOT = "Tá quente", MEMORY = "Libera memória",
            SETTINGS = "Qual ajuste uso?", LOWER = "Baixar resolução", BACK = "Voltar ao normal";

    /** Ajustes que a Luli pode sugerir. Nada é aplicado sem a pessoa tocar no botão. */
    static final String PRESET = "preset", RAM = "ram", DND = "dnd", DIM = "dim", HZ60 = "hz60",
            R720 = "r720", R600 = "r600", R540 = "r540", RESTORE = "restore";

    static final class Action {
        final String id, label;

        Action(String id, String label) {
            this.id = id;
            this.label = label;
        }
    }

    static final class Answer {
        final String text;
        final List<Action> actions = new ArrayList<>();

        Answer(String text) {
            this.text = text;
        }

        Answer with(String id, String label) {
            actions.add(new Action(id, label));
            return this;
        }
    }

    private final Context c;
    private final SharedPreferences p;

    Brain(Context context) {
        c = context;
        p = context.getSharedPreferences("nexora", Context.MODE_PRIVATE);
    }

    private static String plain(String s) {
        return Normalizer.normalize(s.toLowerCase(Locale.ROOT), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    }

    /** Qual botão a frase parece pedir, ou null. */
    static String topic(String question) {
        String q = plain(question);
        if (q.matches(".*(voltar|desfaz|normal).*")) return BACK;
        if (q.matches(".*(resolucao).*")) return LOWER;
        if (q.matches(".*(quente|esquent|calor|temperatura).*")) return HOT;
        if (q.matches(".*(memoria|\\bram\\b|limpa).*")) return MEMORY;
        if (q.matches(".*(trav|lag|engasg|queda|caindo|lento|fps).*")) return LAG;
        if (q.matches(".*(ajuste|configur|melhor|preset|otimiz).*")) return SETTINGS;
        return null;
    }

    private Session last() {
        List<Session> past = Session.list(c, Tweaks.FORTNITE);
        return past.isEmpty() ? null : past.get(0);
    }

    private float temp() {
        return new Monitor(c).batteryTemp();
    }

    private ActivityManager.MemoryInfo memory() {
        return new Monitor(c).memory();
    }

    private long freeStorageGb() {
        return new StatFs(c.getFilesDir().getPath()).getAvailableBytes() / 1_000_000_000L;
    }

    private int storageUsed() {
        StatFs s = new StatFs(c.getFilesDir().getPath());
        return (int) (100 - s.getAvailableBytes() * 100 / s.getTotalBytes());
    }

    Answer answer(String topic) {
        float temp = temp();
        ActivityManager.MemoryInfo m = memory();
        Session s = last();
        if (HOT.equals(topic)) {
            String now = "A bateria está em " + Math.round(temp) + "°. ";
            if (temp < 38) return new Answer(now + "Por enquanto está de boa.");
            return new Answer(now + "Tira a capinha, não joga carregando e abaixa o peso do jogo.")
                    .with(DIM, "Baixar brilho").with(HZ60, "Tela em 60 Hz").with(R600, "Tela em 600p");
        }
        if (MEMORY.equals(topic)) {
            return new Answer(String.format(new Locale("pt", "BR"), "Tem %.1f GB de RAM livre de %d GB.",
                    m.availMem / 1e9f, Math.round(m.totalMem / 1e9f))).with(RAM, "Liberar RAM");
        }
        if (LOWER.equals(topic)) {
            return new Answer("Escolhe o tamanho. Muda na hora, sem fechar o jogo, e a imagem fica mais borrada.")
                    .with(R720, "720p").with(R600, "600p").with(R540, "540p");
        }
        if (BACK.equals(topic)) {
            if (new Boost(c).active().isEmpty()) return new Answer("Não tem nada meu pra desfazer.");
            return new Answer("Volto tudo que eu e os modos mudamos?").with(RESTORE, "Voltar tudo");
        }
        if (LAG.equals(topic)) return lag(temp, m, s);
        return new Answer("Para um jogo estável, eu começo com 600p, 30 FPS e resolução interna 30%. "
                + "Vale a partir da próxima vez que aplicar. O Laboratório mostra se dá pra subir.")
                .with(PRESET, "Usar esse ajuste");
    }

    private Answer lag(float temp, ActivityManager.MemoryInfo m, Session s) {
        if (temp >= 40) {
            return new Answer("O mais provável é calor: a bateria está em " + Math.round(temp) + "°.")
                    .with(HZ60, "Tela em 60 Hz").with(R600, "Tela em 600p").with(DIM, "Baixar brilho");
        }
        if (m.lowMemory || m.availMem < m.totalMem * .15) {
            return new Answer("A memória está apertada agora.").with(RAM, "Liberar RAM");
        }
        if (storageUsed() >= 90) {
            return new Answer("Teu armazenamento está " + storageUsed() + "% cheio (" + freeStorageGb()
                    + " GB livres). Isso faz o celular engasgar: apaga o que não usa.");
        }
        if (s != null && s.dropsHeat > s.dropsRam && s.dropsHeat > s.dropsOther) {
            return new Answer("Na última partida as quedas vieram junto com aquecimento (máximo "
                    + Math.round(s.maxTemp) + "°). Limite em 30 FPS ajuda.").with(PRESET, "Usar 30 FPS");
        }
        if (s != null && s.dropsRam > s.dropsOther) {
            return new Answer("Na última partida as quedas vieram junto com pouca RAM.").with(RAM, "Liberar RAM");
        }
        return new Answer("Não achei uma causa certa. Tenta o ajuste leve e compara no Laboratório.")
                .with(PRESET, "Usar ajuste leve").with(RAM, "Liberar RAM");
    }

    /** Os números que a IA pode usar. */
    String facts() {
        StringBuilder out = new StringBuilder();
        ActivityManager.MemoryInfo m = memory();
        out.append("- Bateria agora: ").append(Math.round(temp())).append(" graus\n");
        out.append(String.format(Locale.US, "- RAM livre: %.1f GB de %d GB\n", m.availMem / 1e9f,
                Math.round(m.totalMem / 1e9f)));
        out.append("- Armazenamento: ").append(storageUsed()).append("% cheio\n");
        out.append("- Ajuste do Fortnite: resolução interna ").append(p.getInt("scale", 100)).append("%, limite ")
                .append(p.getInt("fps", 0) == 0 ? "livre" : p.getInt("fps", 0) + " FPS").append('\n');
        Session s = last();
        if (s == null) {
            out.append("- Nenhuma partida gravada\n");
        } else {
            out.append("- Última partida: ").append(s.duration()).append(", ")
                    .append(s.fps > 0 ? Math.round(s.fps) + " FPS de média" : "FPS não medido")
                    .append(", máximo ").append(Math.round(s.maxTemp)).append(" graus\n");
        }
        return out.toString();
    }

    /** Aplica um ajuste. Roda fora da thread da interface; devolve a frase de resultado. */
    String apply(String id, Tweaks tweaks) {
        if (PRESET.equals(id)) {
            p.edit().putString("preset", "recommended").putBoolean("android_mode", false).putInt("width", 600)
                    .putInt("scale", 30).putInt("fps", 30).putInt("dpi", 0).putBoolean("clean", true)
                    .putBoolean("fixed", false).apply();
            return "Salvo na aba Fortnite. Toque em Aplicar e jogar para valer.";
        }
        if (!Shell.allowed()) return "Preciso do Shizuku ligado para isso.";
        if (RAM.equals(id)) {
            tweaks.cleanRam();
            return "RAM liberada.";
        }
        Boost boost = new Boost(c);
        if (RESTORE.equals(id)) return boost.restore() ? "Voltei tudo." : "Faltou desfazer algo, tenta de novo.";
        return boost.luli(id) ? "Feito. Para desfazer, é só pedir para voltar ao normal."
                : "O celular não deixou fazer isso.";
    }
}
