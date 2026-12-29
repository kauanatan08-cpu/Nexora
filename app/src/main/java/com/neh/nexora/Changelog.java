package com.neh.nexora;

/**
 * Novidades mostradas na primeira abertura depois de atualizar.
 * A cada versão nova: troque VERSION e NOTES (junto com o versionName do app/build.gradle).
 */
final class Changelog {
    static final String VERSION = "2.4.0";

    static final String[] NOTES = {
            "Botão Reativar Shizuku (na aba Início e em Ajustes): liga a depuração e inicia o Shizuku num toque.",
            "Precisa do Shizuku do thedjchi e da senha dele (View intents), colada uma vez só.",
            "Precisa de Wi-Fi ligado."};

    static String text() {
        return "• " + String.join("\n\n• ", NOTES);
    }
}
