package com.campus.scheduling.dataset;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import org.junit.jupiter.api.Test;

class SimpleCsvParserTest {

    @Test
    void parsesSimpleRecords() {
        assertThat(SimpleCsvParser.parse("a,b,c\n1,2,3\n"))
                .containsExactly(List.of("a", "b", "c"), List.of("1", "2", "3"));
    }

    @Test
    void handlesCrlfAndAMissingFinalNewline() {
        assertThat(SimpleCsvParser.parse("a,b\r\n1,2"))
                .containsExactly(List.of("a", "b"), List.of("1", "2"));
    }

    @Test
    void aTrailingCommaProducesAnEmptyLastField() {
        assertThat(SimpleCsvParser.parse("a,b,\n1,2,\n"))
                .containsExactly(List.of("a", "b", ""), List.of("1", "2", ""));
    }

    @Test
    void handlesQuotedFieldsEscapedQuotesAndEmbeddedNewlines() {
        assertThat(SimpleCsvParser.parse("\"x, y\",2\n\"say \"\"hi\"\"\",1\n\"line1\nline2\",z\n"))
                .containsExactly(List.of("x, y", "2"), List.of("say \"hi\"", "1"), List.of("line1\nline2", "z"));
    }

    @Test
    void skipsBlankLines() {
        assertThat(SimpleCsvParser.parse("a\n\n\nb\n")).containsExactly(List.of("a"), List.of("b"));
    }

    @Test
    void ignoresAByteOrderMark() {
        assertThat(SimpleCsvParser.parse("\uFEFFa,b\n").get(0)).containsExactly("a", "b");
    }

    @Test
    void emptyContentHasNoRecords() {
        assertThat(SimpleCsvParser.parse("")).isEmpty();
    }

    @Test
    void anUnterminatedQuoteIsAnError() {
        assertThatThrownBy(() -> SimpleCsvParser.parse("\"abc"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}