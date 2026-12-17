package com.proctor.report;

import java.util.regex.Pattern;

/**
 * Converts the report text to HTML. Supports "## " headings, "- " or "* " bullet lists, paragraphs and
 * **bold**. Everything is escaped first, so the result is safe to put in a page.
 */
final class SimpleMarkdown {

    private static final Pattern BOLD = Pattern.compile("\\*\\*(.+?)\\*\\*");

    private SimpleMarkdown() {
    }

    static String toHtml(String text) {
        StringBuilder html = new StringBuilder();
        boolean inList = false;
        StringBuilder paragraph = new StringBuilder();

        for (String raw : text.replace("\r", "").split("\n")) {
            String line = raw.trim();

            if (line.startsWith("- ") || line.startsWith("* ")) {
                flushParagraph(html, paragraph);
                if (!inList) {
                    html.append("<ul>\n");
                    inList = true;
                }
                html.append("<li>").append(inline(line.substring(2).trim())).append("</li>\n");
                continue;
            }
            if (inList) {
                html.append("</ul>\n");
                inList = false;
            }
            if (line.startsWith("#")) {
                flushParagraph(html, paragraph);
                String heading = line.replaceFirst("^#+\\s*", "");
                html.append("<h2>").append(inline(heading)).append("</h2>\n");
            } else if (line.isEmpty()) {
                flushParagraph(html, paragraph);
            } else {
                if (paragraph.length() > 0) {
                    paragraph.append(' ');
                }
                paragraph.append(line);
            }
        }
        flushParagraph(html, paragraph);
        if (inList) {
            html.append("</ul>\n");
        }
        return html.toString();
    }

    private static void flushParagraph(StringBuilder html, StringBuilder paragraph) {
        if (paragraph.length() > 0) {
            html.append("<p>").append(inline(paragraph.toString())).append("</p>\n");
            paragraph.setLength(0);
        }
    }

    /** Escape first, then turn **bold** into tags: the tags are the only HTML that can appear. */
    private static String inline(String s) {
        return BOLD.matcher(Html.escape(s)).replaceAll("<strong>$1</strong>");
    }
}
