package PortuSQL.CLI;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import Conexao.Conexao;
import Conexao.DiffDer;
import Conexao.Executor;
import Conexao.MapaBanco;
import Conexao.Resultado;
import Engine.Lexer;
import Engine.Parser;
import Engine.Token;
import Engine.Tradutor;
import PortuSQL.PortuSQL.Atualizador;
import PortuSQL.PortuSQL.BuildInfo;
import PortuSQL.PortuSQL.Interpretador;
import PortuSQL.PortuSQL.ResultadoExecucao;

/**
 * laco interativo da CLI PortuSQL.
 *
 * <p>le comandos PortuSQL (multi-linha, {@code ;} final opcional) e
 * meta-comandos iniciados por {@code \}. historico persistido em
 * {@code ~/.portusql/cli/history}.
 *
 * <p>reimplementacao limpa e sincrona do REPL original: nao ha fila assincrona
 * nem cancelamento em andamento; {@code \parar} e aceito por compatibilidade.
 */
public final class Repl {

    private final ConfigCli config;
    private final List<String> historico = new ArrayList<>();
    private final BufferedReader leitor;
    private DiffDer ultimoDiff;
    private boolean executando = true;

    public Repl() {
        this.config = ConfigCli.carregar();
        this.leitor = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
    }

    /** inicia o laco ate {@code \sair} ou fim de entrada. */
    public void iniciar() {
        carregarHistoricoPersistido();
        String acumulado = "";
        try {
            while (executando) {
                String prompt = acumulado.isEmpty() ? promptPrincipal() : "   ...> ";
                System.out.print(prompt);
                System.out.flush();
                String linha = leitor.readLine();
                if (linha == null) {
                    break; // EOF (Ctrl+D ou fim do pipe)
                }
                String aparada = linha.trim();
                if (acumulado.isEmpty() && aparada.startsWith("\\")) {
                    tratarMeta(aparada);
                    continue;
                }
                if (aparada.isEmpty() && acumulado.isEmpty()) {
                    continue;
                }
                acumulado = acumulado + linha + "\n";
                if (comandoCompleto(acumulado)) {
                    executarComando(acumulado);
                    acumulado = "";
                }
            }
        } catch (IOException e) {
            System.out.println("Entrada encerrada: " + e.getMessage());
        } finally {
            salvarHistoricoPersistido();
            config.salvar();
            try {
                Conexao.fecharConexao();
            } catch (SQLException e) {
                // encerrando; nada a fazer
            }
            System.out.println("Até mais.");
        }
    }

    // ---------- execucao ----------

    private void executarComando(String texto) {
        String comando = removerPontoEVirgulaFinal(texto.trim());
        if (comando.isBlank()) {
            return;
        }
        // linha so de comentario nao gera token; ignora silenciosamente
        try {
            if (new Lexer(comando).tokenizar().isEmpty()) {
                return;
            }
        } catch (Exception e) {
            // deixa o interpretador reportar o erro de sintaxe
        }
        historico.add(comando);
        MapaBanco antes = lerMapaSeguro();
        try {
            ResultadoExecucao resultado = Interpretador.executar(comando);
            System.out.println(Renderizador.resultado(resultado, config));
        } catch (Exception e) {
            System.out.println(Renderizador.erro(e));
        }
        MapaBanco depois = lerMapaSeguro();
        ultimoDiff = DiffDer.entre(antes, depois);
        if (config.isMostrarDiffDer() && ultimoDiff != null && !ultimoDiff.vazio()) {
            System.out.println(Renderizador.diff(ultimoDiff));
        }
    }

    // ---------- meta-comandos ----------

