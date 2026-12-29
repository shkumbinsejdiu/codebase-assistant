# codebase-assistant

Ask questions about a repository and get answers with file and line citations.
Java 17, Spring Boot, pgvector, local embeddings (all-MiniLM-L6-v2), Claude for answers.

## Chunking

Java (JavaParser) and Python (tree-sitter) are split by method or function. Other files, and Java files
that do not parse, use 25-line windows. Set `assistant.chunking=lines` and re-index to get the baseline.

## Run

    docker compose up -d
    mvn package
    java -jar target/codebase-assistant.jar

`/ask` needs Anthropic credentials: `ant auth login   # or set ANTHROPIC_API_KEY`.
You can put the key in a `.env` file in the project folder (`ANTHROPIC_API_KEY=...`); git ignores it.
The retrieved code excerpts are sent to Anthropic, so only index code you are allowed to share.

## Run everything in Docker

    docker compose up -d --build

The container only sees the folder in `REPOS_DIR` (set it in `.env`; default is this project), mounted as `/repos`.
Index with `{"path":"/repos"}`, or `/repos/<name>` if `REPOS_DIR` holds several projects.

## Evals

With the database running, this indexes the repo, scores every question and writes `eval/results/`:

    java -jar target/codebase-assistant.jar --spring.main.web-application-type=none --eval.file=eval/petclinic.json --eval.repo=../spring-petclinic

Add `--eval.answers=false` to score retrieval only (no Claude calls), and `--assistant.chunking=lines` for the baseline.
An eval run replaces the index.

## Use

    curl -s localhost:8085/index  -H "Content-Type: application/json" -d '{"path":"C:/path/to/repo"}'
    curl -s localhost:8085/search -H "Content-Type: application/json" -d '{"question":"Where are JWTs decoded?"}'
    curl -s localhost:8085/ask    -H "Content-Type: application/json" -d '{"question":"Where are JWTs decoded?"}'
