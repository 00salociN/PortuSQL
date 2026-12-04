# PortuSQL CLI 1.1.1

Release **própria da CLI**: uma versão usável só de terminal (sem interface gráfica), baseada em todos os arquivos que fazem o CLI funcionar.

## Uso

Java 17+:

```bash
java -jar PortuSQL-CLI-1.1.1.jar
```

Depois, no prompt `portusql>`:

```text
CRIAR TABELA alunos (id inteiro CHAVE PRIMARIA, nome texto NAO NULO, idade inteiro);
INSERIR (id, nome, idade) EM alunos VALORES (1, 'Ana', 20);
SELECIONAR nome, idade DE alunos ONDE idade > 18;
```

- comandos PortuSQL em português; `;` final é opcional; comandos multi-linha; comentários `--` e `/* ... */`;
- `\ajuda` lista os meta-comandos: `\bancos`, `\usar`, `\criar`, `\excluir`, `\tabelas`, `\visoes`, `\funcoes`, `\gatilhos`, `\colunas`, `\der`, `\der diff`, `\historico`, `\salvar`, `\abrir`, `\plano`, `\parar`, `\config`, `\pasta`, `\atualizacao`, `\sobre`; `\sair` encerra;
- bancos H2 embarcados em `~/.portusql`; configuração da CLI em `~/.portusql/cli/config.properties`; histórico em `~/.portusql/cli/history`;
- motor `PortuSQL.PortuSQL.Interpretador` (Lexer → Parser → Tradutor → Executor), H2 embutido no `.jar`, versão lida de dentro do executável, verificação de atualização em segundo plano;
- **logo ASCII art** no início (recurso `portusql-cli-logo.txt`); desligue com `\config banner off` (chave `banner`, `auto`/`off`).

## Artefato

`PortuSQL-CLI-1.1.1.jar` — uber-jar com `Main-Class: PortuSQL.CLI.Main`, H2 embutido.

## Nota honesta

O módulo `PortuSQL.CLI` original existia só como **bytecode compilado** (`cli/target/classes`, não versionado, sem código-fonte no repositório). Esta release entrega uma **reimplementação limpa em código-fonte** (`src/main/java/PortuSQL/CLI/`), compatível pela API `PortuSQL.CLI.Main`, verificada com build `./mvnw clean package` e testes manuais. Diferenças em relação ao bytecode original: execução **síncrona** (sem fila assíncrona `[ocupado]`; `\parar` aceito por compatibilidade mas não interrompe); `Renderizador.diff` usa `DiffDer.resumo()`; chaves de `\config`: `mostrarSql`, `mostrarTempo`, `limiteLinhas`, `mostrarDiffDer`.
