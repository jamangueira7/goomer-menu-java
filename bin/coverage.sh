#!/usr/bin/env sh
# Resumo da cobertura de linhas e ramos por camada, lido do CSV do JaCoCo (target/site/jacoco).
# Uso: bin/coverage.sh (depois de ./mvnw verify)
set -eu
csv="target/site/jacoco/jacoco.csv"
[ -f "$csv" ] || { echo "Rode ./mvnw verify antes (falta $csv)." >&2; exit 1; }
awk -F, 'NR > 1 {
  split($2, parts, ".");
  layer = parts[length(parts)];
  bm[layer] += $6; bc[layer] += $7; lm[layer] += $8; lc[layer] += $9;
}
END {
  printf "%-16s %8s %8s\n", "camada", "linhas", "ramos";
  for (layer in lc) {
    lines = (lc[layer] + lm[layer]) ? 100 * lc[layer] / (lc[layer] + lm[layer]) : 100;
    branches = (bc[layer] + bm[layer]) ? 100 * bc[layer] / (bc[layer] + bm[layer]) : 100;
    printf "%-16s %7.1f%% %7.1f%%\n", layer, lines, branches;
  }
}' "$csv" | sort
