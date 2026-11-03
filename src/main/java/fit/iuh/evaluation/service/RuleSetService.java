package fit.iuh.evaluation.service;

import fit.iuh.evaluation.engine.dto.RuleSetConfigSnapshot;

public interface RuleSetService {
    RuleSetConfigSnapshot getActiveRuleSetSnapshot(String periodId);
}

