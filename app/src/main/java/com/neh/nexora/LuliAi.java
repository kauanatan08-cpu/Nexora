package com.neh.nexora;

import android.content.Context;

import com.google.mediapipe.tasks.genai.llminference.LlmInference;

import java.io.File;

/**
 * IA opcional: um modelo Gemma 3 1B que a própria pessoa baixa e escolhe. Roda no aparelho, sem internet.
 * Use sempre da mesma thread; só fica carregado enquanto o chat está aberto.
 */
final class LuliAi {
    private LlmInference engine;

    static File model(Context c) {
        return new File(c.getFilesDir(), "luli.task");
    }

    String ask(Context c, String facts, String question) {
        try {
            if (engine == null) {
                engine = LlmInference.createFromOptions(c.getApplicationContext(),
                        LlmInference.LlmInferenceOptions.builder()
                                .setModelPath(model(c).getAbsolutePath())
                                .setMaxTokens(1024)
                                .build());
            }
            String prompt = "Você é a Luli, a mascote do app Nexora, que ajuda em jogos no celular. "
                    + "Responda em português do Brasil, em no máximo 3 frases curtas. Use só os dados abaixo. "
                    + "Se não souber, diga que não sabe. Não invente números nem prometa FPS.\n\nDados:\n"
                    + facts + "\nPergunta: " + question;
            String out = engine.generateResponse(prompt);
            return out == null || out.trim().isEmpty() ? "Não consegui pensar em nada." : out.trim();
        } catch (Throwable e) {
            close();
            return "A IA não conseguiu rodar neste aparelho com esse arquivo.";
        }
    }

    void close() {
        try {
            if (engine != null) engine.close();
        } catch (Throwable ignored) {
        }
        engine = null;
    }
}
