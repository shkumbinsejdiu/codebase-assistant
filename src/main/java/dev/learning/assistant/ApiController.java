package dev.learning.assistant;

import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

@RestController
class ApiController {
    private final Indexer indexer;
    private final Answerer answerer;
    private final VectorStore store;
    private final int topK;

    ApiController(Indexer indexer, Answerer answerer, VectorStore store, @Value("${assistant.top-k}") int topK) {
        this.indexer = indexer;
        this.answerer = answerer;
        this.store = store;
        this.topK = topK;
    }

    record IndexRequest(String path) {}

    record Question(String question) {}

    record Hit(Object file, Object symbol, Object startLine, Object endLine, Double score) {}

    record AskResponse(String answer, List<Hit> sources, long inputTokens, long outputTokens) {}

    @PostMapping("/index")
    Indexer.Result index(@RequestBody IndexRequest request) throws IOException {
        return indexer.index(Path.of(request.path()).toAbsolutePath().normalize());
    }

    /** Retrieval only, so it can be scored without calling Claude. */
    @PostMapping("/search")
    List<Hit> search(@RequestBody Question request) {
        return retrieve(request.question()).stream().map(ApiController::hit).toList();
    }

    @PostMapping("/ask")
    AskResponse ask(@RequestBody Question request) {
        List<Document> excerpts = retrieve(request.question());
        Answerer.Answer answer = answerer.answer(request.question(), excerpts);
        return new AskResponse(answer.text(), excerpts.stream().map(ApiController::hit).toList(),
                answer.inputTokens(), answer.outputTokens());
    }

    private List<Document> retrieve(String question) {
        return store.similaritySearch(SearchRequest.builder().query(question).topK(topK).build());
    }

    private static Hit hit(Document d) {
        return new Hit(d.getMetadata().get("file"), d.getMetadata().get("symbol"), d.getMetadata().get("startLine"),
                d.getMetadata().get("endLine"), d.getScore());
    }
}
