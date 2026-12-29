package dev.learning.assistant;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Java and Python files get one chunk per method or function. Everything else, and the code between
 * methods, is cut into fixed line windows with overlap, which is also the baseline to compare against.
 */
final class Chunker {
    // The local embedding model only reads about 256 tokens, so chunks stay small.
    static final int LINES = 25;
    static final int OVERLAP = 5;

    /** symbol is the method or function the chunk belongs to, or empty. */
    record Chunk(int startLine, int endLine, String text, String symbol) {}

    /** A method or function found by a parser. Lines are 1-based and inclusive. */
    record Symbol(int startLine, int endLine, String name) {}

    static List<Chunk> chunk(String fileName, String content) {
        if (fileName.endsWith(".java")) {
            return bySymbols(content, JavaSymbols.find(content));
        }
        if (fileName.endsWith(".py")) {
            return bySymbols(content, PythonSymbols.find(content));
        }
        return chunk(content);
    }

    /** With no symbols (nothing found, or the file did not parse) this is the same as line windows. */
    static List<Chunk> bySymbols(String content, List<Symbol> symbols) {
        List<String> lines = content.lines().toList();
        List<Chunk> chunks = new ArrayList<>();
        int next = 1; // first line not yet covered
        for (Symbol symbol : symbols.stream().sorted(Comparator.comparingInt(Symbol::startLine)).toList()) {
            if (symbol.startLine() < next) {
                continue; // nested inside the previous symbol, so already covered
            }
            int end = Math.min(symbol.endLine(), lines.size());
            window(lines, next, symbol.startLine() - 1, "", chunks);
            window(lines, symbol.startLine(), end, symbol.name(), chunks);
            next = end + 1;
        }
        window(lines, next, lines.size(), "", chunks);
        return chunks;
    }

    static List<Chunk> chunk(String content) {
        List<String> lines = content.lines().toList();
        List<Chunk> chunks = new ArrayList<>();
        window(lines, 1, lines.size(), "", chunks);
        return chunks;
    }

    private static void window(List<String> lines, int first, int last, String symbol, List<Chunk> out) {
        for (int start = first - 1; start < last; start += LINES - OVERLAP) {
            int end = Math.min(start + LINES, last);
            String text = String.join("\n", lines.subList(start, end));
            // Skips leftovers such as a lone closing brace.
            if (text.chars().anyMatch(Character::isLetterOrDigit)) {
                out.add(new Chunk(start + 1, end, text, symbol));
            }
            if (end == last) {
                break;
            }
        }
    }
}
