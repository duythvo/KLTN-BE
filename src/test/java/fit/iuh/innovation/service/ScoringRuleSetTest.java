package fit.iuh.innovation.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import fit.iuh.innovation.dto.request.innovation.*;
import fit.iuh.innovation.entity.*;
import fit.iuh.innovation.mapper.ScoringCriteriaMapper;
import fit.iuh.innovation.repository.innovation.InnovationDecisionRepository;
import fit.iuh.innovation.service.innovation.ScoringRuleSetService;
import fit.iuh.innovation.service.innovation.impl.ScoringRuleSetServiceImpl;
import fit.iuh.shared.exception.AppException;
import java.util.*;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class ScoringRuleSetTest {
    final InnovationDecisionRepository repository = mock(InnovationDecisionRepository.class);
    final ObjectMapper json = new ObjectMapper();
    final ScoringRuleSetService service =
            new ScoringRuleSetServiceImpl(repository, mock(ScoringCriteriaMapper.class), json);

    InnovationDecision library() throws Exception {
        var source = InnovationDecision.builder().libraryTemplate(true).build();
        try (var input = getClass().getResourceAsStream("/scoring/default-142.json")) {
            service.configure(
                    source, json.readValue(input.readAllBytes(), InnovationDecisionRequest.class));
        }
        source.setId("library");
        when(repository.findById("library")).thenReturn(Optional.of(source));
        when(repository.findFirstByLibraryTemplateTrueAndDefaultRuleTrueAndArchivedFalse())
                .thenReturn(Optional.of(source));
        return source;
    }

    InnovationDecision rule(
            String id, String title, String number, boolean isDefault, boolean archived) {
        var d =
                InnovationDecision.builder()
                        .libraryTemplate(true)
                        .title(title)
                        .decisionNumber(number)
                        .passingScore(80)
                        .build();
        d.setId(id);
        d.setDefaultRule(isDefault);
        d.setArchived(archived);
        return d;
    }

    @Test
    void searchFiltersByStatusAndAccentInsensitiveKeyword() {
        when(repository.findByLibraryTemplateTrueOrderByCreatedAtDesc())
                .thenReturn(
                        List.of(
                                rule("a", "Quy định sáng kiến 2024", "142/QĐ-ĐHCN", true, false),
                                rule("b", "Thang điểm thử nghiệm", "15/QĐ", false, false),
                                rule("c", "Quy định cũ", "9/QĐ", false, true)));
        assertEquals(
                List.of("c"),
                service.search(null, "ARCHIVED", 0, 5).getContent().stream()
                        .map(ScoringRuleSetService.RuleSet::id)
                        .toList());
        assertEquals(
                List.of("a"),
                service.search(null, "DEFAULT", 0, 5).getContent().stream()
                        .map(ScoringRuleSetService.RuleSet::id)
                        .toList());
        assertEquals(
                List.of("a", "b"),
                service.search(null, "ACTIVE", 0, 5).getContent().stream()
                        .map(ScoringRuleSetService.RuleSet::id)
                        .toList());
        assertEquals(
                List.of("a", "c"),
                service.search("quy dinh", null, 0, 5).getContent().stream()
                        .map(ScoringRuleSetService.RuleSet::id)
                        .toList());
        assertEquals(
                List.of("a"),
                service.search("142/qđ", null, 0, 5).getContent().stream()
                        .map(ScoringRuleSetService.RuleSet::id)
                        .toList());
        var page = service.search(null, "ALL", 0, 2);
        assertEquals(3, page.getTotalElements());
        assertEquals(2, page.getTotalPages());
        assertEquals(2, page.getContent().size());
        assertEquals(1, service.search(null, null, 1, 2).getContent().size());
    }

    @Test
    void canonicalRuleIsCopiedDeeplyAndLaterLibraryChangesCannotAlterRound() throws Exception {
        var source = library();
        var snapshot = service.forRound(null);
        assertEquals(80, snapshot.getPassingScore());
        assertEquals("library", snapshot.getSourceDecisionId());
        assertEquals(
                List.of(30, 30, 40),
                ScoringRuleSetServiceImpl.ordered(snapshot).stream()
                        .map(ScoringCriteria::getMaxScore)
                        .toList());
        assertTrue(
                snapshot.getScoringCriteria().stream()
                        .allMatch(
                                c ->
                                        "LEVEL".equals(c.getScoringMode())
                                                && !c.getSubCriteria().isEmpty()));
        assertNotSame(
                source.getScoringCriteria().iterator().next(),
                snapshot.getScoringCriteria().iterator().next());
        source.setPassingScore(95);
        source.getScoringCriteria().clear();
        assertEquals(80, snapshot.getPassingScore());
        assertEquals(3, snapshot.getScoringCriteria().size());
    }

    @Test
    void usedAndArchivedLibrariesAreFrozenAndDefaultCannotBeArchived() throws Exception {
        var source = library();
        when(repository.existsBySourceDecisionId("library")).thenReturn(true);
        var request =
                new InnovationDecisionRequest(null, null, null, "Changed", null, null, 90, null);
        assertThrows(AppException.class, () -> service.update("library", request));
        source.setDefaultRule(true);
        assertThrows(AppException.class, () -> service.archive("library"));
        source.setArchived(true);
        assertThrows(AppException.class, () -> service.makeDefault("library"));
    }

    @Test
    void thresholdAndForeignSourceAreValidatedBeforeCopying() throws Exception {
        library();
        assertThrows(
                AppException.class,
                () ->
                        service.forRound(
                                new InnovationDecisionRequest(
                                        null, null, null, null, null, null, 101, "library")));
        assertThrows(
                AppException.class,
                () ->
                        service.forRound(
                                new InnovationDecisionRequest(
                                        null, null, null, null, null, null, 80, "foreign")));
        var snapshot =
                service.forRound(
                        new InnovationDecisionRequest(
                                null, null, null, null, null, null, 95, "library"));
        assertEquals(95, snapshot.getPassingScore());
        assertEquals(3, snapshot.getScoringCriteria().size());
    }

    @Test
    void roundCopyCarriesTheDecisionPdfAndReselectingASourceReplacesIt() throws Exception {
        var source = library();
        source.setDecisionFilePath("decisions/a/142.pdf");
        source.setDecisionFileName("142.pdf");
        var snapshot = service.forRound(null);
        assertEquals("decisions/a/142.pdf", snapshot.getDecisionFilePath());
        assertEquals("142.pdf", snapshot.getDecisionFileName());
        snapshot.setId("round-decision");
        snapshot.setDecisionFilePath("decisions/b/own.pdf");
        snapshot.setDecisionFileName("own.pdf");
        service.configure(
                snapshot,
                new InnovationDecisionRequest(null, null, null, null, null, null, 80, "library"));
        assertEquals(
                "own.pdf",
                snapshot.getDecisionFileName(),
                "same source keeps the round's own upload");
    }
}
