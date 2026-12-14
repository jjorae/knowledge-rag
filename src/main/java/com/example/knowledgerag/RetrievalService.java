package com.example.knowledgerag;

import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class RetrievalService {
    private final VectorStore store;

    public RetrievalService(VectorStore store) {
        this.store = store;
    }

    public List<Document> search(String question) {
        // topK = 5는 최대 5개 결과, threshold = 0.5는 초기 실험값
        // 데이터와 모델에 따라 튜닝해야 하며 점수를 확률처럼 해석하지 않음
        return store.similaritySearch(SearchRequest.builder()
                        .query(question).topK(5).similarityThreshold(0.5)
                .build());
    }
}
