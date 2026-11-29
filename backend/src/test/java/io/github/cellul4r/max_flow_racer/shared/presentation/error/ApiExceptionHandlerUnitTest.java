package io.github.cellul4r.max_flow_racer.shared.presentation.error;

import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mock.http.MockHttpInputMessage;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.context.request.ServletWebRequest;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

import tools.jackson.core.JacksonException.Reference;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.exc.InvalidFormatException;
import tools.jackson.databind.exc.InvalidTypeIdException;
import tools.jackson.databind.type.TypeFactory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class ApiExceptionHandlerUnitTest {
    private final ApiExceptionHandler handler = new ApiExceptionHandler();
    private final ServletWebRequest request = new ServletWebRequest(
            new MockHttpServletRequest(), new MockHttpServletResponse());

    @Test
    void mapsFieldAndObjectValidationErrorsWithoutLosingTheirMessages() throws NoSuchMethodException {
        var binding = new BeanPropertyBindingResult(new Object(), "request");
        binding.addError(new FieldError("request", "title", "Title is required."));
        binding.addError(new ObjectError("request", "Settings are incompatible."));
        var parameter = new MethodParameter(ValidationEndpoint.class.getDeclaredMethod("submit", Object.class), 0);
        var exception = new MethodArgumentNotValidException(parameter, binding);
        var headers = responseHeaders();

        ResponseEntity<Object> response = handler.handleMethodArgumentNotValid(
                exception, headers, HttpStatus.BAD_REQUEST, request);

        assertNotNull(response);
        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals(headers, response.getHeaders());
        assertEquals(new ApiErrorResponse("One or more request fields are invalid.", List.of(
                new FieldViolation("title", "Title is required."),
                new FieldViolation("$", "Settings are incompatible."))), response.getBody());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(classes = {String.class, Integer.class})
    void usesTheGenericParsingErrorWhenInvalidFormatHasNoEnumTarget(Class<?> targetType) {
        var invalidFormat = new InvalidFormatException(null, "Private conversion details", "invalid", targetType);
        var exception = unreadable(new IllegalArgumentException("Conversion failed", invalidFormat));
        var headers = responseHeaders();

        ResponseEntity<Object> response = handler.handleHttpMessageNotReadable(
                exception, headers, HttpStatus.BAD_REQUEST, request);

        assertNotNull(response);
        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals(headers, response.getHeaders());
        assertEquals(new ApiErrorResponse("Provide a JSON request body with valid syntax and field types."),
                response.getBody());
    }

    @ParameterizedTest
    @MethodSource("problemDetails")
    void mapsProblemDetailsToPublicMessagesWhilePreservingStatusAndHeaders(
            HttpStatus status, String detail, String expectedMessage) {
        var problem = ProblemDetail.forStatus(status);
        problem.setTitle("Problem summary");
        problem.setDetail(detail);
        var headers = responseHeaders();

        ResponseEntity<Object> response = handler.createResponseEntity(problem, headers, status, request);

        assertEquals(status, response.getStatusCode());
        assertEquals(headers, response.getHeaders());
        assertEquals(new ApiErrorResponse(expectedMessage), response.getBody());
    }

    private static Stream<Arguments> problemDetails() {
        return Stream.of(
                Arguments.of(HttpStatus.BAD_REQUEST, "Correct the request.", "Correct the request."),
                Arguments.of(HttpStatus.BAD_REQUEST, null, "Problem summary"),
                Arguments.of(HttpStatus.INTERNAL_SERVER_ERROR, "Private server details",
                        "An unexpected server error occurred."),
                Arguments.of(HttpStatus.SERVICE_UNAVAILABLE, null, "An unexpected server error occurred."));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void skipsPathReferencesWithoutAPropertyNameOrValidIndex(boolean includeNamedField) {
        var invalidFormat = new InvalidFormatException(null, "Invalid enum", "XML", Format.class);
        if (includeNamedField) {
            invalidFormat.prependPath(new Object(), "format");
        }
        invalidFormat.prependPath(new Reference(new Object()));

        ResponseEntity<Object> response = handler.handleHttpMessageNotReadable(
                unreadable(invalidFormat), HttpHeaders.EMPTY, HttpStatus.BAD_REQUEST, request);

        assertNotNull(response);
        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals(new ApiErrorResponse("One or more request fields are invalid.", List.of(
                new FieldViolation(includeNamedField ? "format" : "$", "Must be one of: JSON, TEXT."))),
                response.getBody());
    }

    /** A missing (null) or unknown discriminator names the property at its path and the allowed subtypes. */
    @ParameterizedTest
    @NullSource
    @ValueSource(strings = "TRIANGLE")
    void reportsAnInvalidDiscriminatorAtItsPathWithTheAnnotatedSubtypeNames(String typeId) {
        var invalidType = new InvalidTypeIdException(null, "Private type details", type(Shape.class), typeId);
        invalidType.prependPath(new Object(), 1);
        invalidType.prependPath(new Object(), "shapes");

        ResponseEntity<Object> response = handler.handleHttpMessageNotReadable(
                unreadable(invalidType), HttpHeaders.EMPTY, HttpStatus.BAD_REQUEST, request);

        assertNotNull(response);
        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals(new ApiErrorResponse("One or more request fields are invalid.", List.of(
                new FieldViolation("shapes[1].kind", "Must be one of: CIRCLE, SQUARE."))), response.getBody());
    }

    @Test
    void reportsAnInvalidRootDiscriminatorWithJacksonsDefaultPropertyName() {
        var invalidType = new InvalidTypeIdException(null, "Private type details", type(Animal.class), null);

        ResponseEntity<Object> response = handler.handleHttpMessageNotReadable(
                unreadable(invalidType), HttpHeaders.EMPTY, HttpStatus.BAD_REQUEST, request);

        assertNotNull(response);
        assertEquals(new ApiErrorResponse("One or more request fields are invalid.", List.of(
                new FieldViolation("@type", "Must be one of: CAT."))), response.getBody());
    }

    /** Without both Jackson annotations there are no names to offer, so the generic message is kept. */
    @ParameterizedTest
    @MethodSource("typesWithoutDeclaredSubtypes")
    void usesTheGenericParsingErrorWhenTheBaseTypeDeclaresNoSubtypeNames(JavaType baseType) {
        var invalidType = new InvalidTypeIdException(null, "Private type details", baseType, "X");

        ResponseEntity<Object> response = handler.handleHttpMessageNotReadable(
                unreadable(invalidType), HttpHeaders.EMPTY, HttpStatus.BAD_REQUEST, request);

        assertNotNull(response);
        assertEquals(new ApiErrorResponse("Provide a JSON request body with valid syntax and field types."),
                response.getBody());
    }

    private static Stream<JavaType> typesWithoutDeclaredSubtypes() {
        return Stream.of(null, type(String.class), type(Unnamed.class));
    }

    private static JavaType type(Class<?> type) {
        return TypeFactory.createDefaultInstance().constructType(type);
    }

    private HttpMessageNotReadableException unreadable(Throwable cause) {
        return new HttpMessageNotReadableException("Unreadable request", cause, new MockHttpInputMessage(new byte[0]));
    }

    private HttpHeaders responseHeaders() {
        var headers = new HttpHeaders();
        headers.add("X-Request-ID", "request-42");
        return headers;
    }

    enum Format {
        JSON, TEXT
    }

    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "kind")
    @JsonSubTypes({@JsonSubTypes.Type(value = Circle.class, name = "CIRCLE"),
            @JsonSubTypes.Type(value = Square.class, name = "SQUARE")})
    sealed interface Shape permits Circle, Square {
    }

    record Circle() implements Shape {
    }

    record Square() implements Shape {
    }

    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME)
    @JsonSubTypes(@JsonSubTypes.Type(value = Cat.class, name = "CAT"))
    interface Animal {
    }

    record Cat() implements Animal {
    }

    /** Subtypes named elsewhere (for example with @JsonTypeName), so the base type lists no names. */
    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME)
    @JsonSubTypes(@JsonSubTypes.Type(Cat.class))
    interface Unnamed {
    }

    private static class ValidationEndpoint {
        public void submit(Object request) {
        }
    }
}
