package fit.iuh.innovation.service.form.marker;

import fit.iuh.shared.configuration.StorageProperties;
import fit.iuh.shared.exception.MarkerTemplateValidationException;
import fit.iuh.innovation.repository.form.*;
import fit.iuh.innovation.service.form.impl.TemplateFieldServiceImpl;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MarkerEngineBoundaryTest {
    @Test void legacyEditorAndGeneratorCannotTouchMarkerVersion() throws Exception {
        var fixture = new MarkerTemplateServiceTest(); fixture.setup();
        try {
            fixture.service.create(fixture.metadata(), fixture.file("source", "original"), fixture.file("compiled", "compiled"));
            var original = Map.copyOf(fixture.objects);
            var legacy = new TemplateFieldServiceImpl(fixture.templates, mock(FormFieldRepository.class), fixture.versions,
                    mock(TemplateFieldRepository.class), mock(GeneratedDocumentRepository.class), mock(FormDataRepository.class), fixture.storage,
                    new StorageProperties(), MarkerTemplateValidatorTest.JSON);
            assertThrows(MarkerTemplateValidationException.class, () -> legacy.renderPreviewHtml("template-1"));
            assertThrows(MarkerTemplateValidationException.class, () -> legacy.saveWordContent("template-1", "<p>Overwrite</p>"));
            assertThrows(MarkerTemplateValidationException.class, () -> legacy.clearAllFields("template-1"));
            assertThrows(MarkerTemplateValidationException.class, () -> legacy.generateDocumentV2("template-1", Map.of()));
            assertEquals(original.keySet(), fixture.objects.keySet());
            for (var key : original.keySet()) assertArrayEquals(original.get(key), fixture.objects.get(key));
        } finally { fixture.cleanup(); }
    }
}
