package fit.iuh.innovation.service.council.impl;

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
                CouncilDistributionServiceImpl.titleRank("GS.TS. A")
                        > CouncilDistributionServiceImpl.titleRank("PGS.TS. B"));
        assertTrue(
                CouncilDistributionServiceImpl.titleRank("PGS.TS. B")
                        > CouncilDistributionServiceImpl.titleRank("TS. C"));
        assertTrue(
                CouncilDistributionServiceImpl.titleRank("TS. C")
                        > CouncilDistributionServiceImpl.titleRank("ThS. D"));
        assertEquals(0, CouncilDistributionServiceImpl.titleRank("Nguyễn Văn E"));
        assertEquals(0, CouncilDistributionServiceImpl.titleRank(null));
    }
}
