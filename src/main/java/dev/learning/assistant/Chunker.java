package dev.learning.assistant;

import java.util.ArrayList;
import java.util.List;

/** Baseline chunking: fixed line windows with overlap. Week 8 compares this with per-method chunks. */
final class Chunker {
    // The local embedding model only reads about 256 tokens, so chunks stay small.
    static final int LINES = 25;
    static final int OVERLAP = 5;

    record Chunk(int startLine, int endLine, String text) {}

    static List<Chunk> chunk(String content) {
        List<String> lines = content.lines().toList();
        List<Chunk> chunks = new ArrayList<>();
        for (int start = 0; start < lines.size(); start += LINES - OVERLAP) {
            int end = Math.min(start + LINES, lines.size());
            String text = String.join("\n", lines.subList(start, end));
            if (!text.isBlank()) {
                chunks.add(new Chunk(start + 1, end, text));
            }
            if (end == lines.size()) {
                break;
            }
        }
        return chunks;
    }
}
