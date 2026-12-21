package fit.iuh.innovation.service.council;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Chủ tịch / Thư ký đề xuất ưu tiên học hàm – học vị cao (live test 2026-12-14: ThS. tác giả bị đặt
 * làm Chủ tịch).
 */
class CouncilChairOrderTest {
    @Test
    void higherTitleRanksFirst() {
        assertTrue(
                CouncilDistributionService.titleRank("GS.TS. A")
                        > CouncilDistributionService.titleRank("PGS.TS. B"));
        assertTrue(
                CouncilDistributionService.titleRank("PGS.TS. B")
                        > CouncilDistributionService.titleRank("TS. C"));
        assertTrue(
                CouncilDistributionService.titleRank("TS. C")
                        > CouncilDistributionService.titleRank("ThS. D"));
        assertEquals(0, CouncilDistributionService.titleRank("Nguyễn Văn E"));
        assertEquals(0, CouncilDistributionService.titleRank(null));
    }
}
