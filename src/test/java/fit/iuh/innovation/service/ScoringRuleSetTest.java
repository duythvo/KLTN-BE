package fit.iuh.innovation.service;

import fit.iuh.innovation.entity.*;
import fit.iuh.innovation.dto.request.innovation.*;
import fit.iuh.innovation.mapper.ScoringCriteriaMapper;
import fit.iuh.innovation.repository.innovation.InnovationDecisionRepository;
import fit.iuh.innovation.service.innovation.ScoringRuleSetService;
import fit.iuh.innovation.service.innovation.ScoringRuleSetServiceImpl;
import fit.iuh.shared.exception.AppException;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ScoringRuleSetTest {
    final InnovationDecisionRepository repository=mock(InnovationDecisionRepository.class);
    final ObjectMapper json=new ObjectMapper();
    final ScoringRuleSetService service=new ScoringRuleSetServiceImpl(repository,mock(ScoringCriteriaMapper.class),json);
    InnovationDecision library() throws Exception {
        var source=InnovationDecision.builder().libraryTemplate(true).build();
        try(var input=getClass().getResourceAsStream("/scoring/default-142.json")) {
            service.configure(source,json.readValue(input.readAllBytes(),InnovationDecisionRequest.class));
        }
        source.setId("library");
        when(repository.findById("library")).thenReturn(Optional.of(source));
        when(repository.findFirstByLibraryTemplateTrueAndDefaultRuleTrueAndArchivedFalse()).thenReturn(Optional.of(source));
        return source;
    }
    @Test void canonicalRuleIsCopiedDeeplyAndLaterLibraryChangesCannotAlterRound() throws Exception {
        var source=library();var snapshot=service.forRound(null);
        assertEquals(80,snapshot.getPassingScore());assertEquals("library",snapshot.getSourceDecisionId());
        assertEquals(List.of(30,30,40),ScoringRuleSetServiceImpl.ordered(snapshot).stream().map(ScoringCriteria::getMaxScore).toList());
        assertTrue(snapshot.getScoringCriteria().stream().allMatch(c->"LEVEL".equals(c.getScoringMode())&&!c.getSubCriteria().isEmpty()));
        assertNotSame(source.getScoringCriteria().iterator().next(),snapshot.getScoringCriteria().iterator().next());
        source.setPassingScore(95);source.getScoringCriteria().clear();
        assertEquals(80,snapshot.getPassingScore());assertEquals(3,snapshot.getScoringCriteria().size());
    }
    @Test void usedAndArchivedLibrariesAreFrozenAndDefaultCannotBeArchived() throws Exception {
        var source=library();when(repository.existsBySourceDecisionId("library")).thenReturn(true);
        var request=new InnovationDecisionRequest(null,null,null,"Changed",null,null,90,null);
        assertThrows(AppException.class,()->service.update("library",request));
        source.setDefaultRule(true);assertThrows(AppException.class,()->service.archive("library"));
        source.setArchived(true);assertThrows(AppException.class,()->service.makeDefault("library"));
    }
    @Test void thresholdAndForeignSourceAreValidatedBeforeCopying() throws Exception {
        library();
        assertThrows(AppException.class,()->service.forRound(new InnovationDecisionRequest(null,null,null,null,null,null,101,"library")));
        assertThrows(AppException.class,()->service.forRound(new InnovationDecisionRequest(null,null,null,null,null,null,80,"foreign")));
        var snapshot=service.forRound(new InnovationDecisionRequest(null,null,null,null,null,null,95,"library"));
        assertEquals(95,snapshot.getPassingScore());assertEquals(3,snapshot.getScoringCriteria().size());
    }
    @Test void roundCopyCarriesTheDecisionPdfAndReselectingASourceReplacesIt() throws Exception {
        var source=library();source.setDecisionFilePath("decisions/a/142.pdf");source.setDecisionFileName("142.pdf");
        var snapshot=service.forRound(null);
        assertEquals("decisions/a/142.pdf",snapshot.getDecisionFilePath());assertEquals("142.pdf",snapshot.getDecisionFileName());
        snapshot.setId("round-decision");snapshot.setDecisionFilePath("decisions/b/own.pdf");snapshot.setDecisionFileName("own.pdf");
        service.configure(snapshot,new InnovationDecisionRequest(null,null,null,null,null,null,80,"library"));
        assertEquals("own.pdf",snapshot.getDecisionFileName(),"same source keeps the round's own upload");
    }
}
