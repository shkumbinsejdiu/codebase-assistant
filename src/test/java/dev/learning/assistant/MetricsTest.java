package dev.learning.assistant;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MetricsTest {

    @Test
    void scoresTheFirstExpectedFileAndTheShareFound() {
        var metrics = Metrics.of(List.of("a", "b"), List.of("x", "a", "a"));
        assertEquals(new Metrics(true, 0.5, 0.5), metrics);
    }

    @Test
    void nothingFoundScoresZero() {
        assertEquals(new Metrics(false, 0, 0), Metrics.of(List.of("a"), List.of("x")));
    }
}
