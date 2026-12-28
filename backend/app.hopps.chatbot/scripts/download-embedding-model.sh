#!/bin/sh
# Downloads the local embedding model (EmbeddingService, first used for similar FAQ entries, ADR 0008) into a folder:
# model.onnx and tokenizer.json. The Dockerfile runs it too, so the image carries the model.
# Usage: scripts/download-embedding-model.sh [folder]   (default: embedding-model next to the service)
# Model: sentence-transformers/paraphrase-multilingual-MiniLM-L12-v2, Apache-2.0, quantized (118 MB). The x86 file is
# used unless TARGETARCH (Docker) or the machine says arm64. The revision is pinned and every file is checked against
# its SHA-256, so a changed or damaged download stops the build instead of loading unknown weights.
set -eu
DIR="${1:-$(dirname "$0")/../embedding-model}"
REVISION="e8f8c211226b894fcb81acc59f3b34ba3efd5f42"
BASE="https://huggingface.co/sentence-transformers/paraphrase-multilingual-MiniLM-L12-v2/resolve/$REVISION"

case "${TARGETARCH:-$(uname -m)}" in
    arm64 | aarch64)
        MODEL_FILE="onnx/model_qint8_arm64.onnx"
        MODEL_SHA="783fea82d71a58179b830a4dbd2d58447e640609e98eedf9ffa12622d375a672"
        ;;
    *)
        MODEL_FILE="onnx/model_quint8_avx2.onnx"
        MODEL_SHA="98a01d88b7de996cdea58c32ca71208c09968d143798814b2ea09d3439dc334f"
        ;;
esac
TOKENIZER_SHA="2c3387be76557bd40970cec13153b3bbf80407865484b209e655e5e4729076b8"

checksum_ok() {
    if command -v sha256sum >/dev/null 2>&1; then
        echo "$2  $1" | sha256sum -c - >/dev/null 2>&1
    else
        echo "$2  $1" | shasum -a 256 -c - >/dev/null 2>&1
    fi
}

# fetch <url> <file> <sha256>: keeps a file that is already there and correct
fetch() {
    if [ -s "$2" ] && checksum_ok "$2" "$3"; then
        return
    fi
    curl -fL --retry 3 -o "$2" "$1"
    checksum_ok "$2" "$3" || {
        echo "Checksum of $2 does not match, the download is not the expected file" >&2
        rm -f "$2"
        exit 1
    }
}

mkdir -p "$DIR"
fetch "$BASE/$MODEL_FILE" "$DIR/model.onnx" "$MODEL_SHA"
fetch "$BASE/tokenizer.json" "$DIR/tokenizer.json" "$TOKENIZER_SHA"
echo "Embedding model in $DIR"
