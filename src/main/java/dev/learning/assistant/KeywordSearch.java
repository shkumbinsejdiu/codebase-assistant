package dev.learning.assistant;

import org.springframework.ai.document.Document;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * Postgres full-text search over the same chunks. Rare words weigh more than common ones, and camelCase
 * names are indexed both whole (PetValidator) and split (Pet Validator). It reads every row, which is fine
 * for one repository; a much larger index would need a stored, indexed tsvector column.
 */
@Service
class KeywordSearch {
    private static final String SQL = """
            WITH cleaned AS (
                SELECT id, content, metadata, regexp_replace(content, '[^A-Za-z0-9]+', ' ', 'g') AS words
                FROM vector_store),
            docs AS (
                SELECT id, content, metadata, to_tsvector('english',
                    words || ' ' || regexp_replace(words, '([a-z])([A-Z])', '\\1 \\2', 'g')) AS terms
                FROM cleaned),
            query AS (
                SELECT DISTINCT plainto_tsquery('english', word) AS q
                FROM unnest(string_to_array(?, ' ')) AS word
                WHERE numnode(plainto_tsquery('english', word)) > 0),
            weighted AS (
                SELECT q, ln(1 + (SELECT count(*) FROM docs)::float / count(*)) AS weight
                FROM query JOIN docs ON docs.terms @@ q
                GROUP BY q)
            SELECT docs.id::text AS id, docs.content, docs.metadata::text AS metadata
            FROM docs JOIN weighted ON docs.terms @@ weighted.q
            GROUP BY docs.id, docs.content, docs.metadata::text, docs.terms
            ORDER BY sum(weighted.weight * (1 + ts_rank(docs.terms, weighted.q))) DESC, docs.id
            LIMIT ?
            """;

    private final JdbcTemplate jdbc;
    private final JsonMapper mapper = JsonMapper.builder().build();

    KeywordSearch(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    List<Document> search(String question, int limit) {
        String words = String.join(" ", Arrays.stream(question.split("[^A-Za-z0-9]+"))
                .filter(word -> !word.isEmpty())
                .toList());
        return jdbc.query(SQL, (row, n) -> Document.builder()
                .id(row.getString("id"))
                .text(row.getString("content"))
                .metadata(mapper.readValue(row.getString("metadata"), new TypeReference<Map<String, Object>>() {}))
                .build(), words, limit);
    }
}
