package dev.learning.assistant;

import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FusionTest {

    private static Document doc(String id) {
        return Document.builder().id(id).text(id).build();
    }

    @Test
    void aResultInBothListsBeatsOneThatTopsOnlyOne() {
        var fused = Retriever.fuse(List.of(List.of(doc("a"), doc("b")), List.of(doc("c"), doc("b"))));
        assertEquals(List.of("b", "a", "c"), fused.stream().map(Document::getId).toList());
    }
}
