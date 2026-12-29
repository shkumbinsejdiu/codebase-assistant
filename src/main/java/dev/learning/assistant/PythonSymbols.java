package dev.learning.assistant;

import org.treesitter.TSNode;
import org.treesitter.TSParser;
import org.treesitter.TreeSitterPython;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

final class PythonSymbols {

    /** Functions and methods, including decorators. tree-sitter still finds them around syntax errors. */
    static List<Chunker.Symbol> find(String content) {
        TSParser parser = new TSParser();
        parser.setLanguage(new TreeSitterPython());
        var tree = parser.parseString(null, content);
        List<Chunker.Symbol> found = new ArrayList<>();
        walk(tree.getRootNode(), "", content.getBytes(StandardCharsets.UTF_8), found);
        return found;
    }

    private static void walk(TSNode node, String prefix, byte[] source, List<Chunker.Symbol> found) {
        for (int i = 0; i < node.getNamedChildCount(); i++) {
            TSNode outer = node.getNamedChild(i);
            TSNode child = outer.getType().equals("decorated_definition")
                    ? outer.getChildByFieldName("definition")
                    : outer;
            switch (child.getType()) {
                case "function_definition" -> found.add(new Chunker.Symbol(
                        outer.getStartPoint().getRow() + 1,
                        outer.getEndPoint().getRow() + 1,
                        prefix + name(child, source)));
                case "class_definition" -> walk(child, prefix + name(child, source) + ".", source, found);
                default -> walk(child, prefix, source, found); // if, try, class body and so on
            }
        }
    }

    // tree-sitter positions are byte offsets, not character offsets.
    private static String name(TSNode definition, byte[] source) {
        TSNode name = definition.getChildByFieldName("name");
        return new String(source, name.getStartByte(), name.getEndByte() - name.getStartByte(), StandardCharsets.UTF_8);
    }
}
