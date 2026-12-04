package PortuSQL.CLI;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import Conexao.DiffDer;
import Conexao.MapaBanco;
import Conexao.Resultado;
import PortuSQL.PortuSQL.Formatador;
import PortuSQL.PortuSQL.ResultadoExecucao;

/**
 * formata resultados, erros e listagens da CLI como texto puro.
 *
 * <p>os formatos replicam a saida da CLI PortuSQL: resultado de consulta via
 * {@link Formatador#consulta(Resultado)}, {@code N linha(s)} /
 * {@code N linha(s) afetada(s).}, {@code | X ms} e {@code SQL: ...} conforme
 * a {@link ConfigCli}.
 */
public final class Renderizador {

    private Renderizador() {
    }

    /** resultado completo de um comando executado. */
    public static String resultado(ResultadoExecucao execucao, ConfigCli config) {
        StringBuilder saida = new StringBuilder();
        Resultado resultado = execucao.getResultado();
        if (resultado.isConsulta()) {
            saida.append(Formatador.consulta(resultado));
            saida.append(resultado.getLinhas().size()).append(" linha(s)");
        } else {
            saida.append(resultado.getLinhasAfetadas()).append(" linha(s) afetada(s).");
        }
        if (config.isMostrarTempo()) {
            saida.append(" | ").append(execucao.getMilissegundos()).append(" ms");
        }
        if (config.isMostrarSql()) {
            saida.append("\nSQL: ").append(execucao.getSqlH2());
        }
        return saida.toString();
    }

    /** erro de execucao formatado. */
    public static String erro(Exception e) {
        return "ERRO: " + e.getMessage();
    }

    /** lista com titulo; {@code titulo (vazio)} quando nao ha itens. */
    public static String lista(String titulo, List<String> itens) {
        if (itens == null || itens.isEmpty()) {
            return titulo + " (vazio)";
        }
        StringBuilder saida = new StringBuilder(titulo).append(":\n");
        for (String item : itens) {
            saida.append("  - ").append(item).append('\n');
        }
        return saida.toString().stripTrailing();
    }

    /** DER textual do banco: tabelas, colunas, chaves e relacionamentos. */
    public static String der(MapaBanco mapa) {
        StringBuilder saida = new StringBuilder();
        saida.append("DER do banco '").append(mapa.banco()).append("'\n");
        for (MapaBanco.TabelaDer tabela : mapa.tabelas()) {
            saida.append("\n[TABELA] ").append(tabela.nome()).append('\n');
            for (MapaBanco.ColunaDer coluna : tabela.colunas()) {
                saida.append("  - ").append(coluna.nome()).append(' ').append(coluna.tipo());
                if (coluna.chavePrimaria()) {
                    saida.append(" PK");
                }
                String destino = fkDestino(mapa.relacionamentos(), tabela.nome(), coluna.nome());
                if (destino != null) {
                    saida.append(" FK -> ").append(destino);
                }
                saida.append('\n');
            }
        }
        if (!mapa.relacionamentos().isEmpty()) {
            saida.append("\nRelacionamentos:\n");
            for (MapaBanco.RelacionamentoDer rel : mapa.relacionamentos()) {
                saida.append("  - ")
                        .append(rel.tabelaOrigem()).append('.').append(rel.colunaOrigem())
                        .append(" -> ")
                        .append(rel.tabelaDestino()).append('.').append(rel.colunaDestino())
                        .append('\n');
            }
        }
        return saida.toString().stripTrailing();
    }

    private static String fkDestino(List<MapaBanco.RelacionamentoDer> relacionamentos,
            String tabela, String coluna) {
        for (MapaBanco.RelacionamentoDer rel : relacionamentos) {
            if (rel.tabelaOrigem().equalsIgnoreCase(tabela)
                    && rel.colunaOrigem().equalsIgnoreCase(coluna)) {
                return rel.tabelaDestino() + "." + rel.colunaDestino();
            }
        }
        return null;
    }

    /** diff de esquema; informa quando nao ha mudancas. */
    public static String diff(DiffDer diff) {
        if (diff == null || diff.vazio()) {
            return "Sem mudanças de esquema.";
        }
        return diff.resumo();
    }

    /** logo ASCII art de inicializacao (recurso {@code portusql-cli-logo.txt}). */
    public static String logo() {
        try (InputStream in = Renderizador.class.getResourceAsStream("/portusql-cli-logo.txt")) {
            if (in != null) {
                return new String(in.readAllBytes(), StandardCharsets.UTF_8).stripTrailing();
            }
        } catch (IOException e) {
            // cai no texto embutido abaixo
        }
        return """
                 ___         _        ___  ___  _
                | _ \\___ _ _| |_ _  _/ __|/ _ \\| |
                |  _/ _ \\ '_|  _| || \\__ \\ (_) | |__
                |_| \\___/_|  \\__|\\_,_|___/\\__\\_\\____|""";
    }

    /** texto da meta-comando \\ajuda. */
    public static String ajuda() {
        return """
                Comandos da CLI (prefixo \\):
                  \\ajuda                         Mostra esta ajuda
                  \\sair                          Encerra a CLI
                  \\bancos                        Lista bancos em ~/.portusql
                  \\usar <banco>                  Abre/seleciona um banco
                  \\criar <banco>                 Cria/seleciona um banco
                  \\excluir <banco>               Exclui um banco (pede confirmação)
                  \\tabelas                       Lista tabelas do banco atual
                  \\visoes                        Lista visões do banco atual
                  \\funcoes                       Lista funções do banco atual
                  \\gatilhos                      Lista gatilhos do banco atual
                  \\colunas <tabela>              Lista colunas de uma tabela/visão
                  \\der                           Mostra o DER textual do banco atual
                  \\der diff                      Mostra o último diff de esquema
                  \\historico                     Mostra histórico de comandos
                  \\salvar <arquivo>              Salva histórico de comandos em arquivo
                  \\abrir <arquivo>               Carrega e executa comandos de um arquivo
                  \\plano <comando>               Mostra plano (EXPLAIN) do SQL traduzido
                  \\parar                         Interrompe execução em andamento
                  \\config                        Mostra configurações
                  \\config <chave> <valor>        Altera configuração (mostrarSql, mostrarTempo, limiteLinhas, mostrarDiffDer, banner)
                  \\pasta                         Mostra/abre pasta dos bancos
                  \\atualizacao                   Verifica atualizações
                  \\sobre                         Informações do PortuSQL

                Qualquer outra linha é executada como comando PortuSQL.
                Comandos podem terminar com ';' (o ';' final é ignorado).""";
    }
}
