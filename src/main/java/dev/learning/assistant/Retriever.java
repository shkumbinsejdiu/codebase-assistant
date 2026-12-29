package dev.learning.assistant;

import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Finds the excerpts for a question: vector search, optionally merged with keyword search and reranked. */
@Service
class Retriever {
    private static final int CANDIDATES = 50;

    private final VectorStore store;
    private final KeywordSearch keywords;
    private final Reranker reranker;
    private final boolean hybrid;
    private final boolean rerank;
    private final int topK;

    Retriever(VectorStore store, KeywordSearch keywords, Reranker reranker,
              @Value("${assistant.hybrid}") boolean hybrid, @Value("${assistant.rerank}") boolean rerank,
              @Value("${assistant.top-k}") int topK) {
        this.store = store;
        this.keywords = keywords;
        this.reranker = reranker;
        this.hybrid = hybrid;
        this.rerank = rerank;
        this.topK = topK;
    }

    List<Document> retrieve(String question) {
        int wanted = hybrid || rerank ? CANDIDATES : topK;
        List<Document> found = store.similaritySearch(SearchRequest.builder().query(question).topK(wanted).build());
        if (hybrid) {
            found = fuse(List.of(found, keywords.search(question, CANDIDATES)));
        }
        if (rerank) {
            found = reranker.rerank(question, found);
        }
        return found.stream().limit(topK).toList();
    }

    /**
     * Reciprocal rank fusion: a result scores 1/(60+rank) in each list it appears in. It only uses
     * ranks, so the two searches do not need comparable scores.
     */
    static List<Document> fuse(List<List<Document>> rankings) {
        Map<String, Double> scores = new LinkedHashMap<>();
        Map<String, Document> documents = new LinkedHashMap<>();
        for (List<Document> ranking : rankings) {
            for (int i = 0; i < ranking.size(); i++) {
                Document document = ranking.get(i);
                scores.merge(document.getId(), 1.0 / (61 + i), Double::sum);
                documents.putIfAbsent(document.getId(), document);
            }
        }
        List<Document> fused = new ArrayList<>();
        scores.entrySet().stream()
                .sorted(Map.Entry.<String, Double>comparingByValue().reversed())
                .forEach(e -> fused.add(documents.get(e.getKey()).mutate().score(e.getValue()).build()));
        return fused;
    }
}
