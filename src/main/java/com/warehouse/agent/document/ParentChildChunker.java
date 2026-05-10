package com.warehouse.agent.document;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;


/*
 *
 * 父子切片分割
 *
 * */
@Component
public class ParentChildChunker {

    private final int parentMaxChars;
    private final int parentOverlapChars;
    private final int childMaxChars;
    private final int childOverlapChars;

    public ParentChildChunker(@Value("${agent.chunk.parent-max-chars}") int parentMaxChars,
                              @Value("${agent.chunk.parent-overlap-chars}") int parentOverlapChars,
                              @Value("${agent.chunk.child-max-chars}") int childMaxChars,
                              @Value("${agent.chunk.child-overlap-chars}") int childOverlapChars) {
        this.parentMaxChars = parentMaxChars; // 父块
        this.parentOverlapChars = parentOverlapChars; // 父块重叠
        this.childMaxChars = childMaxChars; // 子块
        this.childOverlapChars = childOverlapChars; // 子块重叠
    }

    public List<ParentChunkDraft> chunk(String text, String fileName) {

        List<ParentChunkDraft> result = new ArrayList<>();
        if (text == null || text.isBlank()) {
            return result;
        }

        // 父块区间，确保最小为300，避免由于 parentMaxChars 长度过短，导致切割频繁
        int maxChars = Math.max(300, parentMaxChars);

        // 父块处理
        List<String> parentTexts = splitByParagraph(text, maxChars);
        for (int i = 0; i < parentTexts.size(); i++) {
            String parentText = parentTexts.get(i).trim();
            if (parentText.isEmpty()) {
                continue;
            }
            int chunkNo = result.size() + 1;
            // 为父块生成标题
            String title = buildTitle(parentText, fileName, chunkNo);

            result.add(new ParentChunkDraft(
                    chunkNo,
                    title,
                    parentText,
                    splitChildren(parentText, title)
            ));
        }
        return result;
    }

    // 父块处理
    private List<String> splitByParagraph(String text, int maxChars) {

        List<String> chunks = new ArrayList<>(); // 父块文本列表
        StringBuilder current = new StringBuilder(); // current父文本暂存，满足父块长度要求后存入chunks
        String overlapTail = ""; // 上一个父块的尾部文本（用于父块间重叠）

        // 父块处理,遍历每一个段落  \n 匹配一个换行符 \s*：匹配零个或多个空白字符 \n：再匹配一个换行符。
        for (String paragraph : text.split("\\n\\s*\\n")) {

            String part = paragraph.trim();
            if (part.isEmpty()) {
                continue;
            }

            // 父块长度超过maxChars
            if (part.length() > maxChars) {
                flushCurrent(chunks, current);
                List<String> subChunks = splitWindow(part, maxChars, parentOverlapChars);
                if (!subChunks.isEmpty()) {
                    chunks.addAll(subChunks);
                    String lastSub = subChunks.get(subChunks.size() - 1);
                    overlapTail = lastSub.substring(Math.max(0, lastSub.length() - parentOverlapChars));
                }
                continue;
            }
            // 判断当前 current 是否已经超过 maxChars，则将 current 添加到 chunks
            if (current.length() > 0 && current.length() + part.length() + 2 > maxChars) {
                flushCurrent(chunks, current);
                // 保存当前父块尾部，用于下一个父块开头重叠
                if (parentOverlapChars > 0 && !chunks.isEmpty()) {
                    String lastFlushed = chunks.get(chunks.size() - 1);
                    overlapTail = lastFlushed.substring(Math.max(0, lastFlushed.length() - parentOverlapChars));
                }
            }

            // 如果 current 为空且存在重叠尾部，先填入重叠文本
            if (current.length() == 0 && !overlapTail.isEmpty()) {
                current.append(overlapTail);
                overlapTail = "";
            }

            // 添加当前段落
            if (current.length() > 0) {
                current.append("\n\n");
            }
            // 将段落添加到 current
            current.append(part);
        }

        flushCurrent(chunks, current);
        return chunks;
    }


    // 子块处理
    private List<ChildChunkDraft> splitChildren(String parentText, String title) {
        int maxChars = Math.max(120, childMaxChars);
        int overlap = Math.min(Math.max(0, childOverlapChars), maxChars / 2);

        List<String> childTexts = splitWindow(parentText, maxChars, overlap);
        List<ChildChunkDraft> children = new ArrayList<>();
        for (int i = 0; i < childTexts.size(); i++) {
            children.add(new ChildChunkDraft(i + 1, title, childTexts.get(i)));
        }
        return children;
    }

    // 存储
    private List<String> splitWindow(String text, int maxChars, int overlap) {
        List<String> chunks = new ArrayList<>();
        int start = 0;

        // 判断起始位置是否大于文本长度
        while (start < text.length()) {

            // 判断结束位置是否大于文本长度
            int end = Math.min(start + maxChars, text.length());
            if (end < text.length()) {
                end = findReadableBreak(text, start, end, maxChars);
            }
            String chunk = text.substring(start, end).trim();
            if (!chunk.isEmpty()) {
                chunks.add(chunk);
            }
            if (end >= text.length()) {
                break;
            }
            int nextStart = Math.max(end - overlap, start + 1);
            start = Math.min(nextStart, text.length());
        }
        return chunks;
    }

    // 寻找可读的断点
    private int findReadableBreak(String text, int start, int end, int maxChars) {
        int lowerBound = start + Math.max(80, maxChars / 2);
        for (int i = end; i > lowerBound; i--) {
            char ch = text.charAt(i - 1);
            if (ch == '\n' || ch == ' ' || ch == '。' || ch == '；' || ch == ';' || ch == '.') {
                return i;
            }
        }
        return end;
    }

    // 处理父块文本超长问题，当首段超长什么也不做，当剩余段超长，则将剩余段 current 直接加入到 chunks 父块文本中
    private void flushCurrent(List<String> chunks, StringBuilder current) {
        if (current.length() > 0) {
            chunks.add(current.toString());
            current.setLength(0);
        }
    }

    // 根据文本内容构建标题，如果没有合适文字，则使用“文件名 + 编号”作为默认标题
    private String buildTitle(String text, String fileName, int chunkNo) {
        for (String line : text.split("\\n")) {
            String candidate = line.trim();
            if (!candidate.isEmpty()) {
                return candidate.length() > 80 ? candidate.substring(0, 80) : candidate;
            }
        }
        return (fileName == null || fileName.isBlank() ? "document" : fileName) + " #" + chunkNo;
    }
}
