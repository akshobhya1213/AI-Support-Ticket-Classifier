package com.example.tickets;

import org.springframework.ai.retry.NonTransientAiException;
import org.springframework.ai.retry.TransientAiException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.server.ResponseStatusException;

@RestControllerAdvice(assignableTypes = TicketController.class)
class TicketErrorHandler {
    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail invalidComplaint(MethodArgumentNotValidException exception) {
        boolean tooLong = exception.getBindingResult().getFieldErrors("complaint").stream()
            .anyMatch(error -> "Size".equals(error.getCode()));
        if (tooLong) {
            return problem(HttpStatus.BAD_REQUEST, "COMPLAINT_TOO_LONG",
                "Shorten the complaint to 4,000 characters or fewer.");
        }
        return problem(HttpStatus.BAD_REQUEST, "COMPLAINT_REQUIRED",
            "Enter a nonblank complaint.");
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ProblemDetail unreadableBody() {
        return problem(HttpStatus.BAD_REQUEST, "INVALID_REQUEST_BODY",
            "Send a JSON object with a complaint field containing text.");
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    ResponseEntity<ProblemDetail> unsupportedContentType(HttpMediaTypeNotSupportedException exception) {
        var body = problem(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "UNSUPPORTED_MEDIA_TYPE",
            "Set the Content-Type header to application/json.");
        return ResponseEntity.status(HttpStatus.UNSUPPORTED_MEDIA_TYPE)
            .headers(exception.getHeaders())
            .body(body);
    }

    @ExceptionHandler(ResponseStatusException.class)
    ProblemDetail classificationFailure(ResponseStatusException exception) {
        if (!HttpStatus.BAD_GATEWAY.equals(exception.getStatusCode())) {
            return exception.getBody();
        }

        Throwable cause = exception.getCause();
        if (cause instanceof ResourceAccessException || cause instanceof TransientAiException) {
            return problem(HttpStatus.BAD_GATEWAY, "OLLAMA_UNAVAILABLE",
                "The classifier could not reach Ollama or the service failed. Try again later.");
        }
        if (cause instanceof NonTransientAiException) {
            return problem(HttpStatus.BAD_GATEWAY, "OLLAMA_REQUEST_REJECTED",
                "Ollama rejected the request. Check the configured model and server URL.");
        }
        return problem(HttpStatus.BAD_GATEWAY, "CLASSIFICATION_FAILED",
            "The classifier could not produce a valid category and summary.");
    }

    private ProblemDetail problem(HttpStatus status, String code, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setProperty("code", code);
        return problem;
    }
}
