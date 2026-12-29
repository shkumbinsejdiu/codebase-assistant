package dev.learning.assistant;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SymbolChunkingTest {

    private static List<String> symbols(List<Chunker.Chunk> chunks) {
        return chunks.stream().map(Chunker.Chunk::symbol).filter(s -> !s.isEmpty()).toList();
    }

    @Test
    void javaMethodsKeepJavadocAndAnnotations() {
        var chunks = Chunker.chunk("A.java", """
                class A {
                    private int x;

                    /** Says hi. */
                    @Deprecated
                    void hi() {
                    }

                    A() {
                    }
                }
                """);
        assertEquals(List.of("A.hi", "A.A"), symbols(chunks));
        var hi = chunks.stream().filter(c -> c.symbol().equals("A.hi")).findFirst().orElseThrow();
        assertEquals(4, hi.startLine());
        assertEquals(7, hi.endLine());
        assertTrue(chunks.get(0).text().contains("private int x"));
    }

    @Test
    void brokenJavaFallsBackToLines() {
        var content = "class A { void oops( }";
        assertEquals(Chunker.chunk(content), Chunker.chunk("A.java", content));
    }

    @Test
    void pythonFunctionsMethodsAndDecorators() {
        var chunks = Chunker.chunk("a.py", """
                # héllo, non-ASCII text shifts byte offsets
                import os

                class Greeter:
                    @staticmethod
                    def greet():
                        return "hi"

                async def main():
                    Greeter.greet()
                """);
        assertEquals(List.of("Greeter.greet", "main"), symbols(chunks));
        var greet = chunks.stream().filter(c -> c.symbol().equals("Greeter.greet")).findFirst().orElseThrow();
        assertEquals(5, greet.startLine());
        assertEquals(7, greet.endLine());
    }

    @Test
    void longMethodIsSplitAndKeepsItsName() {
        var body = "        run();\n".repeat(60);
        var chunks = Chunker.chunk("A.java", "class A {\n    void big() {\n" + body + "    }\n}\n");
        assertEquals(3, chunks.stream().filter(c -> c.symbol().equals("A.big")).count());
    }
}
