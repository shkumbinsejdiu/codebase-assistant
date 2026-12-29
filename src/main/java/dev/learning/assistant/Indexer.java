package dev.learning.assistant;

import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.MalformedInputException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
class Indexer {
    private static final Set<String> SKIP_DIRS = Set.of(".git", ".idea", "target", "build", "node_modules", "dist",
            "venv", ".venv", "__pycache__", "site-packages");
    // Config files are left out on purpose: they often hold secrets.
    private static final List<String> SUFFIXES = List.of(".java", ".kt", ".py", ".ts", ".js", ".sql", ".md", "pom.xml");

    private final VectorStore store;

    private final boolean codeAware;

    Indexer(VectorStore store, @Value("${assistant.chunking}") String chunking) {
        if (!chunking.equals("code") && !chunking.equals("lines")) {
            throw new IllegalArgumentException("assistant.chunking must be code or lines: " + chunking);
        }
        this.codeAware = chunking.equals("code");
        this.store = store;
    }

    record Result(int files, int chunks) {}

    /** Replaces whatever was indexed before: one repository at a time. */
    Result index(Path root) throws IOException {
        if (!Files.isDirectory(root)) {
            throw new IllegalArgumentException("Not a directory: " + root);
        }
        List<Document> documents = new ArrayList<>();
        int files = 0;
        for (Path file : sourceFiles(root)) {
            String content;
            try {
                content = Files.readString(file);
            } catch (MalformedInputException notText) {
                continue;
            }
            String name = root.relativize(file).toString().replace('\\', '/');
            List<Chunker.Chunk> chunks = codeAware ? Chunker.chunk(name, content) : Chunker.chunk(content);
            for (Chunker.Chunk chunk : chunks) {
                String header = chunk.symbol().isEmpty() ? name : name + " " + chunk.symbol();
                documents.add(new Document(header + "\n" + chunk.text(), Map.of("file", name,
                                "startLine", chunk.startLine(), "endLine", chunk.endLine(), "symbol", chunk.symbol())));
            }
            files++;
        }
        store.delete("startLine >= 0");
        if (!documents.isEmpty()) {
            store.add(documents);
        }
        return new Result(files, documents.size());
    }

    static List<Path> sourceFiles(Path root) throws IOException {
        List<Path> found = new ArrayList<>();
        Files.walkFileTree(root, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                boolean skip = !dir.equals(root) && SKIP_DIRS.contains(dir.getFileName().toString());
                return skip ? FileVisitResult.SKIP_SUBTREE : FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                String name = file.getFileName().toString();
                if (attrs.isRegularFile() && attrs.size() < 200_000 && SUFFIXES.stream().anyMatch(name::endsWith)) {
                    found.add(file);
                }
                return FileVisitResult.CONTINUE;
            }
        });
        found.sort(null);
        return found;
    }
}
