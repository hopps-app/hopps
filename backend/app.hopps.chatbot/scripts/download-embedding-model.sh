#!/bin/sh
# Downloads the local embedding model (EmbeddingService, first used for similar FAQ entries, ADR 0008) into a folder:
# model.onnx and tokenizer.json.
# Usage: scripts/download-embedding-model.sh [folder]   (default: embedding-model next to the service)
# Model: sentence-transformers/paraphrase-multilingual-MiniLM-L12-v2, Apache-2.0, quantized for x86 (118 MB).
# On ARM use onnx/model_qint8_arm64.onnx instead.
set -eu
DIR="${1:-$(dirname "$0")/../embedding-model}"
BASE="https://huggingface.co/sentence-transformers/paraphrase-multilingual-MiniLM-L12-v2/resolve/main"
MODEL="${EMBEDDING_MODEL_FILE:-onnx/model_quint8_avx2.onnx}"
mkdir -p "$DIR"
[ -s "$DIR/model.onnx" ] || curl -fL -o "$DIR/model.onnx" "$BASE/$MODEL"
[ -s "$DIR/tokenizer.json" ] || curl -fL -o "$DIR/tokenizer.json" "$BASE/tokenizer.json"
echo "Embedding model in $DIR"
