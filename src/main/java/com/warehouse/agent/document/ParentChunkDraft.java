package com.warehouse.agent.document;

import java.util.List;

public record ParentChunkDraft(Integer chunkNo, String title, String content, List<ChildChunkDraft> children) {
}
