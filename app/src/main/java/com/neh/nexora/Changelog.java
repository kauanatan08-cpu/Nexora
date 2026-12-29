package com.neh.nexora;

/**
 * Novidades mostradas na primeira abertura depois de atualizar.
 * A cada versão nova: troque VERSION e NOTES (junto com o versionName do app/build.gradle).
 */
final class Changelog {
    static final String VERSION = "2.6.0";

    static final String[] NOTES = {
            "A mascote agora tem nome: Luli.",
            "Tamanho da Luli bem mais livre, do minúsculo ao gigante, com prévia em Ajustes.",
            "Cartão da Luli: abra uma partida no histórico para ver a nota, de S a D, e compartilhar."};

    static String text() {
        return "• " + String.join("\n\n• ", NOTES);
    }
}
