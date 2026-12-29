package com.neh.nexora;

/**
 * Novidades mostradas na primeira abertura depois de atualizar.
 * A cada versão nova: troque VERSION e NOTES (junto com o versionName do app/build.gradle).
 */
final class Changelog {
    static final String VERSION = "2.5.1";

    static final String[] NOTES = {
            "O mascote agora vem menor, e o tamanho se ajusta num controle em Ajustes > Tamanho do mascote.",
            "Números mais legíveis no mascote pequeno, sem bater nas sobrancelhas."};

    static String text() {
        return "• " + String.join("\n\n• ", NOTES);
    }
}
