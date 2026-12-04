package PortuSQL.CLI;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Properties;

/**
 * configuracoes persistentes da CLI PortuSQL.
 *
 * <p>guardadas em {@code ~/.portusql/cli/config.properties}; chaves
 * desconhecidas sao ignoradas. ajustaveis pela meta-comando {@code \config}.
 */
public final class ConfigCli {

    private static final Path ARQUIVO = Paths.get(
            System.getProperty("user.home"), ".portusql", "cli", "config.properties");

    private boolean mostrarSql = true;
    private boolean mostrarTempo = true;
    private int limiteLinhas = 1000;
    private boolean mostrarDiffDer = true;
    private boolean banner = true;

    public ConfigCli() {
    }

    /** carrega a configuracao do disco; usa padroes se o arquivo nao existir. */
    public static ConfigCli carregar() {
        ConfigCli config = new ConfigCli();
        if (!Files.isRegularFile(ARQUIVO)) {
            return config;
        }
        Properties props = new Properties();
        try (Reader leitor = Files.newBufferedReader(ARQUIVO, StandardCharsets.UTF_8)) {
            props.load(leitor);
            config.mostrarSql = Boolean.parseBoolean(props.getProperty("mostrarSql", "true"));
            config.mostrarTempo = Boolean.parseBoolean(props.getProperty("mostrarTempo", "true"));
            config.mostrarDiffDer = Boolean.parseBoolean(props.getProperty("mostrarDiffDer", "true"));
            config.banner = !valorDesliga(props.getProperty("banner", "auto"));
            config.limiteLinhas = Integer.parseInt(props.getProperty("limiteLinhas", "1000").trim());
        } catch (IOException | NumberFormatException e) {
            // mantem padroes se o arquivo estiver ilegivel
        }
        return config;
    }

    /** grava a configuracao atual em disco. */
    public void salvar() {
        Properties props = new Properties();
        props.setProperty("mostrarSql", Boolean.toString(mostrarSql));
        props.setProperty("mostrarTempo", Boolean.toString(mostrarTempo));
        props.setProperty("limiteLinhas", Integer.toString(limiteLinhas));
        props.setProperty("mostrarDiffDer", Boolean.toString(mostrarDiffDer));
        props.setProperty("banner", banner ? "auto" : "off");
        try {
            Files.createDirectories(ARQUIVO.getParent());
            try (Writer escritor = Files.newBufferedWriter(ARQUIVO, StandardCharsets.UTF_8)) {
                props.store(escritor, "Configurações da CLI PortuSQL");
            }
        } catch (IOException e) {
            // configuracao nao persistida; segue em memoria
        }
    }

    /** ajusta uma chave conhecida; devolve {@code false} se a chave nao existir. */
    public boolean definir(String chave, String valor) {
        switch (chave) {
            case "mostrarSql":
                mostrarSql = Boolean.parseBoolean(valor);
                return true;
            case "mostrarTempo":
                mostrarTempo = Boolean.parseBoolean(valor);
                return true;
            case "mostrarDiffDer":
                mostrarDiffDer = Boolean.parseBoolean(valor);
                return true;
            case "banner":
                banner = !valorDesliga(valor);
                return true;
            case "limiteLinhas":
                limiteLinhas = Math.max(0, Integer.parseInt(valor.trim()));
                return true;
            default:
                return false;
        }
    }

    /** resumo legivel da configuracao atual. */
    public String resumo() {
        return "mostrarSql=" + mostrarSql
                + ", mostrarTempo=" + mostrarTempo
                + ", limiteLinhas=" + limiteLinhas
                + ", mostrarDiffDer=" + mostrarDiffDer
                + ", banner=" + (banner ? "auto" : "off");
    }

    public boolean isMostrarSql() {
        return mostrarSql;
    }

    public void setMostrarSql(boolean mostrarSql) {
        this.mostrarSql = mostrarSql;
    }

    public boolean isMostrarTempo() {
        return mostrarTempo;
    }

    public void setMostrarTempo(boolean mostrarTempo) {
        this.mostrarTempo = mostrarTempo;
    }

    public int getLimiteLinhas() {
        return limiteLinhas;
    }

    public void setLimiteLinhas(int limiteLinhas) {
        this.limiteLinhas = Math.max(0, limiteLinhas);
    }

    public boolean isBanner() {
        return banner;
    }

    public void setBanner(boolean banner) {
        this.banner = banner;
    }

    public boolean isMostrarDiffDer() {
        return mostrarDiffDer;
    }

    public void setMostrarDiffDer(boolean mostrarDiffDer) {
        this.mostrarDiffDer = mostrarDiffDer;
    }

    private static boolean valorDesliga(String valor) {
        if (valor == null) {
            return false;
        }
        String v = valor.trim().toLowerCase();
        return v.equals("off") || v.equals("false") || v.equals("no")
                || v.equals("nao") || v.equals("não") || v.equals("0") || v.equals("none");
    }
}
