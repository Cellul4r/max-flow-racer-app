package io.github.cellul4r.max_flow_racer.shared.presentation.error;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import tools.jackson.databind.exc.InvalidFormatException;

/** Translates failures at the HTTP boundary without introducing HTTP into inner layers. */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);
    private static final String INVALID_FIELDS = "One or more request fields are invalid.";
    private static final String SERVER_ERROR = "An unexpected server error occurred.";

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException exception, HttpHeaders headers,
            HttpStatusCode status, WebRequest request) {
        var errors = exception.getBindingResult().getAllErrors().stream()
                .map(error -> new FieldViolation(
                        error instanceof FieldError fieldError ? fieldError.getField() : "$",
                        error.getDefaultMessage()))
                .toList();
        return handleExceptionInternal(exception, new ApiErrorResponse(INVALID_FIELDS, errors),
                headers, status, request);
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException exception, HttpHeaders headers,
            HttpStatusCode status, WebRequest request) {
        for (Throwable cause = exception.getCause(); cause != null; cause = cause.getCause()) {
            if (cause instanceof InvalidFormatException invalidFormat
                    && invalidFormat.getTargetType() != null
                    && invalidFormat.getTargetType().isEnum()) {
                String allowedValues = Arrays.stream(invalidFormat.getTargetType().getEnumConstants())
                        .map(value -> ((Enum<?>) value).name())
                        .collect(Collectors.joining(", "));
                var error = new FieldViolation(fieldPath(invalidFormat),
                        "Must be one of: " + allowedValues + ".");
                return handleExceptionInternal(exception,
                        new ApiErrorResponse(INVALID_FIELDS, List.of(error)), headers, status, request);
            }
        }

        var response = new ApiErrorResponse("Provide a JSON request body with valid syntax and field types.");
        return handleExceptionInternal(exception, response, headers, status, request);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Object> handleUnexpectedException(Exception exception, WebRequest request) {
        log.error("Unexpected error while handling an HTTP request", exception);
        return handleExceptionInternal(exception, new ApiErrorResponse(SERVER_ERROR),
                HttpHeaders.EMPTY, HttpStatus.INTERNAL_SERVER_ERROR, request);
    }

    @Override
    protected ResponseEntity<Object> createResponseEntity(
            Object body, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        // Keep Spring's status and headers while giving framework errors the same JSON shape.
        if (body instanceof ProblemDetail problem) {
            body = new ApiErrorResponse(status.is5xxServerError() ? SERVER_ERROR
                    : problem.getDetail() != null ? problem.getDetail() : problem.getTitle());
        }
        return super.createResponseEntity(body, headers, status, request);
    }

    private static String fieldPath(InvalidFormatException exception) {
        var field = new StringBuilder();
        for (var reference : exception.getPath()) {
            if (reference.getPropertyName() != null) {
                if (!field.isEmpty()) {
                    field.append('.');
                }
                field.append(reference.getPropertyName());
            } else if (reference.getIndex() >= 0) {
                field.append('[').append(reference.getIndex()).append(']');
            }
        }
        return field.isEmpty() ? "$" : field.toString();
    }
}
