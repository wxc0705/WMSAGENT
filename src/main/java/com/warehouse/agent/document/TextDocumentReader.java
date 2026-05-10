package com.warehouse.agent.document;

import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;

@Component
public class TextDocumentReader implements DocumentReader {

    private static final Set<String> SUPPORTED_EXTENSIONS = Set.of(
            "txt", "md", "markdown", "csv", "json", "log", "sql", "yaml", "yml", "xml"
    );
    private static final List<Charset> CANDIDATE_CHARSETS = List.of(
            StandardCharsets.UTF_8,
            Charset.forName("GB18030"),
            Charset.forName("GBK")
    );

    @Override
    public boolean supports(MultipartFile file) {
        String filename = file.getOriginalFilename();
        if (filename == null || !filename.contains(".")) {
            return true;
        }
        String extension = filename.substring(filename.lastIndexOf('.') + 1).toLowerCase();
        return SUPPORTED_EXTENSIONS.contains(extension);
    }

    @Override
    public String read(MultipartFile file) throws IOException {
        byte[] bytes = file.getBytes();
        if (bytes.length == 0) {
            return "";
        }
        if (hasUtf8Bom(bytes)) {
            return new String(bytes, 3, bytes.length - 3, StandardCharsets.UTF_8);
        }
        String bestText = null;
        int bestScore = Integer.MAX_VALUE;
        for (Charset charset : CANDIDATE_CHARSETS) {
            String text = decode(bytes, charset);
            int score = qualityScore(text);
            if (score < bestScore) {
                bestScore = score;
                bestText = text;
            }
        }
        return bestText == null ? new String(bytes, StandardCharsets.UTF_8) : bestText;
    }

    private boolean hasUtf8Bom(byte[] bytes) {
        return bytes.length >= 3
                && (bytes[0] & 0xFF) == 0xEF
                && (bytes[1] & 0xFF) == 0xBB
                && (bytes[2] & 0xFF) == 0xBF;
    }

    private String decode(byte[] bytes, Charset charset) {
        try {
            CharsetDecoder decoder = charset.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT);
            CharBuffer buffer = decoder.decode(ByteBuffer.wrap(bytes));
            return buffer.toString();
        } catch (CharacterCodingException e) {
            return new String(bytes, charset);
        }
    }

    private int qualityScore(String text) {
        int score = 0;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch == '\uFFFD') {
                score += 200;
            }
            if (Character.isISOControl(ch) && ch != '\n' && ch != '\r' && ch != '\t') {
                score += 20;
            }
        }
        score += count(text, "Ã") * 80;
        score += count(text, "Â") * 80;
        score += count(text, "�") * 200;
        score += count(text, "æ") * 40;
        score += count(text, "ç") * 40;
        score += count(text, "è") * 40;
        score += count(text, "é") * 40;
        return score;
    }

    private int count(String text, String pattern) {
        int count = 0;
        int index = 0;
        while ((index = text.indexOf(pattern, index)) >= 0) {
            count++;
            index += pattern.length();
        }
        return count;
    }
}
