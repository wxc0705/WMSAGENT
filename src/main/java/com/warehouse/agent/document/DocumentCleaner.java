package com.warehouse.agent.document;

import com.warehouse.agent.util.TextEncodingSanitizer;
import org.springframework.stereotype.Component;

@Component
public class DocumentCleaner {

    public String clean(String text) {
        return clean(text, null);
    }

    public String clean(String text, String fileType) {
        if (text == null) {
            return "";
        }

        String cleaned = TextEncodingSanitizer.cleanForRagContext(text);

        if (isMarkdownFileType(fileType) || looksLikeMarkdown(cleaned)) {
            cleaned = cleanMarkdown(cleaned);
        }

        cleaned = cleaned.replace("\uFEFF", "");
        cleaned = cleaned.replace("\r\n", "\n").replace('\r', '\n');
        cleaned = cleaned.replaceAll("[\\p{Cntrl}&&[^\n\t]]", " ");
        cleaned = cleaned.replace('\t', ' ');
        cleaned = cleaned.replaceAll("[ ]{2,}", " ");
        cleaned = cleaned.replaceAll("\n{3,}", "\n\n");
        return TextEncodingSanitizer.cleanForRagContext(cleaned);
    }

    String cleanMarkdown(String text) {
        String cleaned = text;

        cleaned = cleaned.replaceAll("<!--.*?-->", "");

        cleaned = cleaned.replaceAll("<[^>]+>", "");

        cleaned = cleaned.replaceAll("(?m)^```\\w*\\s*$", "");

        cleaned = cleaned.replaceAll("(?m)^#{1,6}\\s+", "");

        cleaned = cleaned.replaceAll("(?m)^>\\s?", "");

        cleaned = cleaned.replaceAll("(?m)^[\\-\\*_]{3,}\\s*$", "");

        cleaned = cleaned.replaceAll("(?m)^\\d+[\\.)]\\s+", "");

        cleaned = cleaned.replaceAll("(?m)^[\\-\\*\\+]\\s+", "");

        cleaned = cleaned.replace("|", " ");

        cleaned = cleaned.replaceAll("\\[\\^\\d+\\]", "");
        cleaned = cleaned.replaceAll("(?m)^\\[\\^\\d+\\]:\\s*.*$", "");

        cleaned = cleaned.replaceAll("(?m)^\\[.*?\\]:\\s*\\S+\\s*$", "");

        cleaned = cleaned.replaceAll("!\\[(.*?)\\]\\(.*?\\)", "$1");

        cleaned = cleaned.replaceAll("\\[(.+?)\\]\\(.+?\\)", "$1");

        cleaned = cleaned.replaceAll("\\[(.+?)\\]\\[.*?\\]", "$1");

        cleaned = cleaned.replaceAll("\\*\\*(.+?)\\*\\*", "$1");
        cleaned = cleaned.replaceAll("__(.+?)__", "$1");

        cleaned = cleaned.replaceAll("(?<!\\*)\\*(?!\\*)(.+?)(?<!\\*)\\*(?!\\*)", "$1");
        cleaned = cleaned.replaceAll("(?<!_)_(?!_)(.+?)(?<!_)_(?!_)", "$1");

        cleaned = cleaned.replaceAll("~~(.+?)~~", "$1");

        cleaned = cleaned.replaceAll("`(.+?)`", "$1");

        return cleaned;
    }

    private boolean isMarkdownFileType(String fileType) {
        return "md".equalsIgnoreCase(fileType) || "markdown".equalsIgnoreCase(fileType);
    }

    private boolean looksLikeMarkdown(String text) {
        if (text == null || text.length() < 3) {
            return false;
        }
        return lineMatches(text, "^#{1,6}\\s")
                || text.contains("```")
                || text.contains("**")
                || text.contains("[")
                || lineMatches(text, "^\\>\\s")
                || lineMatches(text, "^[\\-\\*\\+]\\s");
    }

    private boolean lineMatches(String text, String pattern) {
        String[] lines = text.split("\\n", 20);
        for (String line : lines) {
            if (line.matches(pattern + ".*")) {
                return true;
            }
        }
        return false;
    }
}
