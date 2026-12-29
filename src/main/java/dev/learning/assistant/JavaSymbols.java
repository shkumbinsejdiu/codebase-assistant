package dev.learning.assistant;

import com.github.javaparser.JavaParser;
import com.github.javaparser.ParserConfiguration;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.body.BodyDeclaration;
import com.github.javaparser.ast.body.CallableDeclaration;
import com.github.javaparser.ast.body.CompactConstructorDeclaration;
import com.github.javaparser.ast.body.TypeDeclaration;
import com.github.javaparser.ast.nodeTypes.NodeWithSimpleName;

import java.util.List;

final class JavaSymbols {

    /** Methods and constructors, including their Javadoc and annotations. Empty if the file does not parse. */
    static List<Chunker.Symbol> find(String content) {
        var configuration = new ParserConfiguration()
                .setLanguageLevel(ParserConfiguration.LanguageLevel.BLEEDING_EDGE);
        var result = new JavaParser(configuration).parse(content);
        if (!result.isSuccessful()) {
            return List.of();
        }
        CompilationUnit unit = result.getResult().orElseThrow();
        return unit.findAll(BodyDeclaration.class).stream()
                .filter(d -> d instanceof CallableDeclaration<?> || d instanceof CompactConstructorDeclaration)
                .map(JavaSymbols::symbol)
                .toList();
    }

    private static Chunker.Symbol symbol(BodyDeclaration<?> declaration) {
        var range = declaration.getRange().orElseThrow();
        int start = declaration.getComment()
                .flatMap(comment -> comment.getRange())
                .map(comment -> Math.min(comment.begin.line, range.begin.line))
                .orElse(range.begin.line);
        String type = declaration.findAncestor(TypeDeclaration.class)
                .map(t -> t.getNameAsString() + ".")
                .orElse("");
        String name = ((NodeWithSimpleName<?>) declaration).getNameAsString();
        return new Chunker.Symbol(start, range.end.line, type + name);
    }
}
