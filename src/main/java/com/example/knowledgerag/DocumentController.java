package com.example.knowledgerag;

import org.springframework.ai.document.Document;
import org.springframework.ai.reader.tika.TikaDocumentReader;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;

@RestController
@RequestMapping("/api/documents")
public class DocumentController {
    private final VectorStore store;
    public DocumentController(VectorStore store) {
        this.store = store;
    }

    @PostMapping
    public Map<String, Object> upload(@RequestParam("file")MultipartFile file) {
        if (file.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Empty file");

        String name = Objects.toString(file.getOriginalFilename(), "unknown");
        if (!name.toLowerCase(Locale.ROOT).matches(".*\\.(txt|pdf|docx|xlsx)$"))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported extension");

        // Tika로 텍스트 추출하고 TokenTextSplitter로 분할
        var raw = new TikaDocumentReader(file.getResource()).read();
        var chunks = TokenTextSplitter.builder().withChunkSize(500).build().apply(raw);

        String docId = UUID.randomUUID().toString();
        List<Document> batch = new ArrayList<>();

        for (var chunk : chunks) {
            if (chunk.getText() == null || chunk.getText().isBlank()) continue;
            batch.add(new Document(chunk.getText(), Map.of(
                    "document_id", docId,
                    "file_name", name,
                    "chunk_index", batch.size())));
        }

        if (batch.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No extractable text");

        // VectorStore에 저장
        store.add(batch);

        return Map.of("documentId", docId, "chunks", batch.size());
    }
}
