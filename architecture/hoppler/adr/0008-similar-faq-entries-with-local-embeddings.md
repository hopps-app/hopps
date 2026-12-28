# 0008 Similar FAQ entries with a local embedding model and pgvector

- Status: accepted
- Date: 2026-12-28

## Context
When the team writes a FAQ entry from an open question ([0007](0007-faq-in-the-database.md)) the editor shows entries
that ask almost the same, so the team adds a variant instead of a duplicate. A first version compared words. It misses
what matters: "Konto hinzufügen" and "Konto anlegen" share no word, "erstelle" and "erstellen" count as different.

## Decision
- The similarity is the cosine of two embeddings. The embedding model runs inside the chatbot service.
- Model: `sentence-transformers/paraphrase-multilingual-MiniLM-L12-v2`, ONNX, quantized (`model_quint8_avx2.onnx`),
  384 dimensions, mean pooling, more than 50 languages including German, Apache-2.0. It is trained to tell whether two
  sentences say the same, which is the question here. Loaded with `OnnxEmbeddingModel` of LangChain4j
  (`langchain4j-embeddings`) from a model file and `tokenizer.json`.
- Every phrase of an entry (its question and each variant) gets its own vector in the table `faq_phrase` (type
  `vector(384)`, pgvector), computed when the entry is saved. A search compares the typed text with every phrase and an
  entry counts with its best one. One vector per whole entry was tried and is blurrier: "Was kostet hopps?" scored 0.69
  against the mean of all phrases of `kosten`, and 1.00 against its own phrase. Entries without phrases (the import, a
  new model) are filled in by a job every 30 seconds.
- No index: with a few hundred entries a sequential scan is fast, so the HNSW index and its memory are not needed.
- The model file (118 MB) is not in Git. The Docker build downloads it into the image in a stage of its own
  (`Dockerfile.jvm`, cached, so a change of the application does not fetch it again); for development and tests the
  same script `scripts/download-embedding-model.sh` downloads it once into a cache folder. The script pins the revision
  of the model and checks every file against its SHA-256, so a changed or damaged download stops the build. It picks the
  x86 or the arm64 file from `TARGETARCH`, so the image builds on either platform. The image sets
  `HOPPS_CHATBOT_HOPPLER_EMBEDDING_MODEL_DIR=/deployments/embedding-model`.
- Entries count as similar from a cosine of **0.45**, decided by the team. That catches the paraphrases of the spike
  (down to 0.47) and leaves out related but different questions (0.38). The value is a setting, and the editor shows
  the score with each hint, so the team can judge it. It is checked against the pairs of the real FAQ.

A new entry gets a UUID from the service, and the router reads entries by a number (`FAQ01`), so neither the similarity
search nor the router depends on how an id is spelled. Choosing a similar entry in the editor opens that entry with the
typed question as a new variant, not saved yet.

## Measured
A spike with the quantized model, German phrases:

| Pair | Cosine |
|---|---|
| Konto hinzufügen / Konto anlegen | 0.83 |
| Wie lege ich einen Bommel an? / Bommel erstellen | 0.58 |
| Was kostet hopps? / Gibt es hopps kostenlos? | 0.51 |
| Kontoauszug importieren / CSV der Bank hochladen | 0.47 |
| Wer kann Belege sehen? / Welche Rechte hat ein Kassenwart? | 0.38 |
| unrelated pairs | 0.19 to 0.25 |

Loading takes about 7 seconds at startup, one embedding about 50 ms.

## Consequences
- The database needs the extension `vector`. In `hopps.cloud` the PostgreSQL image (CloudNativePG, PostgreSQL 17.4)
  contains pgvector 0.8.0; a superuser has to run `CREATE EXTENSION vector` once per database, the app user cannot. The
  migration therefore only uses `create extension if not exists`. Development and tests use a pgvector image.
- The service image grows by the model and its start takes a few seconds longer.
- The x86 file does not run on ARM; the build picks the file for the platform.
- The same vectors choose the FAQ entries the intent router reads: `KnowledgeShortlist` lists the 15 entries closest to
  the question (`hoppler.router.faq-candidates`), the articles stay complete. Entries without vectors are always listed,
  and without the model the router reads the whole FAQ. The labels (`FAQ07`) keep their number, and a label that is not
  in the list is refused. On 30 paraphrased questions the right entry was in the list for 87 % of them with 10
  candidates and 90 % with 15 (`KnowledgeShortlistTest`). The model confuses questions that share single words, and a
  miss is not fatal: the router answers `EXPLAIN` from the articles when no listed entry fits.

## Alternatives considered
- **Word overlap (Jaccard):** no synonyms, no word endings; replaced by this.
- **Trigram similarity (`pg_trgm`):** handles endings but not synonyms.
- **Embeddings from an external service:** RegioAI offers none, and the typed question would leave the service.
- **Vectors in a plain column, cosine in memory:** works on any PostgreSQL, but pgvector is available where the
  service runs and gives the typed `vector` column and the distance operators.
