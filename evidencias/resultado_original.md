# Testes do código ORIGINAL (AutenticacaoLegada)

| ID | Método | Caminho(s) | Entrada | Pré-condição | Esperado | Observado | Situação |
|---|---|---|---|---|---|---|---|
| CT-O01 | abrirConexao | A1 | - | banco disponível | conexão não nula | conexão não nula | PASSOU |
| CT-O02 | abrirConexao | A2 | - | banco indisponível (SQLException 08S01) | falha sinalizada por exceção | retornou null sem sinalizar erro | FALHOU |
| CT-O03 | autenticar | A1 + C2 | ana / Segredo@2026 | usuário ana cadastrado | true \| 'Ana Souza' | true \| 'Ana Souza' | PASSOU |
| CT-O04 | autenticar | A1 + C1 | ana / senhaErrada | instância nova | false \| '' | false \| '' | PASSOU |
| CT-O05 | autenticar | A1 + C1 | fantasma / qualquer | usuário inexistente | false \| '' | false \| '' | PASSOU |
| CT-O06 | autenticar | A2 + C3 | ana / Segredo@2026 | banco indisponível | falha sinalizada por exceção | false \| '' | FALHOU |
| CT-O07 | autenticar | A1 + C4 | o'brien / Trevo#7 | usuário legítimo com apóstrofo | true \| 'Patrick O'Brien' | false \| '' | FALHOU |
| CT-O08 | autenticar | A1 + C2 (injeção) | ' OR '1'='1 / ' OR '1'='1 | sem credenciais válidas | false \| '' | true \| 'Ana Souza' | FALHOU |
| CT-O09 | autenticar | A1 + C2 (injeção) | admin' -- / qualquer | sem conhecer a senha do admin | false \| '' | true \| 'Administrador' | FALHOU |
| CT-O10 | autenticar | C2 depois C1 (mesma instância) | 1) ana / Segredo@2026  2) ana / senhaErrada | mesma instância reutilizada | 2ª chamada: false | 2ª chamada: true | FALHOU |
| CT-O11 | autenticar | C2 depois A2 + C3 (mesma instância) | 1) ana / Segredo@2026  2) ana / Segredo@2026 | banco cai entre as chamadas | 2ª chamada: falha sinalizada por exceção | 2ª chamada: true | FALHOU |
| CT-O12 | autenticar + getUltimoUsuario | C2 depois C1 (mesma instância) | 1) ana / Segredo@2026  2) fantasma / x | mesma instância reutilizada | getUltimoUsuario = '' | getUltimoUsuario = 'Ana Souza' | FALHOU |
| CT-O13 | autenticar | C2, C1, C1 | 3 chamadas (válida, senha errada, inexistente) | contadores do banco falso zerados | abertos: conexões=0 comandos=0 resultados=0 | abertos: conexões=3 comandos=3 resultados=3 | FALHOU |
| CT-O14 | autenticar | A1 + C1 | null / null | entrada inválida | entrada rejeitada (IllegalArgumentException) | sem exceção, retornou false | FALHOU |
| CT-O15 | autenticar | A1 + C1 | "" / "" (vazios) | limite: strings vazias | false \| '' | false \| '' | PASSOU |
| CT-O16 | autenticar | A1 + C4 | ana / Segredo@2026 | tabela usuarios inexistente (42S02) | falha sinalizada por exceção | false \| '' | FALHOU |
| CT-O17 | abrirConexao | A1 | - | inspeção da URL recebida pelo driver | URL sem credenciais fixas | URL com credenciais fixas: jdbc:mysql://localhost:3306/loja?user=root&password=123 | FALHOU |

Total: 17 | Passaram: 5 | Falharam: 12
