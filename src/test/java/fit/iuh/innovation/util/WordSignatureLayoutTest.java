package fit.iuh.innovation.util;

import fit.iuh.innovation.entity.TemplateField;
import fit.iuh.innovation.entity.enums.TemplateFieldDataType;
import org.apache.poi.xwpf.usermodel.*;
import org.junit.jupiter.api.Test;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class WordSignatureLayoutTest {
    @Test
    void generateWordLayoutSamplesWithGrowingContent() throws Exception {
        Path source = Path.of("D:/Doc/Mẫu biểu/Mau_02. Báo cáo mô tả sáng kiến.docx");
        org.junit.jupiter.api.Assumptions.assumeTrue(Files.exists(source));
        Path output = Path.of("target/signature-layout");
        Files.createDirectories(output);
        String sampleImage = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==";
        Path downloaded = Path.of("C:/Users/Asus zenbook/Downloads/output (29).docx");
        if (Files.exists(downloaded)) {
            try (var archive = new java.util.zip.ZipFile(downloaded.toFile())) {
                var picture = archive.getEntry("word/media/image1.png");
                if (picture != null) {
                    try (var stream = archive.getInputStream(picture)) {
                        sampleImage = "data:image/png;base64," + Base64.getEncoder().encodeToString(stream.readAllBytes());
                    }
                }
            }
            try (var input = Files.newInputStream(downloaded); var doc = new XWPFDocument(input);
                    var stream = Files.newOutputStream(output.resolve("numbering.docx"))) {
                DocxGenerator.cleanDocumentParagraphWhitespace(doc);
                doc.write(stream);
            }
        }
        for (boolean expanded : List.of(false, true)) {
            try (var input = Files.newInputStream(source); var doc = new XWPFDocument(input)) {
                if (expanded) {
                    doc.getParagraphs().get(10).createRun().setText("Nội dung bổ sung kiểm tra bố cục. ".repeat(200));
                }
                var fields = new ArrayList<TemplateField>();
                var data = new HashMap<String, Object>();
                for (int cell = 0; cell < 2; cell++) {
                    String key = "signature_" + cell;
                    fields.add(TemplateField.builder().fieldKey(key).label(key).dataType(TemplateFieldDataType.IMAGE)
                        .paragraphIndex(0).runIndex(0).tableIndex(-1)
                        .tableColumns("{\"width\":194,\"height\":124,\"wrapMode\":\"front\",\"relativeTo\":\"paragraph\",\"anchorTableIndex\":1,\"anchorRowIndex\":1,\"anchorCellIndex\":" + cell
                            + ",\"anchorCellParagraphIndex\":0,\"paraOffsetYPt\":12,\"xPt\":" + (100 + cell * 235) + "}").build());
                    data.put(key, Map.of("fileKey", sampleImage));
                }
                DocxGenerator.applyFieldsToDoc(doc, fields, data, null);
                for (var cell : doc.getTables().get(1).getRow(1).getTableCells()) {
                    var drawing = cell.getParagraphs().get(0).getRuns().get(0).getCTR().getDrawingArray(0);
                    assertTrue(drawing.sizeOfInlineArray() > 0 || drawing.sizeOfAnchorArray() > 0);
                    if (drawing.sizeOfInlineArray() > 0) {
                        var inline = drawing.getInlineArray(0);
                        assertEquals(194L * 9525, inline.getExtent().getCx());
                        assertEquals(124L * 9525, inline.getExtent().getCy());
                    }
                }
                try (var stream = Files.newOutputStream(output.resolve(expanded ? "expanded.docx" : "baseline.docx"))) { doc.write(stream); }
            }
        }
    }
}
