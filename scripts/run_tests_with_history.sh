#!/usr/bin/env bash
set -euo pipefail

TIMESTAMP=$(date +"%Y-%m-%d_%H-%M-%S")
HISTORY_DIR="testCategoryPartition/jacoco_history"

# 1. Esegue tutti i test (genera anche il nuovo CP_Report_<timestamp>.md senza sovrascrivere)
./mvnw test

# 2. Salva una copia datata del CSV di JaCoCo (leggero e tracciabile su Git, mai sovrascritto)
if [ -f "target/site/jacoco/jacoco.csv" ]; then
  mkdir -p "$HISTORY_DIR"
  cp "target/site/jacoco/jacoco.csv" "$HISTORY_DIR/jacoco_${TIMESTAMP}.csv"
  echo "Snapshot JaCoCo salvato in: $HISTORY_DIR/jacoco_${TIMESTAMP}.csv"
fi
