package dev.learning.assistant;

import org.springframework.ai.document.Document;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** Runs only when eval.file is set: indexes eval.repo, scores every question and writes a report. */
@Component
@ConditionalOnProperty("eval.file")
class Evaluator implements ApplicationRunner {

    record Question(int id, String type, String question, List<String> files, List<String> facts, Boolean allFiles) {}

    record EvalSet(String repo, String commit, String status, List<Question> questions) {}

    record Row(int id, String type, String question, Metrics retrieval, String answer, Boolean cited,
               Boolean correct, String judgeReason, Boolean yourGrade, long inputTokens, long outputTokens,
               double seconds, String error) {}

    private final Indexer indexer;
    private final Answerer answerer;
    private final Judge judge;
    private final Retriever retriever;

    @Value("${eval.file}") private Path file;
    @Value("${eval.repo}") private Path repo;
    @Value("${eval.answers:true}") private boolean withAnswers;
    @Value("${assistant.chunking}") private String chunking;
    @Value("${assistant.hybrid}") private boolean hybrid;
    @Value("${assistant.rerank}") private boolean rerank;
    @Value("${assistant.model}") private String model;
    @Value("${assistant.top-k}") private int topK;
    @Value("${assistant.input-price}") private double inputPrice;
    @Value("${assistant.output-price}") private double outputPrice;

    Evaluator(Indexer indexer, Answerer answerer, Judge judge, Retriever retriever) {
        this.indexer = indexer;
        this.answerer = answerer;
        this.judge = judge;
        this.retriever = retriever;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        var mapper = JsonMapper.builder().build();
        EvalSet set = mapper.readValue(Files.readString(file), EvalSet.class);
        indexer.index(repo.toAbsolutePath().normalize());

        List<Row> rows = set.questions().stream().map(this::score).toList();

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("chunking", chunking);
        summary.put("hybrid", hybrid);
        summary.put("rerank", rerank);
        summary.put("questions", rows.size());
        List<Metrics> retrieval = rows.stream().map(Row::retrieval).filter(m -> m != null).toList();
        summary.put("hit@" + topK, retrieval.stream().mapToDouble(m -> m.hit() ? 1 : 0).average().orElse(0));
        summary.put("recall@" + topK, retrieval.stream().mapToDouble(Metrics::recall).average().orElse(0));
        summary.put("mrr", retrieval.stream().mapToDouble(Metrics::reciprocalRank).average().orElse(0));
        if (withAnswers) {
            summary.put("model", model);
            summary.put("correct", share(rows, r -> true, r -> Boolean.TRUE.equals(r.correct())));
            for (String type : rows.stream().map(Row::type).distinct().toList()) {
                summary.put("correct." + type,
                        share(rows, r -> r.type().equals(type), r -> Boolean.TRUE.equals(r.correct())));
            }
            summary.put("citedExpectedFile",
                    share(rows, r -> r.cited() != null, r -> Boolean.TRUE.equals(r.cited())));
            double dollars = rows.stream()
                    .mapToDouble(r -> r.inputTokens() * inputPrice + r.outputTokens() * outputPrice)
                    .sum() / 1_000_000;
            summary.put("answerCostPerQuestionUsd", dollars / rows.size());
            summary.put("averageSeconds", rows.stream().mapToDouble(Row::seconds).average().orElse(0));
            summary.put("errors", rows.stream().filter(r -> r.error() != null).count());
        }

        Path results = file.toAbsolutePath().resolveSibling("results");
        Files.createDirectories(results);
        Path report = results.resolve(chunking + (withAnswers ? "" : "-retrieval") + ".json");
        Files.writeString(report, mapper.writerWithDefaultPrettyPrinter()
                .writeValueAsString(Map.of("summary", summary, "rows", rows)));
        summary.forEach((key, value) -> System.out.println("EVAL " + key + " = " + value));
        System.out.println("EVAL report = " + report);
        System.exit(0); // the HTTP client's idle threads would otherwise keep the JVM waiting
    }

    private Row score(Question q) {
        List<Document> excerpts = retriever.retrieve(q.question());
        List<String> ranked = excerpts.stream().map(d -> (String) d.getMetadata().get("file")).toList();
        Metrics metrics = q.files().isEmpty() ? null : Metrics.of(q.files(), ranked);
        if (!withAnswers) {
            return new Row(q.id(), q.type(), q.question(), metrics, null, null, null, null, null, 0, 0, 0, null);
        }
        try {
            long start = System.nanoTime();
            Answerer.Answer answer = answerer.answer(q.question(), excerpts);
            double seconds = (System.nanoTime() - start) / 1e9;
            Predicate<String> mentioned = path -> answer.text().contains(path);
            Boolean cited = q.files().isEmpty() ? null
                    : Boolean.TRUE.equals(q.allFiles()) ? q.files().stream().allMatch(mentioned) : q.files().stream().anyMatch(mentioned);
            Judge.Verdict verdict = judge.grade(q.type(), q.question(), q.facts(), answer.text());
            return new Row(q.id(), q.type(), q.question(), metrics, answer.text(), cited, verdict.correct(),
                    verdict.reason(), null, answer.inputTokens(), answer.outputTokens(), seconds, null);
        } catch (RuntimeException e) {
            return new Row(q.id(), q.type(), q.question(), metrics, null, null, null, null, null, 0, 0, 0,
                    e.toString());
        }
    }

    private static double share(List<Row> rows, Predicate<Row> in, Predicate<Row> passed) {
        List<Row> selected = new ArrayList<>(rows);
        selected.removeIf(in.negate());
        return selected.stream().mapToDouble(r -> passed.test(r) ? 1 : 0).average().orElse(0);
    }
}
