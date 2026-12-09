package com.example.knowledgerag;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class ModelController {
    private final ChatClient chat;

    public ModelController(ChatClient.Builder builder) {
        this.chat = builder.build();
    }

    @GetMapping("/model-test")
    public String test() {
        return chat.prompt().user("RAG를 한 문장으로 설명해줘.").call().content();
    }
}
