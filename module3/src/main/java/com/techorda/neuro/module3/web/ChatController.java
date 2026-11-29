package com.techorda.neuro.module3.web;

import com.techorda.neuro.module3.rag.RagAnswer;
import com.techorda.neuro.module3.rag.RagService;
import com.techorda.neuro.module3.store.KnowledgeBaseRepository;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Question answering API used by the web UI. */
@RestController
@RequestMapping("/api")
public class ChatController {

    private final RagService ragService;
    private final KnowledgeBaseRepository repository;

    /** @param repository used to list the categories for the filter */
    public ChatController(RagService ragService, KnowledgeBaseRepository repository) {
        this.ragService = ragService;
        this.repository = repository;
    }

    /** {@code POST /api/chat}: answers the question with the RAG pipeline; optionally adds a no-context answer. */
    @PostMapping("/chat")
    public RagAnswer chat(@Valid @RequestBody ChatRequest request) {
        return ragService.ask(request.question().strip(), request.category(), request.compare());
    }

    /** {@code GET /api/categories}: document categories, for the UI filter. */
    @GetMapping("/categories")
    public List<String> categories() {
        return repository.findCategories();
    }
}
