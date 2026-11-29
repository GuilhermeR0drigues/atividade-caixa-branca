#!/usr/bin/env bash
# Compila e executa os testes do código ORIGINAL e da versão REVISADA.
# Requisito: JDK 17+ (testado com OpenJDK 21). Nenhuma dependência externa nem banco real.
# Uso (na raiz do repositório):  bash testes/executar_testes.sh
set -euo pipefail

RAIZ="$(cd "$(dirname "$0")/.." && pwd)"
BUILD="$RAIZ/build"
EVID="$RAIZ/evidencias"
rm -rf "$BUILD"
mkdir -p "$BUILD/original" "$BUILD/revisado" "$EVID"

echo "== Compilando código ORIGINAL (sem alterações) + driver falso + testes =="
javac -encoding UTF-8 -d "$BUILD/original" \
  "$RAIZ/original/AutenticacaoLegada.java" \
  "$RAIZ"/testes/fakejdbc/*.java "$RAIZ"/testes/suporte/*.java \
  "$RAIZ/testes/TestesOriginal.java"

echo "== Compilando versão REVISADA + driver falso + testes =="
javac -encoding UTF-8 -Xlint:all -d "$BUILD/revisado" \
  "$RAIZ"/revisado/br/facens/autenticacao/*.java \
  "$RAIZ"/testes/fakejdbc/*.java "$RAIZ"/testes/suporte/*.java \
  "$RAIZ/testes/TestesRevisado.java"

echo
echo "== Executando testes do ORIGINAL =="
java -Dstdout.encoding=UTF-8 -Dfile.encoding=UTF-8 -cp "$BUILD/original" TestesOriginal "$EVID/resultado_original.md" | tee "$EVID/saida_testes_original.txt"

echo
echo "== Executando testes do REVISADO =="
java -Dstdout.encoding=UTF-8 -Dfile.encoding=UTF-8 -cp "$BUILD/revisado" TestesRevisado "$EVID/resultado_revisado.md" | tee "$EVID/saida_testes_revisado.txt"
