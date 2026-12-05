package com.techorda.neuro.module4;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/** Entry point of the RAG system: Nimbus Engineering Handbook assistant. */
@SpringBootApplication
@ConfigurationPropertiesScan
public class Module4Application {

    public static void main(String[] args) {
        SpringApplication.run(Module4Application.class, args);
    }
}