    private void tratarMeta(String linha) throws IOException {
        String corpo = linha.substring(1).trim();
        String[] partes = corpo.split("\\s+", 2);
        String cmd = partes[0];
        String arg = partes.length > 1 ? partes[1].trim() : "";

        switch (cmd) {
            case "ajuda":
            case "help":
                System.out.println(Renderizador.ajuda());
                break;
            case "sair":
            case "quit":
            case "exit":
                executando = false;
                break;
            case "bancos":
                System.out.println(Renderizador.lista("Bancos em ~/.portusql", Conexao.listarBancos()));
                break;
            case "usar":
                if (arg.isEmpty()) {
                    System.out.println("Uso: \\usar <banco>");
                } else {
                    abrirBanco(arg);
                }
                break;
            case "criar":
                if (arg.isEmpty()) {
                    System.out.println("Uso: \\criar <banco>");
                } else {
                    abrirBanco(arg);
                    System.out.println("Banco '" + arg + "' criado/selecionado.");
                }
                break;
            case "excluir":
                excluirBanco(arg);
                break;
            case "tabelas":
                System.out.println(Renderizador.lista("Tabelas", listarSeguro(Conexao::listarTabelas)));
                break;
            case "visoes":
                System.out.println(Renderizador.lista("Visões", listarSeguro(Conexao::listarVisoes)));
                break;
            case "funcoes":
                System.out.println(Renderizador.lista("Funções", listarSeguro(Conexao::listarFuncoes)));
                break;
            case "gatilhos":
                System.out.println(Renderizador.lista("Gatilhos", listarSeguro(Conexao::listarGatilhos)));
                break;
            case "colunas":
                if (arg.isEmpty()) {
                    System.out.println("Uso: \\colunas <tabela>");
                } else {
                    System.out.println(Renderizador.lista("Colunas de " + arg, listarColunasSeguro(arg)));
                }
                break;
            case "der":
                if ("diff".equals(arg)) {
                    System.out.println(Renderizador.diff(ultimoDiff));
                } else {
                    System.out.println(Renderizador.der(lerMapaSeguro()));
                }
                break;
            case "historico":
                imprimirHistorico();
                break;
            case "salvar":
                salvarHistorico(arg);
                break;
            case "abrir":
                abrirArquivo(arg);
                break;
            case "plano":
                plano(arg);
                break;
            case "parar":
                // reimplementacao sincrona: nada em andamento para interromper
                System.out.println("Nada em execução.");
                break;
            case "config":
                configurar(arg);
                break;
            case "pasta":
                mostrarPasta();
                break;
            case "atualizacao":
                verificarAtualizacao();
                break;
            case "sobre":
                System.out.println("PortuSQL CLI " + BuildInfo.versao()
                        + "\nSQL em português sobre H2 embarcado."
                        + "\nBancos em " + Conexao.getPastaBase()
                        + "\n\\ajuda para ver os comandos.");
                break;
            default:
                System.out.println("Meta-comando desconhecido: \\" + cmd + " (use \\ajuda)");
                break;
        }
    }

    private void abrirBanco(String nome) {
        try {
            Conexao.obterConexao(nome);
        } catch (SQLException e) {
            System.out.println(Renderizador.erro(e));
        }
    }

    private void excluirBanco(String nome) throws IOException {
        if (nome.isEmpty()) {
            System.out.println("Uso: \\excluir <banco>");
            return;
        }
        System.out.print("Excluir o banco '" + nome + "'? (sim/não) ");
        System.out.flush();
        String resposta = leitor.readLine();
        if (resposta != null && resposta.trim().equalsIgnoreCase("sim")) {
            try {
                boolean excluido = Conexao.excluirBanco(nome);
                System.out.println(excluido ? "Banco excluído." : "Banco não encontrado.");
            } catch (SQLException e) {
                System.out.println(Renderizador.erro(e));
            }
        } else {
            System.out.println("Cancelado.");
        }
    }

    private void imprimirHistorico() {
        if (historico.isEmpty()) {
            System.out.println("Histórico vazio.");
            return;
        }
        for (int i = 0; i < historico.size(); i++) {
            System.out.println((i + 1) + "  " + historico.get(i).replace("\n", " "));
        }
    }

    private void salvarHistorico(String arquivo) {
        if (arquivo.isEmpty()) {
            System.out.println("Uso: \\salvar <arquivo>");
            return;
        }
        try {
            List<String> linhas = new ArrayList<>();
            for (String cmd : historico) {
                linhas.add(cmd);
            }
            Files.write(Paths.get(arquivo), linhas, StandardCharsets.UTF_8);
            System.out.println("Histórico salvo em " + arquivo);
        } catch (IOException e) {
            System.out.println(Renderizador.erro(e));
        }
    }

    private void abrirArquivo(String arquivo) throws IOException {
        if (arquivo.isEmpty()) {
            System.out.println("Uso: \\abrir <arquivo>");
            return;
        }
        Path caminho = Paths.get(arquivo);
        if (!Files.isRegularFile(caminho)) {
            System.out.println("Arquivo não encontrado: " + arquivo);
            return;
        }
        String conteudo = Files.readString(caminho, StandardCharsets.UTF_8);
        String acumulado = "";
        for (String linha : conteudo.split("\\R", -1)) {
            acumulado = acumulado + linha + "\n";
            if (comandoCompleto(acumulado)) {
                executarComando(acumulado);
                acumulado = "";
            }
        }
        if (!acumulado.isBlank()) {
            executarComando(acumulado);
        }
    }

    private void plano(String comando) {
        if (comando.isEmpty()) {
            System.out.println("Uso: \\plano <comando>");
            return;
        }
        try {
            List<Token> tokens = new Lexer(comando).tokenizar();
            String sql = new Tradutor().traducao(new Parser(tokens).parserComando());
            String explain = "EXPLAIN " + removerPontoEVirgulaFinal(sql.trim());
            Resultado resultado = new Executor().executar(explain);
            for (List<Object> linha : resultado.getLinhas()) {
                System.out.println(linha);
            }
        } catch (Exception e) {
            System.out.println(Renderizador.erro(e));
        }
    }

