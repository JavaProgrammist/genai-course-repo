package com.techorda.neuro.module4.web;

import com.techorda.neuro.module4.eval.BenchmarkDataException;
import com.techorda.neuro.module4.ingestion.DocumentFormatException;
import com.techorda.neuro.module4.ingestion.IngestionException;
import com.techorda.neuro.module4.llm.ModelApiException;
import com.techorda.neuro.module4.search.UnknownSearchStrategyException;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/** Maps failures to RFC 9457 problem responses with messages that are safe to show (no secrets, no stack traces). */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    /** The LLM or embedding service failed: 502 Bad Gateway, because the fault is in an upstream service. */
    @ExceptionHandler(ModelApiException.class)
    ProblemDetail modelFailure(ModelApiException e) {
        log.error("Model API failure: {}", e.getMessage(), e);
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_GATEWAY, e.getMessage());
    }

    /** Indexing cannot run now (a run is in progress, or the dataset is unusable): 409 Conflict. */
    @ExceptionHandler(IngestionException.class)
    ProblemDetail ingestionFailure(IngestionException e) {
        log.warn("Ingestion refused: {}", e.getMessage());
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
    }

    /** A dataset file is malformed (front matter, YAML, date): 422 Unprocessable Entity with the file name. */
    @ExceptionHandler(DocumentFormatException.class)
    ProblemDetail invalidDocument(DocumentFormatException e) {
        log.warn("Invalid dataset file: {}", e.getMessage());
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_ENTITY, e.getMessage());
    }

    /** The benchmark evidence is not in the index: 409 Conflict (index the dataset first). */
    @ExceptionHandler(BenchmarkDataException.class)
    ProblemDetail benchmarkData(BenchmarkDataException e) {
        log.warn("Benchmark refused: {}", e.getMessage());
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
    }

    /** An unknown search strategy name: 400 Bad Request, the message lists the valid names. */
    @ExceptionHandler(UnknownSearchStrategyException.class)
    ProblemDetail unknownStrategy(UnknownSearchStrategyException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    /** A request parameter such as {@code k} is out of range: 400 Bad Request. */
    @ExceptionHandler(ConstraintViolationException.class)
    ProblemDetail invalidParameter(ConstraintViolationException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
    }
}
