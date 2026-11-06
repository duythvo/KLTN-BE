package fit.iuh.innovation.service.form.marker;

import fit.iuh.innovation.dto.request.form.MarkerFieldSchema;
import fit.iuh.shared.service.storage.FileStorageService;
import org.apache.poi.xwpf.usermodel.*;
import org.junit.jupiter.api.Test;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DocxAdministrativeFormattingTest {
    final FileStorageService storage=mock(FileStorageService.class);
    final DocxFillService fill=new DocxFillService(new MarkerTemplateValidator(),new MarkerValueValidator(),storage);
    MarkerFieldSchema styled(String name,String type){return new MarkerFieldSchema(name,name,type,null,null,null,null,null,null,null,1.0,new MarkerFieldSchema.TextStyle(13,1.15));}
    @Test void normalizesValueRunWithoutChangingLabelOrSuffixAndJustifiesLongText()throws Exception{
        byte[] compiled;try(var source=new XWPFDocument();var out=new ByteArrayOutputStream()){
            var p=source.createParagraph();p.setAlignment(ParagraphAlignment.LEFT);
            var first=p.createRun();first.setFontFamily("Arial");first.setFontSize(10);first.setBold(true);first.setText("Prefix {{va");
            var suffix=p.createRun();suffix.setFontFamily("Courier New");suffix.setFontSize(9);suffix.setItalic(true);suffix.setText("lue}} tail");source.write(out);compiled=out.toByteArray();
        }
        String value="Nội dung nghiên cứu dài ".repeat(12)+"\nDòng tiếp theo";
        byte[] bytes=fill.fill(compiled,List.of(styled("value","textarea")),Map.of("value",value),false);
        try(var output=new XWPFDocument(new ByteArrayInputStream(bytes))){
            var p=output.getParagraphs().getFirst();assertEquals("Prefix "+value+" tail",p.getText());
            var label=p.getRuns().getFirst();assertEquals("Arial",label.getFontFamily());assertEquals(10,label.getFontSizeAsDouble());assertTrue(label.isBold());
            var inserted=p.getRuns().stream().filter(r->r.text().contains("Nội dung")).findFirst().orElseThrow();assertEquals("Times New Roman",inserted.getFontFamily());assertEquals(13,inserted.getFontSizeAsDouble());
            var tail=p.getRuns().stream().filter(r->r.text().contains(" tail")).findFirst().orElseThrow();assertEquals("Courier New",tail.getFontFamily());assertEquals(9,tail.getFontSizeAsDouble());assertTrue(tail.isItalic());
            assertEquals(ParagraphAlignment.BOTH,p.getAlignment());assertEquals("276",p.getCTP().getPPr().getSpacing().getLine().toString());
            assertTrue(output.getDocument().validate(),"Generated paragraph/run properties must conform to OpenXML");
        }
        Files.createDirectories(Path.of("target/marker-fill"));Files.write(Path.of("target/marker-fill/administrative-text.docx"),bytes);
    }
    @Test void preservesLegacyFormattingWhenPolicyIsAbsent()throws Exception{
        byte[] compiled;try(var source=new XWPFDocument();var out=new ByteArrayOutputStream()){
            var p=source.createParagraph();p.setAlignment(ParagraphAlignment.CENTER);var r=p.createRun();r.setFontFamily("Arial");r.setFontSize(11);r.setText("{{value}}");source.write(out);compiled=out.toByteArray();
        }
        try(var output=new XWPFDocument(new ByteArrayInputStream(fill.fill(compiled,List.of(MarkerTemplateValidatorTest.field("value","text")),Map.of("value","unchanged"),false)))){
            var p=output.getParagraphs().getFirst();assertEquals(ParagraphAlignment.CENTER,p.getAlignment());assertEquals("Arial",p.getRuns().get(0).getFontFamily());
        }
    }
    @Test void fileLabelGetsNormalFontWhileItsReservedSlotKeepsMinimumHeight()throws Exception{
        when(storage.getPresignedUrl("attachments/report",10080)).thenReturn("https://example.test/report");
        byte[] compiled;try(var source=new XWPFDocument();var out=new ByteArrayOutputStream()){
            var table=source.createTable(1,2);table.getCTTbl().addNewTblGrid().addNewGridCol().setW(java.math.BigInteger.valueOf(4500));table.getCTTbl().getTblGrid().addNewGridCol().setW(java.math.BigInteger.valueOf(4500));table.getRow(0).getCell(0).setText("Chức danh");
            var slot=table.getRow(0).getCell(0).addParagraph();
            var spacing=slot.getCTP().addNewPPr().addNewSpacing();spacing.setLine(java.math.BigInteger.valueOf(1440));spacing.setLineRule(org.openxmlformats.schemas.wordprocessingml.x2006.main.STLineSpacingRule.AT_LEAST);slot.setAlignment(ParagraphAlignment.CENTER);
            slot.createRun().setText("{{file}}");table.getRow(0).getCell(0).addParagraph().createRun().setText("Họ tên");table.getRow(0).getCell(1).setText("Cột bên phải");source.write(out);compiled=out.toByteArray();
        }
        byte[] bytes=fill.fill(compiled,List.of(styled("file","file")),Map.of("file",Map.of("fileKey","attachments/report","fileName","Báo cáo.docx")),false);
        try(var output=new XWPFDocument(new ByteArrayInputStream(bytes))){var cell=output.getTables().getFirst().getRow(0).getCell(0);var slot=cell.getParagraphs().get(1);assertEquals("1440",slot.getCTP().getPPr().getSpacing().getLine().toString());assertEquals(ParagraphAlignment.CENTER,slot.getAlignment());assertEquals("Họ tên",cell.getParagraphs().get(2).getText());assertEquals(2,output.getTables().getFirst().getRow(0).getTableCells().size());var errors=new ArrayList<org.apache.xmlbeans.XmlError>();assertTrue(output.getDocument().validate(new org.apache.xmlbeans.XmlOptions().setErrorListener(errors)),errors.toString());}
    }
    @Test void rejectsUnsupportedFontSizesAndLineSpacing()throws Exception{
        var bad=new MarkerFieldSchema("value","Value","text",null,null,null,null,null,null,null,1.0,new MarkerFieldSchema.TextStyle(18,2.0));
        assertThrows(fit.iuh.shared.exception.MarkerTemplateValidationException.class,()->new MarkerTemplateValidator().validate(MarkerTemplateValidatorTest.docx("Source"),MarkerTemplateValidatorTest.docx("{{value}}"),List.of(bad)));
    }
    @Test @org.junit.jupiter.api.condition.EnabledIfSystemProperty(named="marker.visual.artifact",matches="true")
    void fillsActualFrontendSlotCompilerOutput()throws Exception{
        Path artifact=Path.of("../KLTN-FE/artifacts/docx-scan");
        var fields=Arrays.asList(MarkerTemplateValidatorTest.JSON.readValue(Files.readAllBytes(artifact.resolve("digitized-slots.fields.json")),MarkerFieldSchema[].class));
        var input=new HashMap<String,Object>();
        when(storage.getPresignedUrl("attachments/report",10080)).thenReturn("https://example.test/report");
        for(var field:fields)input.put(field.name(),switch(field.type()){
            case "signature","image"->DocxFillServiceTest.image();
            case "file"->Map.of("fileKey","attachments/report","fileName","Báo cáo nghiên cứu.docx");
            case "date"->"2026-11-06";
            default->"Nội dung nghiên cứu đã được chuẩn hóa. ".repeat(8);
        });
        byte[] bytes=fill.fill(Files.readAllBytes(artifact.resolve("digitized-slots.docx")),fields,input,false);
        try(var output=new XWPFDocument(new ByteArrayInputStream(bytes))){
            var cells=output.getTables().getFirst().getRow(0).getTableCells();assertEquals(2,cells.size());
            assertEquals(4,cells.get(0).getParagraphs().size());assertEquals(4,cells.get(1).getParagraphs().size());
            assertEquals("Nguyễn Văn A",cells.get(0).getParagraphs().get(3).getText());assertEquals("Trần Văn B",cells.get(1).getParagraphs().get(3).getText());
            assertEquals(1,cells.get(0).getParagraphs().get(2).getRuns().stream().mapToInt(r->r.getEmbeddedPictures().size()).sum());
            assertEquals(1,cells.get(1).getParagraphs().get(2).getCTP().sizeOfHyperlinkArray());
            assertEquals("1920",cells.get(0).getParagraphs().get(2).getCTP().getPPr().getSpacing().getLine().toString());
            assertEquals("1680",cells.get(1).getParagraphs().get(2).getCTP().getPPr().getSpacing().getLine().toString());
            var errors=new ArrayList<org.apache.xmlbeans.XmlError>();
            assertTrue(output.getDocument().validate(new org.apache.xmlbeans.XmlOptions().setErrorListener(errors)),errors.toString());
        }
        assertTrue(new DocxMarkerInspector().inspect(bytes).isEmpty());
        Files.createDirectories(Path.of("target/marker-fill"));Files.write(Path.of("target/marker-fill/digitized-slots-filled.docx"),bytes);
    }
}
