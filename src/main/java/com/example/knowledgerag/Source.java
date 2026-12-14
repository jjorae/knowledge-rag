package com.example.knowledgerag;

import org.springframework.ai.document.Document;

// 검색 결과를 사용자 답변에 그대로 연결할 수 있는 공통 DTO 정의
public record Source(String documentId, String fileName,
                     int chunkIndex, Double score, String text) {
    public static Source from(Document doc) {
        var m = doc.getMetadata();
        return new Source(String.valueOf(m.get("document_id")),
                String.valueOf(m.get("file_name")),
                ((Number) m.get("chunk_index")).intValue(),
                doc.getScore(), doc.getText());
    }
}
