package fit.iuh.innovation.service.form.marker;

import fit.iuh.innovation.dto.request.form.MarkerFieldSchema;
import fit.iuh.shared.exception.MarkerTemplateValidationException;
import fit.iuh.shared.service.storage.FileStorageService;
import org.apache.poi.xwpf.usermodel.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DocxFillServiceTest {
    final FileStorageService storage=mock(FileStorageService.class);
    final DocxFillService service=new DocxFillService(new MarkerTemplateValidator(),new MarkerValueValidator(),storage);
    static String image()throws Exception{var image=new BufferedImage(200,100,BufferedImage.TYPE_INT_ARGB);var pen=image.createGraphics();pen.drawLine(20,70,180,20);pen.dispose();var out=new ByteArrayOutputStream();ImageIO.write(image,"png",out);return "data:image/png;base64,"+Base64.getEncoder().encodeToString(out.toByteArray());}
    @Test void insertsTwoSignaturesInTheirOwnCellsWithoutAnchorsAndKeepsCaptions()throws Exception{
        var fields=MarkerTemplateValidatorTest.fields("mau02");var values=new HashMap<String,Object>();for(var f:fields)values.put(f.name(),image());
        byte[] output=service.fill(MarkerTemplateValidatorTest.fixture("mau02","compiled.docx"),fields,values,false);
        try(var doc=new XWPFDocument(new ByteArrayInputStream(output))){
            var cells=doc.getTables().getLast().getRow(0).getTableCells();
            for(var cell:cells){assertEquals(1,cell.getParagraphs().stream().flatMap(p->p.getRuns().stream()).mapToInt(r->r.getCTR().getDrawingList().stream().mapToInt(d->d.sizeOfInlineArray()).sum()).sum());}
            assertTrue(doc.getTables().getLast().getText().contains("Tác giả"));
            assertTrue(doc.getTables().getLast().getText().contains("Xác nhận"));
            for(var cell:cells)assertTrue(cell.getParagraphs().stream().flatMap(p->p.getRuns().stream()).flatMap(r->r.getCTR().getDrawingList().stream()).allMatch(d->d.sizeOfAnchorArray()==0));
        }
        assertTrue(new DocxMarkerInspector().inspect(output).isEmpty());
        Files.createDirectories(Path.of("target/marker-fill"));Files.write(Path.of("target/marker-fill/mau02-filled.docx"),output);
    }
    @ParameterizedTest @ValueSource(ints={0,1,3}) void repeatsOnlyThePrototypeRow(int count)throws Exception{
        var fields=MarkerTemplateValidatorTest.fields("list-table");var table=fields.getFirst();var rows=new ArrayList<Map<String,Object>>();
        for(int i=0;i<count;i++)rows.add(Map.of(table.columns().get(0).name(),"Nguyễn "+i,table.columns().get(1).name(),"0901234567"));
        byte[] output=service.fill(MarkerTemplateValidatorTest.fixture("list-table","compiled.docx"),fields,Map.of(table.name(),rows),false);
        try(var doc=new XWPFDocument(new ByteArrayInputStream(output))){assertEquals(count+1,doc.getTables().getFirst().getRows().size());if(count>0)assertEquals("0901234567",doc.getTables().getFirst().getRow(count).getCell(1).getText());}
        assertTrue(new DocxMarkerInspector().inspect(output).isEmpty());
    }
    @Test void preservesRunFormattingAndNewlinesWithoutMergingRuns()throws Exception{
        byte[] compiled;try(var doc=new XWPFDocument();var out=new ByteArrayOutputStream()){
            var p=doc.createParagraph();p.createRun().setText("Before ");var bold=p.createRun();bold.setBold(true);bold.setText("{{na");var italic=p.createRun();italic.setItalic(true);italic.setText("me}} after");doc.write(out);compiled=out.toByteArray();
        }
        byte[] output=service.fill(compiled,List.of(MarkerTemplateValidatorTest.field("name","textarea")),Map.of("name","Dòng một\nDòng hai"),false);
        try(var doc=new XWPFDocument(new ByteArrayInputStream(output))){var p=doc.getParagraphs().getFirst();assertTrue(p.getText().contains("Dòng một\nDòng hai"));assertTrue(p.getRuns().get(1).isBold());assertTrue(p.getRuns().get(2).isItalic());assertTrue(p.getText().endsWith(" after"));}
    }
    @Test void formatsTypedValuesWithoutLosingIdentifiersOrCurrencyPrecision()throws Exception{
        var fields=List.of(MarkerTemplateValidatorTest.field("date","date"),MarkerTemplateValidatorTest.field("money","currency"),MarkerTemplateValidatorTest.field("id","idNumber"),MarkerTemplateValidatorTest.field("agree","checkbox"));
        byte[] compiled=MarkerTemplateValidatorTest.docx("{{date:date:day}} tháng {{date:date:month}} năm {{date:date:year}}","{{money}}","{{id}}","{{check:agree}}");
        byte[] output=service.fill(compiled,fields,Map.of("date","2024-02-29","money","123456789012345.67","id","001234567890","agree",true),false);
        try(var doc=new XWPFDocument(new ByteArrayInputStream(output))){assertEquals("29 tháng 02 năm 2024",doc.getParagraphs().get(0).getText());assertEquals("123.456.789.012.345,67",doc.getParagraphs().get(1).getText());assertEquals("001234567890",doc.getParagraphs().get(2).getText());assertEquals("☒",doc.getParagraphs().get(3).getText());}
    }
    @Test void removesMissingOptionalMarkersAndRejectsInvalidData()throws Exception{
        var fields=List.of(MarkerTemplateValidatorTest.field("sign","signature"),MarkerTemplateValidatorTest.field("name","text"));
        byte[] compiled=MarkerTemplateValidatorTest.docx("{{sig:sign}}","{{name}}");
        assertTrue(new DocxMarkerInspector().inspect(service.fill(compiled,fields,Map.of(),false)).isEmpty());
        assertThrows(MarkerTemplateValidationException.class,()->service.fill(compiled,fields,Map.of(),true));
        assertThrows(MarkerTemplateValidationException.class,()->service.fill(compiled,fields,Map.of("sign","http://localhost/private"),false));
    }
    @Test void createsInlineSignaturesThatFollowGrowingBodyText()throws Exception{
        var fields=List.of(MarkerTemplateValidatorTest.field("content","textarea"),MarkerTemplateValidatorTest.field("left","signature"),MarkerTemplateValidatorTest.field("right","signature"));
        byte[] compiled;try(var doc=new XWPFDocument();var out=new ByteArrayOutputStream()){
            doc.createParagraph().createRun().setText("{{content}}");var table=doc.createTable(1,2);
            for(int i=0;i<2;i++){var cell=table.getRow(0).getCell(i);cell.setWidth("4500");cell.setText(i==0?"{{sig:left}}":"{{sig:right}}");}doc.write(out);compiled=out.toByteArray();
        }
        for(boolean expanded:List.of(false,true)){
            var output=service.fill(compiled,fields,Map.of("content",expanded?"Nội dung bổ sung kiểm tra chữ ký theo văn bản.\n".repeat(150):"Nội dung ngắn.","left",image(),"right",image()),false);
            Files.createDirectories(Path.of("target/marker-fill"));Files.write(Path.of("target/marker-fill/"+(expanded?"expanded":"baseline")+".docx"),output);
        }
    }
    @Test void keepsHeaderFooterAndLandscapeAndMakesFileLinks()throws Exception{
        var fields=MarkerTemplateValidatorTest.fields("header-footer-landscape");
        var output=service.fill(MarkerTemplateValidatorTest.fixture("header-footer-landscape","compiled.docx"),fields,Map.of("ho_ten","Nguyễn A","so_luong",1234),false);
        try(var doc=new XWPFDocument(new ByteArrayInputStream(output))){assertTrue(doc.getHeaderList().getFirst().getText().contains("Nguyễn A"));assertTrue(doc.getFooterList().getFirst().getText().contains("1.234"));assertEquals("landscape",doc.getDocument().getBody().getSectPr().getPgSz().getOrient().toString());}
        when(storage.getPresignedUrl("attachments/test/a.pdf",60*24*7)).thenReturn("https://storage.example/a.pdf");
        output=service.fill(MarkerTemplateValidatorTest.docx("File: {{attachment}} end"),List.of(MarkerTemplateValidatorTest.field("attachment","file")),Map.of("attachment",Map.of("fileKey","attachments/test/a.pdf","fileName","a.pdf")),false);
        try(var doc=new XWPFDocument(new ByteArrayInputStream(output))){assertEquals("File: a.pdf end",doc.getParagraphs().getFirst().getText());assertEquals(1,doc.getHyperlinks().length);}
    }
}
