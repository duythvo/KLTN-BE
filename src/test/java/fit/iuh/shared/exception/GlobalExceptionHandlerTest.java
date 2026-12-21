package fit.iuh.shared.exception;

import static org.junit.jupiter.api.Assertions.*;

import fit.iuh.shared.dto.response.ApiResponse;
import org.junit.jupiter.api.Test;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void optimisticLocking_mapsToConcurrentModification409() {
        ResponseEntity<ApiResponse<?>> response =
                handler.handleOptimisticLocking(
                        new OptimisticLockingFailureException(
                                "Council c1 was concurrently updated"));

        assertNotNull(response.getBody());
        assertEquals(ErrorCode.CONCURRENT_MODIFICATION.getCode(), response.getBody().getCode());
        assertEquals(
                ErrorCode.CONCURRENT_MODIFICATION.getMessage(), response.getBody().getMessage());
        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
    }
}