    private void configurar(String arg) {
        if (arg.isEmpty()) {
            System.out.println(config.resumo());
            return;
        }
        String[] partes = arg.split("\\s+", 2);
        if (partes.length < 2) {
            System.out.println("Uso: \\config <chave> <valor>"
                    + " (mostrarSql, mostrarTempo, limiteLinhas, mostrarDiffDer, banner)");
            return;
        }
        try {
            if (config.definir(partes[0], partes[1])) {
                System.out.println("OK: " + partes[0] + "=" + partes[1]);
            } else {
                System.out.println("Chave desconhecida: " + partes[0]);
            }
        } catch (NumberFormatException e) {
            System.out.println("Valor numérico inválido: " + partes[1]);
        }
    }

    private void mostrarPasta() {
        String pasta = Conexao.getPastaBase();
        System.out.println(pasta);
        try {
            java.io.File dir = new java.io.File(pasta);
            if (java.awt.Desktop.isDesktopSupported() && dir.isDirectory()) {
                java.awt.Desktop.getDesktop().open(dir);
            }
        } catch (Exception e) {
            // ambiente sem suporte a desktop; o caminho ja foi impresso
        }
    }

    private void verificarAtualizacao() {
        try {
            Optional<Atualizador.InfoVersao> info = Atualizador.verificar();
            if (info.isPresent()) {
                System.out.println("PortuSQL " + info.get().versao() + " disponível."
                        + "\nNotas: " + info.get().notas());
            } else {
                System.out.println("Você está na versão mais recente (" + BuildInfo.versao() + ").");
            }
        } catch (Exception e) {
            System.out.println("Não foi possível verificar atualizações: " + e.getMessage());
        }
    }

    // ---------- historico persistido ----------

    private Path arquivoHistorico() {
        return Paths.get(Conexao.getPastaBase(), "cli", "history");
    }

    private void carregarHistoricoPersistido() {
        try {
            Path arquivo = arquivoHistorico();
            if (Files.isRegularFile(arquivo)) {
                historico.addAll(Files.readAllLines(arquivo, StandardCharsets.UTF_8));
            }
        } catch (IOException e) {
            // sem historico persistido
        }
    }

    private void salvarHistoricoPersistido() {
        try {
            Path arquivo = arquivoHistorico();
            Files.createDirectories(arquivo.getParent());
            Files.write(arquivo, historico, StandardCharsets.UTF_8);
        } catch (IOException e) {
            // nao persistir historico
        }
    }

    // ---------- apoio ----------

    private String promptPrincipal() {
        String banco = Conexao.getNomeBancoAtual();
        return (banco == null || banco.isEmpty()) ? "portusql> " : "portusql(" + banco + ")> ";
    }

    private MapaBanco lerMapaSeguro() {
        try {
            String banco = Conexao.getNomeBancoAtual();
            return MapaBanco.ler(banco == null ? "portusql" : banco);
        } catch (Exception e) {
            return MapaBanco.vazio(Conexao.getNomeBancoAtual());
        }
    }

    private List<String> listarSeguro(ListadorSql listador) {
        try {
            String banco = Conexao.getNomeBancoAtual();
            return listador.listar(banco == null ? "portusql" : banco);
        } catch (SQLException e) {
            return List.of();
        }
    }

    private List<String> listarColunasSeguro(String tabela) {
        try {
            String banco = Conexao.getNomeBancoAtual();
            return Conexao.listarColunas(banco == null ? "portusql" : banco, tabela);
        } catch (SQLException e) {
            return List.of();
        }
    }

    @FunctionalInterface
    private interface ListadorSql {
        List<String> listar(String banco) throws SQLException;
    }

    private static String removerPontoEVirgulaFinal(String sql) {
        String s = sql.stripTrailing();
        if (s.endsWith(";")) {
            s = s.substring(0, s.length() - 1).stripTrailing();
        }
        return s;
    }

    /**
     * comando completo quando aspas fechadas, sem bloco de comentario aberto
     * e parenteses equilibrados (ignorando string e comentarios).
     */
    private static boolean comandoCompleto(String s) {
        boolean emString = false;
        boolean emLinha = false;
        boolean emBloco = false;
        int paren = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            char prox = i + 1 < s.length() ? s.charAt(i + 1) : '\0';
            if (emLinha) {
                if (c == '\n') {
                    emLinha = false;
                }
                continue;
            }
            if (emBloco) {
                if (c == '*' && prox == '/') {
                    emBloco = false;
                    i++;
                }
                continue;
            }
            if (emString) {
                if (c == '\'' && prox == '\'') {
                    i++; // escape '' em SQL
                } else if (c == '\'') {
                    emString = false;
                }
                continue;
            }
            if (c == '-' && prox == '-') {
                emLinha = true;
                i++;
                continue;
            }
            if (c == '/' && prox == '*') {
                emBloco = true;
                i++;
                continue;
            }
            if (c == '\'') {
                emString = true;
                continue;
            }
            if (c == '(') {
                paren++;
            } else if (c == ')') {
                paren--;
            }
        }
        return !emString && !emBloco && paren <= 0;
    }
}
