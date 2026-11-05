package fit.iuh.evaluation.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import fit.iuh.evaluation.engine.dto.RuleSetConfigSnapshot;
import fit.iuh.evaluation.entity.RuleSet;
import fit.iuh.evaluation.repository.RuleSetRepository;
import fit.iuh.evaluation.service.RuleSetService;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class RuleSetServiceImpl implements RuleSetService {

    RuleSetRepository ruleSetRepository;
    ObjectMapper objectMapper = new ObjectMapper();

    @Override
    @Transactional(readOnly = true)
    public RuleSetConfigSnapshot getActiveRuleSetSnapshot(String periodId) {
        return ruleSetRepository.findByPeriodIdAndIsActiveTrue(periodId)
                .map(RuleSet::getParametersJson)
                .map(this::parseJsonToSnapshot)
                .orElseGet(RuleSetConfigSnapshot::defaultCv882);
    }

    private RuleSetConfigSnapshot parseJsonToSnapshot(String json) {
        if (json == null || json.trim().isEmpty()) {
            return RuleSetConfigSnapshot.defaultCv882();
        }
        try {
            RuleSetConfigSnapshot snapshot = objectMapper.readValue(json, RuleSetConfigSnapshot.class);
            // Cạm bẫy: Nếu JSON chỉ chứa các trường rác/cũ và không parse được giá trị hợp lệ nào
            // (ví dụ minMonthsANormal = 0 và unitCeilingPercentage = 0), fallback về chuẩn CV 882
            if (snapshot.minMonthsANormal() == 0 && snapshot.unitCeilingPercentage() == 0) {
                log.warn("[RuleSetService] parameters_json không khớp schema snapshot chuẩn. Áp dụng defaultCv882()");
                return RuleSetConfigSnapshot.defaultCv882();
            }
            return snapshot;
        } catch (Exception e) {
            log.warn("Lỗi khi parse parameters_json của RuleSet, fallback sang RuleSetConfigSnapshot.defaultCv882()", e);
            return RuleSetConfigSnapshot.defaultCv882();
        }
    }
}
