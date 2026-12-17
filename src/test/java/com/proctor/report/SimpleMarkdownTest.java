package com.proctor.report;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SimpleMarkdownTest {

    @Test
    void headingsBecomeH2() {
        assertEquals("<h2>Summary</h2>\n", SimpleMarkdown.toHtml("## Summary"));
        assertEquals("<h2>Title</h2>\n", SimpleMarkdown.toHtml("# Title"));
    }

    @Test
    void consecutiveBulletsShareOneList() {
        String html = SimpleMarkdown.toHtml("- one\n- two\n* three\n");

        assertEquals("<ul>\n<li>one</li>\n<li>two</li>\n<li>three</li>\n</ul>\n", html);
    }

    @Test
    void linesOfAParagraphAreJoinedAndBlankLinesSeparateParagraphs() {
        String html = SimpleMarkdown.toHtml("first line\nsecond line\n\nnext paragraph");

        assertEquals("<p>first line second line</p>\n<p>next paragraph</p>\n", html);
    }

    @Test
    void boldTextBecomesStrong() {
        assertEquals("<p>a <strong>b</strong> c</p>\n", SimpleMarkdown.toHtml("a **b** c"));
    }

    @Test
    void htmlInTheTextIsEscaped() {
        String html = SimpleMarkdown.toHtml("## <script>alert(1)</script>\n- <img src=x onerror=alert(1)>\nplain & simple");

        assertFalse(html.contains("<script>"));
        assertFalse(html.contains("<img"));
        assertTrue(html.contains("&lt;script&gt;"));
        assertTrue(html.contains("plain &amp; simple"));
    }
}
