# Testes da versão REVISADA (AutenticacaoRevisada)

| ID | Método | Caminho(s) | Entrada | Pré-condição | Esperado | Observado | Situação |
|---|---|---|---|---|---|---|---|
| CT-R01 | abrirConexao | conexão ok | - | banco disponível | conexão não nula | conexão não nula | PASSOU |
| CT-R02 | abrirConexao | falha de conexão | - | banco indisponível | EXCECAO: FalhaAcessoDadosException (causa SQLException 08S01) | EXCECAO: FalhaAcessoDadosException (causa SQLException 08S01) | PASSOU |
| CT-R03 | autenticar | válido | ana / Segredo@2026 | usuário ana cadastrado | true \| 'Ana Souza' | true \| 'Ana Souza' | PASSOU |
| CT-R04 | autenticar | senha errada | ana / senhaErrada | instância nova | false \| '' | false \| '' | PASSOU |
| CT-R05 | autenticar | usuário inexistente | fantasma / qualquer | - | false \| '' | false \| '' | PASSOU |
| CT-R06 | autenticar | falha de conexão | ana / Segredo@2026 | banco indisponível | EXCECAO: FalhaAcessoDadosException (causa SQLException 08S01) | EXCECAO: FalhaAcessoDadosException (causa SQLException 08S01) | PASSOU |
| CT-R07 | autenticar | válido | o'brien / Trevo#7 | usuário legítimo com apóstrofo | true \| 'Patrick O'Brien' | true \| 'Patrick O'Brien' | PASSOU |
| CT-R08 | autenticar | usuário inexistente (injeção) | ' OR '1'='1 / ' OR '1'='1 | - | false \| '' | false \| '' | PASSOU |
| CT-R09 | autenticar | usuário inexistente (injeção) | admin' -- / qualquer | - | false \| '' | false \| '' | PASSOU |
| CT-R10 | autenticar | válido depois senha errada | 1) ana / Segredo@2026  2) ana / senhaErrada | mesma instância reutilizada | 2ª chamada: false \| '' | 2ª chamada: false \| '' | PASSOU |
| CT-R11 | autenticar | válido depois falha de conexão | 1) ana / Segredo@2026  2) ana / Segredo@2026 | banco cai entre as chamadas | 2ª chamada: EXCECAO: FalhaAcessoDadosException (causa SQLException 08S01) \| '' | 2ª chamada: EXCECAO: FalhaAcessoDadosException (causa SQLException 08S01) \| '' | PASSOU |
| CT-R12 | autenticar | válido, senha errada, inexistente | 3 chamadas | contadores zerados | abertos: conexões=0 comandos=0 resultados=0 | abertos: conexões=0 comandos=0 resultados=0 | PASSOU |
| CT-R13 | autenticar | validação (nulo) | null / null | - | EXCECAO: IllegalArgumentException | EXCECAO: IllegalArgumentException | PASSOU |
| CT-R14 | autenticar | validação (vazio) | "" / "" | limite: strings vazias | false \| '' \| consultas=0 | false \| '' \| consultas=0 | PASSOU |
| CT-R15 | autenticar | validação (limite de tamanho) | usuário com 128 e com 129 caracteres | limite: TAMANHO_MAXIMO=128 | 128: false (consultou) \| 129: false (não consultou) | 128: false (consultou) \| 129: false (não consultou) | PASSOU |
| CT-R16 | autenticar | falha na consulta | ana / Segredo@2026 | tabela usuarios inexistente (42S02) | EXCECAO: FalhaAcessoDadosException (causa SQLException 42S02) | EXCECAO: FalhaAcessoDadosException (causa SQLException 42S02) | PASSOU |
| CT-R17 | autenticar | falha na consulta | ana / Segredo@2026 | tabela inexistente; verificar recursos após a exceção | abertos: conexões=0 comandos=0 resultados=0 | abertos: conexões=0 comandos=0 resultados=0 | PASSOU |
| CT-R18 | autenticar | registro duplicado | ana / Segredo@2026 | dois registros com usuario=ana | EXCECAO: FalhaAcessoDadosException | EXCECAO: FalhaAcessoDadosException | PASSOU |
| CT-R19 | abrirConexao | fonte devolve null | - | FonteConexao retorna null | EXCECAO: FalhaAcessoDadosException | EXCECAO: FalhaAcessoDadosException | PASSOU |
| CT-R20 | ConfiguracaoBanco | config ausente | ambiente sem DB_URL/DB_USER/DB_PASSWORD | - | EXCECAO: IllegalStateException | EXCECAO: IllegalStateException | PASSOU |
| CT-R21 | ConfiguracaoBanco | toString | senha-de-teste | - | senha mascarada | senha mascarada | PASSOU |
| CT-R22 | autenticar | inspeção da SQL | ' OR '1'='1 / x | - | SQL parametrizada, sem a entrada concatenada | SQL parametrizada, sem a entrada concatenada | PASSOU |
| CT-R23 | HashSenha.verificar | hash inválido | senha qualquer / hash 'abc' e null | - | false \| false | false \| false | PASSOU |

Total: 23 | Passaram: 23 | Falharam: 0
