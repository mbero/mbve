package io.github.mbero.mbve.domain.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class FrontMatterTest {

    @Test
    void keyValueLinesAndListsAreReadAndTheBodyFollowsTheClosingLine() {
        FrontMatter.Parsed parsed = FrontMatter.parse("﻿---\r\ntitle: \"MCP\"\r\ntags: [blog-ready, 'video-ready', ]\r\n"
                + "empty:\r\n  - indented: ignored\r\n---\r\nBody line.\r\nSecond.\r\n");
        assertThat(parsed.data()).containsEntry("title", "MCP").containsEntry("empty", "")
                .containsEntry("tags", List.of("blog-ready", "video-ready")).doesNotContainKey("indented");
        assertThat(parsed.body()).isEqualTo("Body line.\nSecond.\n");
    }

    @Test
    void aTextWithoutAFullBlockIsAllBody() {
        assertThat(FrontMatter.parse("Only text.").data()).isEmpty();
        assertThat(FrontMatter.parse("Only text.").body()).isEqualTo("Only text.");
        FrontMatter.Parsed open = FrontMatter.parse("---\ntitle: X\nno closing line");
        assertThat(open.data()).isEmpty();
        assertThat(open.body()).isEqualTo("---\ntitle: X\nno closing line");
    }

    @Test
    void aValueIsTrimmedAndUnquotedOnlyWhenBothEndsMatch() {
        assertThat(FrontMatter.parseValue("  plain  ")).isEqualTo("plain");
        assertThat(FrontMatter.parseValue("'single'")).isEqualTo("single");
        assertThat(FrontMatter.parseValue("\"")).isEqualTo("");
        assertThat(FrontMatter.parseValue("\"half")).isEqualTo("\"half");
        assertThat(FrontMatter.parseValue("'half\"")).isEqualTo("'half\"");
        assertThat(FrontMatter.parseValue("[]")).isEqualTo(List.of());
        assertThat(FrontMatter.parseValue("[a")).isEqualTo("[a");
        assertThat(FrontMatter.parseValue(" x ")).isEqualTo("x");
    }
}
