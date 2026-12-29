package dev.learning.assistant;

import org.junit.jupiter.api.Test;

import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChunkerTest {
    private static String lines(int count) {
        return IntStream.rangeClosed(1, count).mapToObj(i -> "line " + i).collect(Collectors.joining("\n"));
    }

    @Test
    void shortFileIsOneChunk() {
        var chunks = Chunker.chunk(lines(3));
        assertEquals(1, chunks.size());
        assertEquals(3, chunks.get(0).endLine());
    }

    @Test
    void neighboursOverlapAndReachTheLastLine() {
        var chunks = Chunker.chunk(lines(60));
        assertEquals(21, chunks.get(1).startLine());
        assertEquals(60, chunks.get(chunks.size() - 1).endLine());
        assertEquals(3, chunks.size());
    }

    @Test
    void emptyFileHasNoChunks() {
        assertTrue(Chunker.chunk("").isEmpty());
    }
}
