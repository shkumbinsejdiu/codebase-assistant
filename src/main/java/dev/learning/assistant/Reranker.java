package dev.learning.assistant;

import ai.djl.huggingface.tokenizers.Encoding;
import ai.djl.huggingface.tokenizers.HuggingFaceTokenizer;
import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;
import org.springframework.ai.document.Document;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * A local cross-encoder: it reads the question and one excerpt together and scores how well they match.
 * Slower than comparing vectors, so it only reorders the candidates that search already found.
 */
@Service
class Reranker {
    private static final String SOURCE = "https://huggingface.co/Xenova/ms-marco-MiniLM-L-6-v2/resolve/main/";

    private final Path cache;
    private HuggingFaceTokenizer tokenizer;
    private OrtSession session;

    Reranker(@Value("${assistant.model-cache}") Path cache) {
        this.cache = cache;
    }

    List<Document> rerank(String question, List<Document> candidates) {
        load();
        record Scored(Document document, double score) {}
        return candidates.stream()
                .map(d -> new Scored(d, score(question, d.getText())))
                .sorted(Comparator.comparingDouble(Scored::score).reversed())
                .map(s -> s.document().mutate().score(s.score()).build())
                .toList();
    }

    private double score(String question, String excerpt) {
        Encoding encoding = tokenizer.encode(question, excerpt);
        var environment = OrtEnvironment.getEnvironment();
        try (var ids = OnnxTensor.createTensor(environment, new long[][] {encoding.getIds()});
             var mask = OnnxTensor.createTensor(environment, new long[][] {encoding.getAttentionMask()});
             var types = OnnxTensor.createTensor(environment, new long[][] {encoding.getTypeIds()});
             var result = session.run(Map.of("input_ids", ids, "attention_mask", mask, "token_type_ids", types))) {
            return ((float[][]) result.get(0).getValue())[0][0];
        } catch (OrtException e) {
            throw new IllegalStateException("Reranking failed", e);
        }
    }

    // Loaded on first use, so the model is only downloaded when reranking is switched on.
    private synchronized void load() {
        if (session != null) {
            return;
        }
        try {
            tokenizer = HuggingFaceTokenizer.builder()
                    .optTokenizerPath(download("tokenizer.json", "reranker-tokenizer.json"))
                    .optTruncation(true)
                    .optMaxLength(512)
                    .optPadding(false)
                    .build();
            session = OrtEnvironment.getEnvironment()
                    .createSession(download("onnx/model.onnx", "reranker.onnx").toString());
        } catch (IOException e) {
            throw new UncheckedIOException("Could not load the reranking model", e);
        } catch (OrtException e) {
            throw new IllegalStateException("Could not load the reranking model", e);
        }
    }

    private Path download(String remote, String local) throws IOException {
        Path target = cache.resolve(local);
        if (Files.exists(target)) {
            return target;
        }
        Files.createDirectories(cache);
        Path partial = cache.resolve(local + ".part");
        try {
            var client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build();
            var response = client.send(HttpRequest.newBuilder(URI.create(SOURCE + remote)).build(),
                    HttpResponse.BodyHandlers.ofFile(partial));
            if (response.statusCode() != 200) {
                throw new IOException("Download failed with status " + response.statusCode() + ": " + remote);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Download interrupted: " + remote, e);
        }
        return Files.move(partial, target, StandardCopyOption.REPLACE_EXISTING);
    }
}
