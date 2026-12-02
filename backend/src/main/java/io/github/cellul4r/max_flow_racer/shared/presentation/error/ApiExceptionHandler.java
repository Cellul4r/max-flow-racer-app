package io.github.cellul4r.max_flow_racer.shared.presentation.error;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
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

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.exc.InvalidFormatException;
import tools.jackson.databind.exc.InvalidTypeIdException;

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
            if (cause instanceof InvalidTypeIdException invalidType) {
                var error = typeViolation(invalidType);
                if (error.isPresent()) {
                    return handleExceptionInternal(exception,
                            new ApiErrorResponse(INVALID_FIELDS, List.of(error.get())), headers, status, request);
                }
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

    /**
     * A missing or unknown discriminator on a polymorphic body, such as a problem
     * selection without {@code type}. The allowed names and the discriminator
     * property come from the base type's own Jackson annotations, so a new
     * subtype is reported without changing this handler. Types without those
     * annotations keep the generic parsing message.
     */
    private static Optional<FieldViolation> typeViolation(InvalidTypeIdException exception) {
        if (exception.getBaseType() == null) {
            return Optional.empty();
        }
        Class<?> baseType = exception.getBaseType().getRawClass();
        JsonTypeInfo typeInfo = baseType.getAnnotation(JsonTypeInfo.class);
        JsonSubTypes subTypes = baseType.getAnnotation(JsonSubTypes.class);
        if (typeInfo == null || subTypes == null) {
            return Optional.empty();
        }
        String names = Arrays.stream(subTypes.value())
                .map(JsonSubTypes.Type::name)
                .filter(name -> !name.isBlank())
                .collect(Collectors.joining(", "));
        if (names.isEmpty()) {
            return Optional.empty();
        }
        String property = typeInfo.property().isBlank() ? typeInfo.use().getDefaultPropertyName()
                : typeInfo.property();
        String path = fieldPath(exception);
        String field = path.equals("$") ? property : path + "." + property;
        return Optional.of(new FieldViolation(field, "Must be one of: " + names + "."));
    }

    private static String fieldPath(JacksonException exception) {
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
