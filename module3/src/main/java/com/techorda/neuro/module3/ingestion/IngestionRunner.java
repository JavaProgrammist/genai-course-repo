package com.techorda.neuro.module3.ingestion;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Indexes the dataset when the application starts, if {@code rag.ingestion.on-startup=true}. */
@Component
@ConditionalOnProperty(prefix = "rag.ingestion", name = "on-startup", havingValue = "true")
public class IngestionRunner implements ApplicationRunner {

    private final IngestionService ingestionService;

    /** @param ingestionService the service that performs the indexing */
    public IngestionRunner(IngestionService ingestionService) {
        this.ingestionService = ingestionService;
    }

    /** Called by Spring Boot once the application context is ready. */
    @Override
    public void run(ApplicationArguments args) {
        ingestionService.ingest();
    }
}
