package PortuSQL.CLI;

import PortuSQL.PortuSQL.Atualizador;
import PortuSQL.PortuSQL.BuildInfo;

/**
 * ponto de entrada da CLI PortuSQL (terminal, sem interface grafica).
 *
 * <p>uso: {@code java -cp PortuSQL-CLI-<versao>.jar PortuSQL.CLI.Main}
 * ou, no jar de CLI com manifesto proprio, {@code java -jar PortuSQL-CLI-<versao>.jar}.
 */
public final class Main {

    private Main() {
    }

    public static void main(String[] args) {
        if (ConfigCli.carregar().isBanner()) {
            System.out.println(Renderizador.logo());
        }
        System.out.println("PortuSQL CLI " + BuildInfo.versao());
        System.out.println("Digite \\ajuda para ver os comandos. Digite \\sair para encerrar.");

        // verificacao de atualizacoes em segundo plano; nunca bloqueia a CLI
        Atualizador.verificarEmSegundoPlano(info ->
                System.out.println("\n[atualização] PortuSQL " + info.versao()
                        + " disponível. Notas: " + info.notas()
                        + "\nUse \\atualizacao para ver detalhes."));
        Atualizador.verificarEnquantoAberto(info -> {
            // re-verificacao periodica silenciosa; aviso ja emitido acima
        });

        new Repl().iniciar();
    }
}
