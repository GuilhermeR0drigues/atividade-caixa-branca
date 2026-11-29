# Teste de Caixa Branca e Revisão de Código-Fonte — Cenário 1: Autenticação com JDBC

| | |
|---|---|
| **Aluno** | Guilherme Rodrigues Pereira de Oliveira — RA 251215 |
| **Turma** | AS406TSN3 — FACENS |
| **Atividade** | Atividade individual — Teste de caixa branca e revisão de código-fonte |
| **Cenário atribuído** | 1 — Autenticação com JDBC (`AutenticacaoLegada`) |
| **Métodos com grafo** | `abrirConexao()` e `autenticar(String usuario, String senha)` |

---

## Sumário

1. [Introdução e cenário](#1-introdução-e-cenário)
2. [Como executar](#2-como-executar)
3. [Análise estática (Etapa 1)](#3-análise-estática-etapa-1)
4. [Grafos de fluxo de controle e convenções](#4-grafos-de-fluxo-de-controle-e-convenções)
5. [Cálculo de V(G)](#5-cálculo-da-complexidade-ciclomática-vg)
6. [Caminhos básicos independentes](#6-caminhos-básicos-independentes)
7. [Matriz de casos de teste e resultados](#7-matriz-de-casos-de-teste-e-resultados)
8. [Correções e comparação antes/depois](#8-correções-implementadas-e-comparação-antesdepois)
9. [Limitações](#9-limitações)
10. [Conclusão e referências](#10-conclusão-e-referências)

---

## 1. Introdução e cenário

O código-base é a classe `AutenticacaoLegada` (43 linhas), que abre uma conexão MySQL via `DriverManager` e verifica usuário e senha com uma consulta SQL. O objetivo foi inspecionar o código, modelar o fluxo de controle dos dois métodos principais, calcular a complexidade ciclomática, derivar caminhos básicos, testar o legado (demonstrando suas falhas) e entregar uma versão revisada testada.

O código original está **intacto** em [`original/AutenticacaoLegada.java`](original/AutenticacaoLegada.java). Todas as referências de linha (L12, L27…) usam a numeração desse arquivo, idêntica à do enunciado.

### Estrutura do repositório

```
atividade-caixa-branca/
├── original/                     # código-base sem alterações
│   └── AutenticacaoLegada.java
├── revisado/                     # versão corrigida e comentada
│   ├── br/facens/autenticacao/
│   │   ├── AutenticacaoRevisada.java       # serviço revisado (abrirConexao/autenticar)
│   │   ├── ConfiguracaoBanco.java          # URL/usuário/senha via variáveis de ambiente
│   │   ├── FonteConexao.java               # interface para injetar a conexão (testável)
│   │   ├── FalhaAcessoDadosException.java  # falha técnica explícita (sem catch vazio)
│   │   └── HashSenha.java                  # PBKDF2 + salt, comparação em tempo constante
│   └── schema_mysql.sql                    # esquema sugerido (não executado)
├── testes/
│   ├── executar_testes.sh        # compila e roda tudo (procedimento reproduzível)
│   ├── TestesOriginal.java       # 17 casos sobre o código ORIGINAL
│   ├── TestesRevisado.java       # 23 casos sobre a versão REVISADA
│   ├── fakejdbc/                 # driver JDBC falso + mini-interpretador SQL (test double)
│   └── suporte/MiniTeste.java    # executor de testes mínimo (só JDK)
├── diagramas/                    # grafos: fonte .dot + .png + .svg
├── evidencias/                   # saídas de terminal e matrizes geradas pela execução
├── PLANO_DE_TESTE.xlsx           # aba CAIXA BRANCO (ESTÁTICO) preenchida
└── README.md                     # este relatório
```

---

## 2. Como executar

**Requisito:** JDK 17 ou superior (executado com OpenJDK 21.0.13). Não há dependências externas, nem Maven, nem servidor de banco.

```bash
git clone <URL-deste-repositorio>
cd atividade-caixa-branca
bash testes/executar_testes.sh
```

O script:

1. compila `original/AutenticacaoLegada.java` **sem nenhuma alteração** junto com o driver falso e `TestesOriginal`;
2. compila a versão revisada junto com o driver falso e `TestesRevisado`;
3. executa as duas suítes, imprime o passo a passo e grava em `evidencias/`:
   `saida_testes_original.txt`, `saida_testes_revisado.txt`, `resultado_original.md`, `resultado_revisado.md`.

No Windows, rode o script pelo Git Bash ou execute os mesmos `javac`/`java` do script no PowerShell.

**Saída esperada (resumo):**

```
Testes do código ORIGINAL (AutenticacaoLegada): 17 casos, 5 passaram, 12 falharam
Testes da versão REVISADA (AutenticacaoRevisada): 23 casos, 23 passaram, 0 falharam
```

As 12 falhas do original são **intencionais**: o resultado esperado de cada caso é o comportamento correto de um autenticador seguro, e o teste falha para demonstrar o defeito do legado (item 3.7 do enunciado). A suíte revisada termina com código de saída 1 se qualquer caso falhar.

### O que foi realmente executado (cenário JDBC)

Nenhum MySQL real foi usado. Os testes rodam sobre um **banco falso em memória** ([`testes/fakejdbc`](testes/fakejdbc)):

- `DriverFalso` é registrado no `DriverManager` e aceita a mesma URL `jdbc:mysql://...` fixa no legado. Por isso o **código original roda sem alteração**: `DriverManager.getConnection(url)` chega ao driver falso.
- `MiniSql` interpreta de verdade o subconjunto de SQL usado (`SELECT ... FROM usuarios WHERE` com `=`, `AND`, `OR`, parênteses, aspas `''`, comentários `--`/`#` e parâmetros `?`). Assim, injeção de SQL e erros de sintaxe acontecem como num banco real, e não por simulação "combinada".
- O banco falso conta conexões, comandos e `ResultSet` abertos/fechados (evidência de vazamento), registra a SQL executada, a URL recebida e o último erro SQL.
- Falhas são induzidas por chave: `setDisponivel(false)` → `SQLException 08S01` na conexão; `setTabelaExiste(false)` → `SQLException 42S02` na consulta.

Para usar a versão revisada com MySQL real: aplique [`revisado/schema_mysql.sql`](revisado/schema_mysql.sql), coloque o driver `mysql-connector-j` no classpath, defina `DB_URL`, `DB_USER` e `DB_PASSWORD` e crie o serviço com `AutenticacaoRevisada.doAmbiente()`.

---

## 3. Análise estática (Etapa 1)

A análise completa, com localização, trecho, categoria, severidade justificada, risco e recomendação, está na planilha **[`PLANO_DE_TESTE.xlsx`](PLANO_DE_TESTE.xlsx), aba `CAIXA BRANCO (ESTÁTICO)`** (única aba preenchida). Ela também liga cada ocorrência à correção feita e ao teste que a comprova. Resumo:

| ID | Local | Ocorrência (trecho que sustenta) | Categoria | Severidade |
|---|---|---|---|---|
| E1-01 | classe, L6 | Único Javadoc diz só "código intencionalmente problemático"; nenhum método documenta que pode retornar `null` nem o que acontece em erro | Documentação | Baixa |
| E1-02 | classe | Uma classe faz configuração, conexão, SQL, regra de negócio e estado de sessão; `abrirConexao()` pública expõe a conexão crua | Responsabilidades | Média |
| E1-03 | `abrirConexao` L14 | `...?user=root&password=123` — credenciais fixas, usuário root, senha trivial | Segurança | **Crítica** |
| E1-04 | `autenticar` L24-25 | `AND senha = '" + senha + "'` — senha comparada em texto puro na SQL (armazenada sem hash) | Segurança | Alta |
| E1-05 | `abrirConexao` L16-19 | `catch (Exception e) { // Erro ignorado. }` e `return conexao` → devolve `null` em silêncio | Exceções | Alta |
| E1-06 | `autenticar` L24-25 | SQL montada por concatenação → **injeção de SQL** (`' OR '1'='1`, `admin' -- `) | Segurança | **Crítica** |
| E1-07 | `autenticar` L22-25 | Nenhuma validação: `null` vira `'null'` na SQL; apóstrofo legítimo (O'Brien) quebra a consulta | Validação de entrada | Média |
| E1-08 | `autenticar` L23, L27 | Retorno de `abrirConexao()` não verificado → `NullPointerException` em `createStatement()` | Retornos / interação | Alta |
| E1-09 | `autenticar` L33-35 | Catch vazio e genérico: engole `SQLException`, NPE e qualquer bug | Exceções | Alta |
| E1-10 | `autenticar` L23, 27, 28 | `Connection`, `Statement` e `ResultSet` nunca são fechados → vazamento | Recursos externos | Alta |
| E1-11 | L9, L31, L36 | `autenticado` nunca volta a `false`: após um login válido, **qualquer** tentativa seguinte retorna `true` | Falha lógica / estado | **Crítica** |
| E1-12 | L8, L30 | `ultimoUsuario` não é limpo após falha | Estado | Média |
| E1-13 | L36 | `false` significa senha errada, banco fora, SQL inválida… (retorno ambíguo) | Contrato | Média |
| E1-14 | L8-9 | Estado mutável; instância não thread-safe | Concorrência | Média |
| E1-15 | L29 | `if (resultado.next())` aceita a primeira de várias linhas | Lógica / borda | Baixa |
| E1-16 | L15, L27-28 | Sem timeout de conexão/consulta, sem pool | Boas práticas | Baixa |
| E1-17 | L11-15, L23 | Dependência fixa de `DriverManager` + URL: impossível usar test double | Testabilidade | Média |
| E1-18 | `autenticar` | Sem log de tentativas nem limite contra força bruta | Segurança | Média |

**Pontos positivos observados:** nomes em português, descritivos e consistentes (`abrirConexao`, `autenticar`, `ultimoUsuario`); indentação regular; imports específicos (sem `*`); métodos curtos.

**Respostas aos itens obrigatórios:**

- *Documentação, nomenclatura, organização, legibilidade e responsabilidades:* nomenclatura boa; documentação e coesão ruins (E1-01, E1-02, E1-17).
- *Validação, estado dos atributos, bordas e retornos:* não há validação (E1-07); o atributo `autenticado` acumula estado entre chamadas (E1-11) e `ultimoUsuario` também (E1-12); `abrirConexao` retorna `null` (E1-05/E1-08); o retorno `boolean` é ambíguo (E1-13).
- *Recursos externos, fechamento e exceções:* nada é fechado (E1-10); os dois `catch` são vazios e genéricos (E1-05, E1-09).
- *Segurança, falhas lógicas, redundâncias e boas práticas:* injeção de SQL (E1-06), segredo fixo com root (E1-03), senha sem hash (E1-04), autenticação residual (E1-11). Redundância: atribuir `conexao = null` (L12) só existe para que o `return` compile depois do `catch` que engole o erro.

---

## 4. Grafos de fluxo de controle e convenções

Os arquivos-fonte estão em [`diagramas/`](diagramas) (`.dot`, Graphviz). Para regenerar: `dot -Tpng grafo_autenticar.dot -o grafo_autenticar.png`.

### Convenções adotadas

1. **Nó** = comando ou bloco sequencial máximo; comandos sequenciais sem desvio são agrupados num nó. Há nó de **entrada** (primeiro comando) e nó de **saída** explícito.
2. **Decisões explícitas** (`if`) viram nós com duas arestas (V/F). O código original **não tem** `while`, `for`, `switch` nem `break`, então não há término de laço a modelar. Cada método tem **um único `return`**, representado como nó próprio, ligado ao nó de saída.
3. **`try/catch`:** o `catch` é um nó. Cada comando do `try` que pode lançar uma exceção relevante é um nó próprio com **aresta excepcional** (tracejada, vermelha) até o `catch`. Um nó com aresta excepcional é tratado como **ponto de decisão** (sai por fluxo normal ou por exceção).
4. **A chamada `abrirConexao()` dentro de `autenticar`** é um nó comum no grafo de `autenticar` (P = 1 para cada método). A interação entre os métodos é tratada na descrição dos caminhos e nos testes (o `null` devolvido pelo caminho A2 provoca o caminho C3).

### Exceções e arestas excepcionais modeladas

| Método | Aresta | Origem → destino | Exceções |
|---|---|---|---|
| `abrirConexao` | e3 | 2 → 3 | `SQLException` de `DriverManager.getConnection` (banco fora, credencial do banco errada, driver ausente). Outras `RuntimeException` do mesmo comando seguem a mesma aresta, pois o `catch (Exception)` as captura igualmente. |
| `autenticar` | e3 | 2 → 6 | `NullPointerException` em `conexao.createStatement()` quando `conexao == null` (consequência de A2), ou `SQLException` (conexão fechada). |
| `autenticar` | e5 | 3 → 6 | `SQLException` de `executeQuery`: sintaxe inválida (42000, ex.: apóstrofo na entrada), tabela inexistente (42S02), perda de conexão. |

**Não modeladas (simplificação declarada):** `SQLException` em `resultado.next()` (L29) e em `resultado.getString("nome")` (L30). Elas acrescentariam as arestas 4→6 e 5→6 e elevariam V(G) de `autenticar` para 6, sem mudar o tratamento (o mesmo `catch` vazio). Foram omitidas porque, num `ResultSet` recém-obtido, só ocorrem com perda de conexão no meio da leitura, condição externa equivalente à já coberta pelas arestas e3/e5. Também não se modela `Error` (ex.: `OutOfMemoryError`), que o `catch (Exception)` não captura.

### Grafo 1 — `abrirConexao()`

![Grafo de fluxo de controle de abrirConexao](diagramas/grafo_abrirConexao.png)

| Nó | Linhas | Conteúdo |
|---|---|---|
| 1 | L12 | entrada; `Connection conexao = null;` |
| 2 | L14-L15 | `try`: monta URL; `conexao = DriverManager.getConnection(url);` |
| 3 | L16-L18 | `catch (Exception e)` — erro ignorado |
| 4 | L19 | `return conexao;` |
| 5 | — | saída |

| Aresta | De → Para | Condição |
|---|---|---|
| e1 | 1 → 2 | sequencial |
| e2 | 2 → 4 | `getConnection` sem exceção |
| e3 | 2 → 3 | `getConnection` lança exceção (excepcional) |
| e4 | 3 → 4 | fim do `catch` (conexao continua `null`) |
| e5 | 4 → 5 | retorno |

### Grafo 2 — `autenticar(usuario, senha)`

![Grafo de fluxo de controle de autenticar](diagramas/grafo_autenticar.png)

| Nó | Linhas | Conteúdo |
|---|---|---|
| 1 | L23-L25 | entrada; `conexao = abrirConexao();` (interação) e montagem da SQL por concatenação |
| 2 | L27 | `try`: `comando = conexao.createStatement();` |
| 3 | L28 | `resultado = comando.executeQuery(sql);` |
| 4 | L29 | decisão `if (resultado.next())` |
| 5 | L30-L31 | `ultimoUsuario = ...getString("nome"); autenticado = true;` |
| 6 | L33-L35 | `catch (Exception e)` — erro ignorado |
| 7 | L36 | `return autenticado;` (atributo, pode ser residual) |
| 8 | — | saída |

| Aresta | De → Para | Condição |
|---|---|---|
| e1 | 1 → 2 | sequencial |
| e2 | 2 → 3 | `createStatement` sem exceção |
| e3 | 2 → 6 | NPE (`conexao == null`) ou `SQLException` (excepcional) |
| e4 | 3 → 4 | `executeQuery` sem exceção |
| e5 | 3 → 6 | `SQLException` na consulta (excepcional) |
| e6 | 4 → 5 | `next()` = verdadeiro (há linha) |
| e7 | 4 → 7 | `next()` = falso (nenhuma linha); fim do `try` |
| e8 | 5 → 7 | fim do `try` |
| e9 | 6 → 7 | fim do `catch` |
| e10 | 7 → 8 | retorno |

---

## 5. Cálculo da complexidade ciclomática V(G)

Fórmula: **V(G) = E − N + 2P**, com P = 1 (cada grafo de método é um único componente conexo).

| Método | N | E | P | V(G) = E − N + 2P | Verificação por decisões (π + 1) | Verificação por regiões |
|---|---|---|---|---|---|---|
| `abrirConexao()` | 5 | 5 | 1 | 5 − 5 + 2 = **2** | 1 ponto de decisão (nó 2: normal/exceção) + 1 = **2** | 1 região interna (2-3-4) + externa = **2** |
| `autenticar(...)` | 8 | 10 | 1 | 10 − 8 + 2 = **4** | 3 pontos de decisão (nó 2: exceção; nó 3: exceção; nó 4: `if`) + 1 = **4** | 3 regiões internas + externa = **4** |

Regiões internas de `autenticar` (grafo planar, como desenhado): R1 = {2, 3, 6} (arestas e2, e5, e3); R2 = {3, 4, 7, 6} (e4, e7, e9, e5); R3 = {4, 5, 7} (e6, e8, e7); R4 = região externa.

**Convenções do cálculo:**

- *Fluxos excepcionais:* cada nó do `try` com aresta excepcional para o `catch` conta como um ponto de decisão (é um nó com grau de saída 2). Os dois `catch` têm um único tratador cada, então não há decisões extras entre tipos de exceção.
- *`switch`:* não existe no código. Se existisse, a convenção seria contar cada `case` (incluindo `default`) como aresta, ou seja, `switch` com k saídas soma k − 1 decisões, e `break` seria uma aresta para o nó após o `switch`.
- *Contagem consistente com o desenho:* N e E foram conferidos contando os nós e arestas dos arquivos `.dot` (5/5 e 8/10).

---

## 6. Caminhos básicos independentes

Como V(G) = 2 e V(G) = 4, os conjuntos-base têm 2 e 4 caminhos. Cada caminho acrescenta pelo menos uma aresta ainda não percorrida pelos anteriores, o que garante independência linear. Não há laços, então não há enumeração de iterações.

### `abrirConexao()` — V(G) = 2

| Caminho | Nós | Arestas novas | Condição de execução |
|---|---|---|---|
| **A1** | 1 → 2 → 4 → 5 | e1, e2, e5 | `getConnection` conecta; retorna conexão válida |
| **A2** | 1 → 2 → 3 → 4 → 5 | e3, e4 | `getConnection` lança `SQLException` (banco fora); exceção engolida; **retorna `null`** |

### `autenticar(usuario, senha)` — V(G) = 4

| Caminho | Nós | Arestas novas | Condição de execução | Retorno |
|---|---|---|---|---|
| **C1** | 1 → 2 → 3 → 4 → 7 → 8 | e1, e2, e4, e7, e10 | conexão válida (A1), SQL sintaticamente válida, nenhuma linha (senha errada, usuário inexistente, entrada `null`/vazia) | valor atual do atributo `autenticado` (false numa instância nova, **true se houve login anterior**) |
| **C2** | 1 → 2 → 3 → 4 → 5 → 7 → 8 | e6, e8 | conexão válida, consulta retorna ≥ 1 linha (credenciais corretas **ou injeção de SQL**) | `true` |
| **C3** | 1 → 2 → 6 → 7 → 8 | e3, e9 | `createStatement` falha: `conexao == null` porque `abrirConexao` seguiu **A2** (NPE) | valor atual do atributo |
| **C4** | 1 → 2 → 3 → 6 → 7 → 8 | e5 | `executeQuery` lança `SQLException`: apóstrofo na entrada (42000), tabela inexistente (42S02) | valor atual do atributo |

**Interação entre os métodos:** A2 → C3 é a combinação típica (banco fora → `null` → NPE engolida). A1 → C3 só ocorreria se `createStatement` lançasse `SQLException` numa conexão válida, o que exige um test double (ver 7.3). Como o retorno de C1, C3 e C4 é o **atributo**, o resultado depende do histórico da instância: é isso que os casos CT-O10 e CT-O11 exploram.

---

## 7. Matriz de casos de teste e resultados

**Evidências:** a saída completa de cada caso (entrada, pré-condição, SQL gerada, erro do banco, esperado, observado) está em [`evidencias/saida_testes_original.txt`](evidencias/saida_testes_original.txt) e [`evidencias/saida_testes_revisado.txt`](evidencias/saida_testes_revisado.txt), procurando pelo ID do caso. As matrizes em Markdown geradas pela própria execução estão em [`evidencias/resultado_original.md`](evidencias/resultado_original.md) e [`evidencias/resultado_revisado.md`](evidencias/resultado_revisado.md). Para reproduzir: `bash testes/executar_testes.sh`.

Dados fictícios do banco falso: `ana / Segredo@2026` (Ana Souza), `admin / Adm#2026!` (Administrador), `o'brien / Trevo#7` (Patrick O'Brien).

### 7.1 Código ORIGINAL — 17 casos (5 passaram, 12 falharam = defeitos demonstrados)

| ID | Método | Caminho(s) | Tipo | Entrada | Pré-condição | Esperado | Observado | Situação |
|---|---|---|---|---|---|---|---|---|
| CT-O01 | abrirConexao | A1 | normal | — | banco disponível | conexão não nula | conexão não nula | PASSOU |
| CT-O02 | abrirConexao | A2 | erro | — | banco indisponível (08S01) | falha sinalizada por exceção | retornou `null` sem sinalizar erro | **FALHOU** |
| CT-O03 | autenticar | A1+C2 | normal | ana / Segredo@2026 | ana cadastrada | `true`, 'Ana Souza' | `true`, 'Ana Souza' | PASSOU |
| CT-O04 | autenticar | A1+C1 | normal | ana / senhaErrada | instância nova | `false`, '' | `false`, '' | PASSOU |
| CT-O05 | autenticar | A1+C1 | normal | fantasma / qualquer | usuário inexistente | `false`, '' | `false`, '' | PASSOU |
| CT-O06 | autenticar | A2+C3 | erro | ana / Segredo@2026 | banco indisponível | falha sinalizada por exceção | `false` (NPE engolida, 0 consultas) | **FALHOU** |
| CT-O07 | autenticar | A1+C4 | limite | o'brien / Trevo#7 | usuário legítimo com apóstrofo | `true`, "Patrick O'Brien" | `false` (erro 42000 engolido) | **FALHOU** |
| CT-O08 | autenticar | A1+C2 | inválida (injeção) | `' OR '1'='1` / `' OR '1'='1` | nenhuma credencial válida | `false` | **`true`, 'Ana Souza'** | **FALHOU** |
| CT-O09 | autenticar | A1+C2 | inválida (injeção) | `admin' -- ` / qualquer | sem a senha do admin | `false` | **`true`, 'Administrador'** | **FALHOU** |
| CT-O10 | autenticar | C2 e depois C1 | estado | 1) ana/Segredo@2026 2) ana/senhaErrada | mesma instância | 2ª: `false` | 2ª: **`true`** | **FALHOU** |
| CT-O11 | autenticar | C2 e depois A2+C3 | estado/erro | 1) e 2) ana/Segredo@2026 | banco cai entre as chamadas | 2ª: exceção | 2ª: **`true`** | **FALHOU** |
| CT-O12 | autenticar + getUltimoUsuario | C2 e depois C1 | estado | 1) ana válida 2) fantasma/x | mesma instância | '' | 'Ana Souza' | **FALHOU** |
| CT-O13 | autenticar | C2, C1, C1 | recursos | 3 chamadas | contadores zerados | 0/0/0 abertos | 3 conexões / 3 comandos / 3 resultados abertos | **FALHOU** |
| CT-O14 | autenticar | A1+C1 | inválida | `null` / `null` | — | rejeição (`IllegalArgumentException`) | `false`; SQL com `usuario = 'null'` | **FALHOU** |
| CT-O15 | autenticar | A1+C1 | limite | "" / "" | strings vazias | `false` | `false` | PASSOU |
| CT-O16 | autenticar | A1+C4 | erro | ana / Segredo@2026 | tabela inexistente (42S02) | falha sinalizada por exceção | `false` (erro engolido) | **FALHOU** |
| CT-O17 | abrirConexao | A1 | segurança | — | inspeção da URL recebida pelo driver | URL sem credenciais | `...?user=root&password=123` | **FALHOU** |

Explicação técnica das falhas mais graves (trechos de `evidencias/saida_testes_original.txt`):

```
>> CT-O08  autenticar | caminho: A1 + C2 (injeção)
   SQL gerada: SELECT nome FROM usuarios WHERE usuario = '' OR '1'='1' AND senha = '' OR '1'='1'
   observado: true | 'Ana Souza'
```
Como `AND` tem precedência sobre `OR`, a condição vira `usuario='' OR ('1'='1' AND senha='') OR '1'='1'`, verdadeira para toda linha. O código aceita a primeira (Ana).

```
>> CT-O09  autenticar | caminho: A1 + C2 (injeção)
   SQL gerada: SELECT nome FROM usuarios WHERE usuario = 'admin' -- ' AND senha = 'qualquer'
   observado: true | 'Administrador'
```
O comentário `-- ` descarta a verificação de senha.

```
>> CT-O07  autenticar | caminho: A1 + C4
   SQL gerada: SELECT nome FROM usuarios WHERE usuario = 'o'brien' AND senha = 'Trevo#7'
   erro do banco (engolido no catch): 42000 You have an error in your SQL syntax ...
```

**Cobertura de caminhos no original:** A1 (O01, O03…), A2 (O02, O06, O11), C1 (O04, O05, O14, O15), C2 (O03, O08, O09), C3 (O06, O11), C4 (O07, O16). **Todos os 6 caminhos básicos foram executados.**

### 7.2 Versão REVISADA — 23 casos (23 passaram)

| ID | Método | Cenário | Entrada | Pré-condição | Esperado = Observado | Corrige |
|---|---|---|---|---|---|---|
| CT-R01 | abrirConexao | conexão ok | — | banco disponível | conexão não nula | — |
| CT-R02 | abrirConexao | falha de conexão | — | banco indisponível | `FalhaAcessoDadosException` (causa 08S01) | E1-05 |
| CT-R03 | autenticar | válido | ana / Segredo@2026 | — | `true`, 'Ana Souza' | — |
| CT-R04 | autenticar | senha errada | ana / senhaErrada | — | `false`, '' | — |
| CT-R05 | autenticar | inexistente | fantasma / qualquer | — | `false`, '' | — |
| CT-R06 | autenticar | falha de conexão | ana / Segredo@2026 | banco indisponível | `FalhaAcessoDadosException` (08S01) | E1-08, E1-13 |
| CT-R07 | autenticar | apóstrofo | o'brien / Trevo#7 | — | `true`, "Patrick O'Brien" | E1-07 |
| CT-R08 | autenticar | injeção | `' OR '1'='1` / `' OR '1'='1` | — | `false`, '' | **E1-06** |
| CT-R09 | autenticar | injeção | `admin' -- ` / qualquer | — | `false`, '' | **E1-06** |
| CT-R10 | autenticar | estado | ana válida e depois senha errada | mesma instância | 2ª: `false`, '' | **E1-11**, E1-12 |
| CT-R11 | autenticar | estado + falha | ana válida, banco cai, ana válida | mesma instância | 2ª: exceção (08S01), '' | **E1-11**, E1-12 |
| CT-R12 | autenticar | recursos | 3 chamadas | — | 0/0/0 abertos | **E1-10** |
| CT-R13 | autenticar | nulo | `null` / `null` | — | `IllegalArgumentException` | E1-07 |
| CT-R14 | autenticar | vazio | "" / "" | — | `false`, 0 consultas ao banco | E1-07 |
| CT-R15 | autenticar | limite de tamanho | usuário com 128 e com 129 caracteres | `TAMANHO_MAXIMO = 128` | 128: consulta (false) · 129: false sem consulta | E1-07 |
| CT-R16 | autenticar | falha na consulta | ana / Segredo@2026 | tabela inexistente | `FalhaAcessoDadosException` (42S02) | E1-09 |
| CT-R17 | autenticar | recursos após exceção | ana / Segredo@2026 | tabela inexistente | 0/0/0 abertos | E1-10 |
| CT-R18 | autenticar | duplicidade | ana / Segredo@2026 | dois registros "ana" | `FalhaAcessoDadosException` | E1-15 |
| CT-R19 | abrirConexao | fonte devolve null | — | `FonteConexao` → `null` | `FalhaAcessoDadosException` | E1-08, E1-17 |
| CT-R20 | ConfiguracaoBanco | config ausente | ambiente vazio | — | `IllegalStateException` | E1-03 |
| CT-R21 | ConfiguracaoBanco | toString | senha "senha-de-teste" | — | senha mascarada (`***`) | E1-03 |
| CT-R22 | autenticar | SQL executada | `' OR '1'='1` / x | — | SQL com `?`, entrada só como parâmetro | **E1-06** |
| CT-R23 | HashSenha.verificar | hash inválido | hash "abc" e `null` | — | `false` / `false` | E1-04 |

Os testes CT-R08/R09/R10/R11/R12/R16 repetem exatamente as entradas que **falharam** no original (CT-O08/O09/O10/O11/O13/O16) e agora passam. Esses pares são a comprovação das correções.

### 7.3 Caminhos difíceis de induzir e estratégias de simulação (test doubles)

| Caminho / condição | Por que é difícil | Estratégia | Usado aqui? |
|---|---|---|---|
| A2 / C3 (banco fora → `null` → NPE) | exige derrubar o MySQL | driver JDBC falso registrado no `DriverManager` que lança `SQLException 08S01` | **Sim** (`setDisponivel(false)`) |
| C4 por tabela inexistente / perda de conexão | exige alterar o esquema ou a rede | fake que lança `SQLException 42S02` em `executeQuery` | **Sim** (`setTabelaExiste(false)`) |
| C4 por sintaxe | fácil: entrada com apóstrofo | o interpretador `MiniSql` produz erro 42000 real | **Sim** |
| A1 + C3 (`createStatement` falha com conexão válida) | raro, depende do driver | *stub/mock* de `Connection` (Proxy ou Mockito) que lança em `createStatement` | Não (documentado) |
| Exceções em `next()`/`getString()` (arestas não modeladas) | perda de conexão no meio da leitura | `ResultSet` falso que lança na N-ésima chamada | Não |
| Timeout de consulta | depende de lentidão real | fake com atraso, ou Testcontainers com `SLEEP()` | Não |
| Fonte de conexão devolvendo `null` (revisado) | nenhum driver real faz isso | *stub* lambda `() -> null` de `FonteConexao` | **Sim** (CT-R19) |
| Comportamento fiel do MySQL (collation, SQL completo) | o fake cobre só um subconjunto | banco real de teste: MySQL via Testcontainers, ou H2 em modo MySQL | Não (limitação) |

---

## 8. Correções implementadas e comparação antes/depois

Os comentários `E1-xx` no código revisado apontam para a linha correspondente da planilha.

| Ocorrência | Original | Revisado |
|---|---|---|
| E1-06 Injeção de SQL | concatenação em `Statement` | `PreparedStatement` com `?` e `setString` |
| E1-03 Credenciais fixas | `user=root&password=123` na URL | `ConfiguracaoBanco` lê `DB_URL`/`DB_USER`/`DB_PASSWORD`; `toString` mascara; esquema com usuário de privilégio mínimo |
| E1-04 Senha em texto puro | `senha = '...'` na SQL | busca `senha_hash` e verifica com PBKDF2-HMAC-SHA256 + salt; `MessageDigest.isEqual`; hash fictício para tempo semelhante quando o usuário não existe |
| E1-11 / E1-12 Estado residual | atributo `autenticado` nunca reiniciado | atributo removido; `ultimoUsuario` limpo no início de cada tentativa |
| E1-05 / E1-09 Catch vazio | `catch (Exception e) {}` (2×) | `catch (SQLException e)` → `FalhaAcessoDadosException` com causa; sem captura genérica |
| E1-08 Conexão nula | `abrirConexao` pode devolver `null` | nunca devolve `null` |
| E1-10 Vazamento | nada é fechado | `try-with-resources` para `Connection`, `PreparedStatement` e `ResultSet` |
| E1-07 Validação | nenhuma | `null` → `IllegalArgumentException`; vazio ou > 128 → `false` sem consultar |
| E1-13 Retorno ambíguo | `false` para tudo | `true`/`false` só para credenciais; falha técnica = exceção |
| E1-15 Duplicidade | aceita a 1ª linha | 2ª linha → exceção; `UNIQUE` no esquema |
| E1-16 Timeout | nenhum | `setQueryTimeout(5)` |
| E1-17 Testabilidade | `DriverManager` fixo | `FonteConexao` injetada no construtor |
| E1-01 Documentação | inexistente | Javadoc com contrato em todas as classes |

### Comparação por critério

| Critério | Original | Revisado |
|---|---|---|
| **Segurança** | login sem senha via injeção (CT-O08/O09); root/123 no código; senhas sem hash | injeção neutralizada (CT-R08/R09/R22); sem segredos no código; hash com salt |
| **Confiabilidade** | resultado depende do histórico da instância (CT-O10/O11); 1 conexão vazada por chamada (CT-O13) | resultado depende só da chamada; 0 recursos abertos, inclusive após exceção (CT-R12/R17) |
| **Tratamento de erros** | 2 catches vazios; banco fora = "senha errada" | exceção de domínio com causa preservada; falha técnica distinguível |
| **Legibilidade / manutenção** | classe única com 5 responsabilidades, sem documentação | responsabilidades separadas, Javadoc, comentários ligados à análise |
| **Testabilidade** | só com MySQL real | dependência injetável; 23 testes automatizados sem banco externo |

### Mudança de complexidade ciclomática

Contagem pelo número de decisões (+1), com a mesma convenção de exceções (cada `catch` alcançável conta como uma decisão agregada):

| Método | Original | Revisado | Decisões no revisado |
|---|---|---|---|
| `abrirConexao` | 2 | **3** | `if (conexao == null)`; `catch (SQLException)` |
| `autenticar` | 4 | **7** (ou **9** contando cada operando de `\|\|` separadamente) | `if (usuario == null \|\| senha == null)`; `if (!tamanhoValido(..) \|\| !tamanhoValido(..))`; `if (!resultado.next())`; `if (resultado.next())` (duplicidade); `if (!HashSenha.verificar(..))`; `catch (SQLException)` |

A complexidade **aumentou**, e isso foi deliberado: as decisões novas são validações e verificações que o legado simplesmente não fazia. O código ficou mais seguro e mais previsível, mas não mais simples em V(G) (o que o enunciado admite no item 3.5). O aumento significa também mais caminhos a testar, o que se reflete nos 23 casos da suíte revisada. Observação: o `try-with-resources` gera caminhos implícitos de `close()` que não entram nesta contagem.

---

## 9. Limitações

- **Nenhum MySQL real foi executado.** O banco é um test double em memória. O `MiniSql` implementa só o subconjunto necessário e compara textos com distinção de maiúsculas (o MySQL, com a collation padrão, não distingue). O esquema `schema_mysql.sql` foi escrito, mas não aplicado num servidor.
- O executor de testes é um **programa repetível próprio** (`MiniTeste`), não JUnit, para dispensar dependências e downloads. As asserções são comparações exatas de texto entre esperado e observado.
- **Arestas excepcionais não modeladas** em `next()`/`getString()` (ver seção 4) e caminhos implícitos de `close()` no `try-with-resources` da versão revisada.
- **Fora do escopo da classe:** limite de tentativas / bloqueio contra força bruta e log de auditoria (E1-18). Isso fica na camada de aplicação.
- **Migração de dados:** usuários existentes com senha em texto puro precisariam de um script de migração para `senha_hash`; não foi implementado.
- `AutenticacaoRevisada` ainda guarda `ultimoUsuario` (mantido por compatibilidade com `getUltimoUsuario()`), então a instância continua não thread-safe. Isso está documentado: uma instância por sessão.
- A planilha segue as colunas pedidas no enunciado. Se o modelo oficial da disciplina tiver outro layout, o conteúdo pode ser copiado linha a linha para ele.

---

## 10. Conclusão e referências

A análise estática encontrou 18 ocorrências, 3 delas críticas: injeção de SQL, credenciais fixas com root e autenticação residual pelo atributo `autenticado`. Os testes de caixa branca executaram **todos os caminhos básicos** dos dois métodos (V(G) = 2 e 4) e **demonstraram 12 defeitos** do legado, entre eles login como administrador sem senha e login aceito com o banco fora do ar. A versão revisada corrige todos os itens de severidade crítica e alta e passa nos 23 casos, incluindo as mesmas entradas que derrubavam o original. A complexidade ciclomática subiu (de 2→3 e de 4→7) porque o código passou a validar o que antes ignorava.

**Referências**

- McCABE, T. J. *A Complexity Measure*. IEEE Transactions on Software Engineering, SE-2(4), 1976.
- PRESSMAN, R. S.; MAXIM, B. R. *Engenharia de Software: uma abordagem profissional*. 8. ed. AMGH, 2016 (cap. teste caixa-branca, caminho básico).
- OWASP. *SQL Injection Prevention Cheat Sheet* e *Password Storage Cheat Sheet*. cheatsheetseries.owasp.org.
- ORACLE. *Java Tutorials: JDBC — Using Prepared Statements; The try-with-resources Statement*. docs.oracle.com.
- MITRE. *CWE-89 (SQL Injection), CWE-798 (Hard-coded Credentials), CWE-256 (Plaintext Storage of a Password), CWE-404 (Improper Resource Shutdown), CWE-390 (Detection of Error Condition Without Action)*.
