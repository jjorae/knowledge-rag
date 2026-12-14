package com.example.knowledgerag;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api")
public class SearchController {
    private final RetrievalService retrieval;

    public SearchController(RetrievalService retrieval) {
        this.retrieval = retrieval;
    }

    public record Question(String question) {}

    @PostMapping("/search")
    public List<Source> search(@RequestBody Question request) {
        return retrieval.search(request.question()).stream()
                .map(Source::from).toList();
    }
}
