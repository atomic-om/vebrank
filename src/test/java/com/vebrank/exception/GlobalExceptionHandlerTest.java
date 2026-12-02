package com.vebrank.exception;

import com.vebrank.dto.error.ErrorResponse;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Path;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    @SuppressWarnings("unchecked")
    void handleConstraintViolation_returnsBadRequestWithFieldErrors() {
        ConstraintViolation<Object> violation = mock(ConstraintViolation.class);
        Path path = mock(Path.class);
        when(path.toString()).thenReturn("getHistory.days");
        when(violation.getPropertyPath()).thenReturn(path);
        when(violation.getMessage()).thenReturn("must be greater than or equal to 7");

        ConstraintViolationException ex = new ConstraintViolationException(Set.of(violation));
        ResponseEntity<ErrorResponse> response = handler.handleConstraintViolation(ex);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(400, response.getBody().status());
        assertEquals("Validation Failed", response.getBody().error());
        assertEquals("must be greater than or equal to 7", response.getBody().validationErrors().get("days"));
    }

    @Test
    void handleTypeMismatchAndUnreadableBody_returnBadRequest() {
        ResponseEntity<ErrorResponse> unreadable = handler.handleHttpMessageNotReadable();
        assertEquals(HttpStatus.BAD_REQUEST, unreadable.getStatusCode());
        assertNotNull(unreadable.getBody());
        assertEquals(400, unreadable.getBody().status());

        MethodArgumentTypeMismatchException mismatchEx = new MethodArgumentTypeMismatchException(
                "abc", Integer.class, "minPos", mock(MethodParameter.class), new NumberFormatException()
        );
        ResponseEntity<ErrorResponse> mismatch = handler.handleMethodArgumentTypeMismatch(mismatchEx);
        assertEquals(HttpStatus.BAD_REQUEST, mismatch.getStatusCode());
        assertNotNull(mismatch.getBody());
        assertTrue(mismatch.getBody().message().contains("minPos"));
    }
}
