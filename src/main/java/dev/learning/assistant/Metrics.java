package dev.learning.assistant;

import java.util.List;

/** Retrieval scores for one question. ranked is the files of the search results, best first. */
record Metrics(boolean hit, double recall, double reciprocalRank) {

    static Metrics of(List<String> expected, List<String> ranked) {
        long found = expected.stream().filter(ranked::contains).count();
        int first = 0;
        for (int i = 0; i < ranked.size(); i++) {
            if (expected.contains(ranked.get(i))) {
                first = i + 1;
                break;
            }
        }
        return new Metrics(found > 0, (double) found / expected.size(), first == 0 ? 0 : 1.0 / first);
    }
}
