package fit.iuh.innovation.service.form.sdt;

import org.junit.jupiter.api.Test;
import org.w3c.dom.Element;

import java.io.StringWriter;
import java.util.List;

import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;

import static org.junit.jupiter.api.Assertions.*;

/** "Quét lại bảng": the header stays as it was and columns keep the keys (and so the settings) chosen before. */
class TableRescanTest {
    final TableClassifier classifier = new TableClassifier();
    final TableFieldTransformer transformer = new TableFieldTransformer(classifier);

    static String headerRows(byte[] docx, int headerRows) throws Exception {
        var tbl = TableClassifier.bodyTables(DocxXml.open(docx).doc(DocxXml.DOCUMENT)).getFirst();
        var out = new StringWriter();
        var rows = TableClassifier.rows(tbl);
        var t = TransformerFactory.newInstance().newTransformer();
        for (int i = 0; i < headerRows; i++) t.transform(new DOMSource(rows.get(i).tr()), new StreamResult(out));
        return out.toString();
    }

    @Test void rescanKeepsRenamedColumnKeysAndTheHeader() throws Exception {
        byte[] source = SdtEngineTest.docx(SdtEngineTest.twoLevelHeaderTable(true));
        var first = classifier.analyze(source).getFirst();
        assertFalse(first.scanned());
        // the author renames the first column key (stt -> so_thu_tu) when scanning
        List<TableFieldTransformer.ColumnSpec> specs = first.columns().stream()
                .map(c -> new TableFieldTransformer.ColumnSpec(c.gridStart(), c.gridStart() == 0 ? "so_thu_tu" : c.key(), c.label())).toList();
        byte[] scanned = transformer.apply(source, 0, "thanh_vien", specs).docx();
        String headerBefore = headerRows(scanned, first.headerRows());

        var again = classifier.analyze(scanned).getFirst();
        assertTrue(again.scanned());
        assertEquals("thanh_vien", again.tableKey());
        assertEquals(specs.stream().map(TableFieldTransformer.ColumnSpec::key).toList(), again.columns().stream().map(TableClassifier.Column::key).toList(),
                "quét lại đề xuất đúng mã cột đang dùng");
        assertEquals("STT", again.columns().getFirst().label(), "nhãn lấy từ tiêu đề, không đổi");

        // re-scan with the proposal: same variables, header untouched, still one prototype row
        byte[] rescanned = transformer.apply(scanned, 0, null, null).docx();
        assertEquals(headerBefore, headerRows(rescanned, again.headerRows()), "hàng tiêu đề giữ nguyên");
        var controls = new SdtInspector().inspect(rescanned);
        assertEquals(1, controls.stream().filter(c -> c.kind() == SdtInspector.Kind.TABLE).count());
        assertTrue(controls.stream().anyMatch(c -> "kltn:thanh_vien.so_thu_tu".equals(c.tag())));
        assertFalse(controls.stream().anyMatch(c -> "kltn:thanh_vien.stt".equals(c.tag())));
    }
}
