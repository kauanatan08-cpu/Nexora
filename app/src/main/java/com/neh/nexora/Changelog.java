package com.neh.nexora;

/**
 * Novidades mostradas na primeira abertura depois de atualizar.
 * A cada versão nova: troque VERSION, ponha a lista nova no começo de HISTORY e mude o versionName
 * do app/build.gradle. Cada item é {título, explicação}.
 */
final class Changelog {
    static final String VERSION = "3.0.0";

    static final String[][] NOTES = {
            {"Modo Extremo", "Congela os outros apps, põe a tela em 480p e desliga o que sobra. "
                    + "O botão Descongelar volta tudo. Fica na aba Fortnite."},
            {"Modo Competição", "Pausa só os apps que você marcar, fixa o Hz no máximo e liga o Não perturbe."},
            {"Laboratório da Luli", "Teste 50%, 70%, 85% e o Extremo. Ela compara o que mediu e diz qual ganhou."},
            {"Check-up antes da partida", "A Luli avisa se o celular já está quente, carregando ou com pouca memória."},
            {"Alerta de calor", "Aviso na tela aos 40° e 42° de bateria."},
            {"Ping no monitor", "Mostra o ping da sua internet (não o do servidor do jogo)."},
            {"Gráfico ao vivo", "O FPS do último minuto dentro da boca da Luli."},
            {"Gasto de bateria", "Cada partida agora mostra quanto de bateria levou."},
            {"Atalho do Shizuku", "Um botão no painel de notificações para religar. Adicione em Ajustes."}};

    /** Versões anteriores: {versão, resumo}. */
    static final String[][] HISTORY = {
            {"2.6", "Luli ganhou nome, tamanho livre e o cartão de resultado com nota."},
            {"2.5", "A mascote no monitor, que abre a boca e vira o menu e sente o calor."},
            {"2.4", "Botão para religar a depuração e iniciar o Shizuku."},
            {"2.3", "Desligar a depuração sozinho depois de aplicar no Fortnite."},
            {"2.2", "Menu flutuante no monitor e janela de novidades."},
            {"2.1", "Biblioteca de jogos, medidor de FPS e histórico de partidas."}};
}
