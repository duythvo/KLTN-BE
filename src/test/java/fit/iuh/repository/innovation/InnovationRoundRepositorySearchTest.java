package fit.iuh.repository.innovation;

import fit.iuh.dto.response.InnovationRoundResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * P4: chạy thật JPQL projection searchInnovationRounds trên DB
 * (context boot chỉ validate cú pháp; test này execute SQL thật —
 * bắt lỗi CAST/enum literal/GROUP BY lúc runtime).
 */
@SpringBootTest
class InnovationRoundRepositorySearchTest {

    @Autowired
    private InnovationRoundRepository innovationRoundRepository;

    private final PageRequest page = PageRequest.of(0, 10);

    @Test
    void search_withoutFilters_executes() {
        Page<InnovationRoundResponse> result =
                assertDoesNotThrow(() -> innovationRoundRepository.searchInnovationRounds(null, null, null, null, page));
        assertNotNull(result);
        assertNotNull(result.getContent());
    }

    @Test
    void search_withKeywordAndFilters_executes() {
        Page<InnovationRoundResponse> result = assertDoesNotThrow(
                () -> innovationRoundRepository.searchInnovationRounds("đợt", "OPEN", "2025", true, page));
        assertNotNull(result);
    }

    @Test
    void search_emptyStringsAndInactive_executes() {
        assertDoesNotThrow(
                () -> innovationRoundRepository.searchInnovationRounds("", "", "", false, page).getContent());
    }
}
