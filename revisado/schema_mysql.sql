-- Esquema sugerido para a versão revisada (MySQL 8). NÃO foi executado nesta entrega:
-- os testes usam um banco falso em memória (ver README, seção Limitações).

CREATE DATABASE IF NOT EXISTS loja;
USE loja;

CREATE TABLE IF NOT EXISTS usuarios (
    id          INT AUTO_INCREMENT PRIMARY KEY,
    usuario     VARCHAR(128) NOT NULL,
    nome        VARCHAR(200) NOT NULL,
    senha_hash  VARCHAR(255) NOT NULL,          -- formato pbkdf2$iteracoes$salt$hash (HashSenha)
    CONSTRAINT uk_usuarios_usuario UNIQUE (usuario)  -- E1-15: login único
);

-- E1-03: usuário de aplicação com privilégio mínimo (nunca root).
-- Troque 'TROQUE_ESTA_SENHA' e guarde-a fora do código (variável DB_PASSWORD).
CREATE USER IF NOT EXISTS 'app_login'@'localhost' IDENTIFIED BY 'TROQUE_ESTA_SENHA';
GRANT SELECT (usuario, nome, senha_hash) ON loja.usuarios TO 'app_login'@'localhost';

-- Para cadastrar um usuário, gere o hash com:
--   java -cp build/revisado br.facens.autenticacao.HashSenha 'senhaDoUsuario'
-- e insira com um usuário administrativo:
--   INSERT INTO usuarios (usuario, nome, senha_hash) VALUES ('ana', 'Ana Souza', '<hash gerado>');
