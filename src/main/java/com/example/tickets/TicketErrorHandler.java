package com.example.tickets;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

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

    private ProblemDetail problem(HttpStatus status, String code, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setProperty("code", code);
        return problem;
    }
}
