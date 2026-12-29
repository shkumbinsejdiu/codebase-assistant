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
The retrieved code excerpts are sent to Anthropic, so only index code you are allowed to share.

## Use

    curl -s localhost:8085/index  -H "Content-Type: application/json" -d '{"path":"C:/path/to/repo"}'
    curl -s localhost:8085/search -H "Content-Type: application/json" -d '{"question":"Where are JWTs decoded?"}'
    curl -s localhost:8085/ask    -H "Content-Type: application/json" -d '{"question":"Where are JWTs decoded?"}'
