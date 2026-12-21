package fit.iuh.shared.util;

import fr.opensagres.poi.xwpf.converter.pdf.PdfConverter;
import java.io.OutputStream;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.xwpf.usermodel.IBody;
import org.apache.poi.xwpf.usermodel.IBodyElement;
import org.apache.poi.xwpf.usermodel.XWPFAbstractNum;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFNum;
import org.apache.poi.xwpf.usermodel.XWPFNumbering;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.apache.poi.xwpf.usermodel.XWPFStyle;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableCell;
import org.apache.xmlbeans.XmlCursor;
import org.openxmlformats.schemas.drawingml.x2006.wordprocessingDrawing.CTAnchor;
import org.openxmlformats.schemas.drawingml.x2006.wordprocessingDrawing.CTInline;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTAbstractNum;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTDrawing;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTLvl;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTNumLvl;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTNumPr;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTPPr;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTR;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTSpacing;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTStyle;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTText;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STJc;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STLineSpacingRule;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STNumberFormat;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STStyleType;

/**
 * DOCX → PDF (xdocreport / iText 2) kèm các bản sửa dự án cần:
 *
 * <ul>
 *   <li>font giữ được chữ tiếng Việt ({@link PdfFonts});
 *   <li>số thứ tự danh sách tính như Word. xdocreport điền "%1", "%2"… của level text theo chuỗi
 *       các mục đã gặp, không theo level của danh sách: danh sách bắt đầu ở level sâu in ra "%4.",
 *       mục level 2 không có cha level 1 in ra "1.%2"; giá trị start override bị bỏ qua. Ở đây mỗi
 *       đoạn có số được cấp numbering riêng với level text là số đã tính sẵn, nên xdocreport chỉ
 *       còn dàn trang.
 * </ul>
 */
@Slf4j
public final class DocxPdf {
    private static final Pattern PLACEHOLDER = Pattern.compile("%([1-9])");

    private DocxPdf() {}

    /** Chuyển văn bản sang PDF (văn bản bị sửa: số thứ tự danh sách thành chữ cố định). */
    public static void convert(XWPFDocument document, OutputStream out) throws java.io.IOException {
        try {
            new Numbering(document).materialize();
        } catch (RuntimeException e) {
            // không bao giờ chặn tạo PDF vì đánh số:
            // số do xdocreport tự đánh vẫn hơn là không có
            log.warn("PDF: không tính được số thứ tự danh sách: {}", e.getMessage());
        }
        try {
            new LineSpacing(document).complete();
        } catch (RuntimeException e) {
            log.warn("PDF: không bổ sung được giãn dòng: {}", e.getMessage());
        }
        try {
            new Layout(document).apply();
        } catch (RuntimeException e) {
            log.warn("PDF: không chỉnh được bố cục (ảnh nổi / căn lề): {}", e.getMessage());
        }
        PdfConverter.getInstance().convert(document, out, PdfFonts.options());
    }

    /**
     * Các bản sửa bố cục để xdocreport khớp với Word:
     *
     * <ul>
     *   <li>ảnh nổi ({@code wp:anchor}, vd. chữ ký đặt dưới "Tác giả sáng kiến") bị xdocreport đặt
     *       tính từ cuối đoạn văn và rơi ra ngoài trang: mỗi ảnh thành ảnh inline trong một đoạn
     *       riêng ngay sau đó, thụt lề bằng khoảng cách ngang của nó;
     *   <li>khoảng trắng đầu dòng dùng để đẩy chữ sang ngang được Word giữ nhưng iText cắt: đổi
     *       thành khoảng trắng không ngắt;
     *   <li>ô bảng căn đều hai bên được căn trái (cột hẹp làm giãn các chữ).
     * </ul>
     */
    static final class Layout {
        private static final String PICTURE =
                "http://schemas.openxmlformats.org/drawingml/2006/picture";
        private static final int EMU_PER_TWIP = 635;
        private final XWPFDocument document;

        Layout(XWPFDocument document) {
            this.document = document;
        }

        void apply() {
            visit(document, false);
            document.getHeaderList().forEach(h -> visit(h, false));
            document.getFooterList().forEach(f -> visit(f, false));
        }

        private void visit(IBody body, boolean inCell) {
            for (IBodyElement element : new ArrayList<>(body.getBodyElements())) {
                if (element instanceof XWPFParagraph p) {
                    keepLeadingSpaces(p);
                    if (inCell) leftAlign(p);
                    unfloatPictures(p);
                } else if (element instanceof XWPFTable t) {
                    int header = headerRows(t);
                    for (int r = 0; r < t.getRows().size(); r++) {
                        boolean content = r >= header; // dòng tiêu đề giữ nguyên định dạng
                        t.getRows().get(r).getTableCells().forEach(c -> visit(c, content));
                    }
                }
            }
        }

        /**
         * Dòng tiêu đề: các dòng đầu đánh dấu "lặp lại làm dòng tiêu đề", không có thì là dòng đầu.
         */
        static int headerRows(XWPFTable table) {
            int marked = 0;
            for (var row : table.getRows()) {
                var trPr = row.getCtRow().getTrPr();
                if (trPr != null && trPr.sizeOfTblHeaderArray() > 0) marked++;
                else break;
            }
            return marked > 0 ? marked : Math.min(1, table.getRows().size());
        }

        private static void leftAlign(XWPFParagraph p) {
            CTPPr ppr = p.getCTP().getPPr();
            if (ppr == null || !ppr.isSetJc()) return;
            String jc = String.valueOf(ppr.getJc().getVal());
            if (Set.of(
                            "both",
                            "distribute",
                            "lowKashida",
                            "mediumKashida",
                            "highKashida",
                            "thaiDistribute")
                    .contains(jc)) ppr.getJc().setVal(STJc.LEFT);
        }

        private static void keepLeadingSpaces(XWPFParagraph p) {
            for (XWPFRun run : p.getRuns()) {
                for (CTText t : run.getCTR().getTList()) {
                    String text = t.getStringValue();
                    if (text == null || text.isEmpty()) continue;
                    int i = 0;
                    while (i < text.length() && text.charAt(i) == ' ') i++;
                    if (i > 0) t.setStringValue(" ".repeat(i) + text.substring(i));
                    if (i < text.length()) return; // đã gặp ký tự nhìn thấy đầu tiên
                }
                if (!run.getCTR().getTabList().isEmpty()) return;
            }
        }

        private void unfloatPictures(XWPFParagraph p) {
            List<CTAnchor> moved = new ArrayList<>();
            for (XWPFRun run : new ArrayList<>(p.getRuns())) {
                CTR ctr = run.getCTR();
                for (int d = ctr.sizeOfDrawingArray() - 1; d >= 0; d--) {
                    CTDrawing drawing = ctr.getDrawingArray(d);
                    for (int a = drawing.sizeOfAnchorArray() - 1; a >= 0; a--) {
                        CTAnchor anchor = drawing.getAnchorArray(a);
                        if (anchor.getGraphic() == null
                                || anchor.getGraphic().getGraphicData() == null
                                || !PICTURE.equals(anchor.getGraphic().getGraphicData().getUri()))
                            continue; // hình vẽ, hộp văn bản: giữ nguyên
                        moved.add(0, (CTAnchor) anchor.copy());
                        drawing.removeAnchor(a);
                    }
                    if (drawing.sizeOfAnchorArray() == 0 && drawing.sizeOfInlineArray() == 0)
                        ctr.removeDrawing(d);
                }
            }
            if (moved.isEmpty()) return;
            XWPFParagraph holder = paragraphAfter(p);
            for (CTAnchor anchor : moved) {
                XWPFParagraph target = holder != null ? holder : p;
                if (holder != null) place(holder, anchor);
                CTInline inline = target.createRun().getCTR().addNewDrawing().addNewInline();
                inline.setDistT(0L);
                inline.setDistB(0L);
                inline.setDistL(0L);
                inline.setDistR(0L);
                inline.setExtent(anchor.getExtent());
                if (anchor.isSetEffectExtent()) inline.setEffectExtent(anchor.getEffectExtent());
                inline.setDocPr(anchor.getDocPr());
                if (anchor.isSetCNvGraphicFramePr())
                    inline.setCNvGraphicFramePr(anchor.getCNvGraphicFramePr());
                inline.setGraphic(anchor.getGraphic());
            }
        }

        /**
         * Vị trí ngang của ảnh nổi: theo căn lề của nó, hoặc khoảng cách từ cột làm thụt lề trái.
         */
        private static void place(XWPFParagraph holder, CTAnchor anchor) {
            CTPPr ppr =
                    holder.getCTP().isSetPPr()
                            ? holder.getCTP().getPPr()
                            : holder.getCTP().addNewPPr();
            var spacing = ppr.isSetSpacing() ? ppr.getSpacing() : ppr.addNewSpacing();
            spacing.setBefore(BigInteger.ZERO);
            spacing.setAfter(BigInteger.ZERO);
            var h = anchor.getPositionH();
            if (h == null) return;
            if (h.isSetAlign()) {
                String align = String.valueOf(h.getAlign());
                ppr.addNewJc()
                        .setVal(
                                "center".equals(align)
                                        ? STJc.CENTER
                                        : "right".equals(align) || "outside".equals(align)
                                                ? STJc.RIGHT
                                                : STJc.LEFT);
            } else if (h.isSetPosOffset()
                    && Set.of("column", "margin", "character")
                            .contains(String.valueOf(h.getRelativeFrom()))) {
                int twips = Math.max(0, h.getPosOffset() / EMU_PER_TWIP);
                ppr.addNewJc().setVal(STJc.LEFT);
                ppr.addNewInd().setLeft(BigInteger.valueOf(twips));
            }
        }

        /**
         * Một đoạn văn rỗng mới ngay sau {@code p} trong cùng thân văn bản, hoặc null khi không
         * chèn được.
         */
        private static XWPFParagraph paragraphAfter(XWPFParagraph p) {
            try (XmlCursor cursor = p.getCTP().newCursor()) {
                if (!cursor.toNextSibling()) {
                    return p.getBody() instanceof XWPFTableCell cell ? cell.addParagraph() : null;
                }
                return p.getBody().insertNewParagraph(cursor);
            } catch (RuntimeException e) {
                return null;
            }
        }
    }

    /**
     * Đoạn có {@code <w:spacing>} riêng nhưng không có {@code w:line} (vd. chỉ before/after) thì
     * trong Word thừa hưởng giãn dòng từ style. xdocreport thì không: khoảng cách dòng thành 0 và
     * mỗi dòng xuống hàng vẽ đè lên dòng trước. Giá trị thừa hưởng (chuỗi style, rồi mặc định của
     * văn bản, không có thì đơn) được ghi thẳng vào đoạn.
     */
    static final class LineSpacing {
        private static final BigInteger SINGLE = BigInteger.valueOf(240);
        private final XWPFDocument document;
        private final Map<String, Optional<CTSpacing>> byStyle = new HashMap<>();
        private CTSpacing defaults;
        private String defaultStyle;

        LineSpacing(XWPFDocument document) {
            this.document = document;
            try {
                var styles = document.getStyle();
                if (styles.isSetDocDefaults()
                        && styles.getDocDefaults().isSetPPrDefault()
                        && styles.getDocDefaults().getPPrDefault().isSetPPr()
                        && styles.getDocDefaults().getPPrDefault().getPPr().isSetSpacing())
                    defaults = styles.getDocDefaults().getPPrDefault().getPPr().getSpacing();
                for (CTStyle style : styles.getStyleList())
                    if (style.isSetDefault()
                            && Set.of("1", "true", "on")
                                    .contains(String.valueOf(style.getDefault()))
                            && style.getType() == STStyleType.PARAGRAPH)
                        defaultStyle = style.getStyleId();
            } catch (Exception e) {
                // văn bản không có phần styles: giãn dòng đơn
            }
        }

        void complete() {
            visit(document);
            document.getHeaderList().forEach(this::visit);
            document.getFooterList().forEach(this::visit);
        }

        private void visit(IBody body) {
            for (IBodyElement element : body.getBodyElements()) {
                if (element instanceof XWPFParagraph p) fix(p);
                else if (element instanceof XWPFTable t)
                    t.getRows().forEach(r -> r.getTableCells().forEach(this::visit));
            }
        }

        private void fix(XWPFParagraph paragraph) {
            CTPPr ppr = paragraph.getCTP().getPPr();
            if (ppr == null || !ppr.isSetSpacing() || ppr.getSpacing().isSetLine()) return;
            CTSpacing spacing = ppr.getSpacing();
            CTSpacing inherited =
                    inherited(paragraph.getStyle() != null ? paragraph.getStyle() : defaultStyle);
            if (inherited != null) {
                spacing.xsetLine(inherited.xgetLine());
                if (inherited.isSetLineRule()) spacing.setLineRule(inherited.getLineRule());
            } else {
                spacing.setLine(SINGLE);
                spacing.setLineRule(STLineSpacingRule.AUTO);
            }
        }

        /**
         * Giãn dòng của style (theo basedOn), không có thì lấy mặc định của văn bản; null = đơn.
         */
        private CTSpacing inherited(String styleId) {
            if (styleId == null) return defaults != null && defaults.isSetLine() ? defaults : null;
            return byStyle.computeIfAbsent(
                            styleId,
                            id -> {
                                Set<String> seen = new HashSet<>();
                                var styles = document.getStyles();
                                for (String current = id;
                                        current != null && styles != null && seen.add(current); ) {
                                    XWPFStyle style = styles.getStyle(current);
                                    if (style == null) break;
                                    var ppr = style.getCTStyle().getPPr();
                                    if (ppr != null
                                            && ppr.isSetSpacing()
                                            && ppr.getSpacing().isSetLine())
                                        return Optional.of(ppr.getSpacing());
                                    current =
                                            style.getCTStyle().isSetBasedOn()
                                                    ? style.getCTStyle().getBasedOn().getVal()
                                                    : null;
                                }
                                return Optional.ofNullable(
                                        defaults != null && defaults.isSetLine() ? defaults : null);
                            })
                    .orElse(null);
        }
    }

    /** Đánh số danh sách kiểu Word, tính theo thứ tự trong văn bản. */
    static final class Numbering {
        private final XWPFDocument document;
        private final XWPFNumbering numbering;

        /**
         * bộ đếm theo abstract numbering (các danh sách dùng chung một abstract thì đánh số nối
         * tiếp)
         */
        private final Map<BigInteger, int[]> counters = new HashMap<>();

        private final Map<BigInteger, boolean[]> used = new HashMap<>();
        private final Set<BigInteger> startedNums = new HashSet<>();
        private BigInteger nextAbstractId;
        private BigInteger nextNumId;

        Numbering(XWPFDocument document) {
            this.document = document;
            this.numbering = document.getNumbering();
        }

        void materialize() {
            if (numbering == null) return;
            nextAbstractId =
                    BigInteger.ONE.add(
                            numbering.getAbstractNums().stream()
                                    .map(a -> a.getCTAbstractNum().getAbstractNumId())
                                    .max(BigInteger::compareTo)
                                    .orElse(BigInteger.ZERO));
            nextNumId =
                    BigInteger.ONE.add(
                            numbering.getNums().stream()
                                    .map(n -> n.getCTNum().getNumId())
                                    .max(BigInteger::compareTo)
                                    .orElse(BigInteger.ZERO));
            visit(document);
            document.getHeaderList().forEach(this::visit);
            document.getFooterList().forEach(this::visit);
        }

        private void visit(IBody body) {
            for (IBodyElement element : new ArrayList<>(body.getBodyElements())) {
                if (element instanceof XWPFParagraph p) number(p);
                else if (element instanceof XWPFTable t)
                    t.getRows().forEach(r -> r.getTableCells().forEach(this::visit));
            }
        }

        private void number(XWPFParagraph paragraph) {
            NumRef ref = numRef(paragraph);
            if (ref == null || ref.numId.signum() == 0) return;
            XWPFNum num = numbering.getNum(ref.numId);
            if (num == null || num.getCTNum().getAbstractNumId() == null) return;
            CTAbstractNum abstractNum = definition(num.getCTNum().getAbstractNumId().getVal());
            if (abstractNum == null) return;
            BigInteger absId = abstractNum.getAbstractNumId();
            int level =
                    ref.level != null ? ref.level : levelOfStyle(abstractNum, paragraph.getStyle());
            if (level < 0 || level > 8) return;

            CTLvl[] lvls = new CTLvl[9];
            for (CTLvl l : abstractNum.getLvlArray())
                if (l.getIlvl() != null && l.getIlvl().intValue() < 9)
                    lvls[l.getIlvl().intValue()] = l;
            for (CTNumLvl override : num.getCTNum().getLvlOverrideArray()) {
                int i = override.getIlvl().intValue();
                if (i < 9 && override.isSetLvl()) lvls[i] = override.getLvl();
            }
            CTLvl lvl = lvls[level];
            if (lvl == null || lvl.getLvlText() == null || lvl.getLvlText().getVal() == null)
                return;

            int[] count = counters.computeIfAbsent(absId, k -> new int[9]);
            boolean[] isUsed = used.computeIfAbsent(absId, k -> new boolean[9]);
            if (startedNums.add(
                    ref.numId)) // danh sách có "bắt đầu lại từ": mục đầu tiên đánh số lại từ đó
            for (CTNumLvl override : num.getCTNum().getLvlOverrideArray())
                    if (override.isSetStartOverride() && override.getIlvl().intValue() < 9) {
                        count[override.getIlvl().intValue()] =
                                override.getStartOverride().getVal().intValue() - 1;
                        isUsed[override.getIlvl().intValue()] = true;
                    }
            if (!isUsed[level]) count[level] = start(lvls[level]) - 1;
            count[level]++;
            isUsed[level] = true;
            for (int deeper = level + 1; deeper < 9; deeper++) isUsed[deeper] = false;

            if (isBullet(lvl)) return; // gạch đầu dòng không cần số
            boolean legal = lvl.isSetIsLgl();
            Matcher m = PLACEHOLDER.matcher(lvl.getLvlText().getVal());
            StringBuilder text = new StringBuilder();
            while (m.find()) {
                int i = Integer.parseInt(m.group(1)) - 1;
                int value = isUsed[i] ? count[i] : start(lvls[i]);
                String formatted = format(value, legal && i != level ? "decimal" : numFmt(lvls[i]));
                m.appendReplacement(text, Matcher.quoteReplacement(formatted));
            }
            m.appendTail(text);

            // numbering riêng: cùng các level, level text của level này là số đã tính
            CTAbstractNum own = (CTAbstractNum) abstractNum.copy();
            own.setAbstractNumId(nextAbstractId);
            if (own.isSetNumStyleLink()) own.unsetNumStyleLink();
            if (own.isSetStyleLink()) own.unsetStyleLink();
            // xdocreport đọc level theo vị trí trong mảng:
            // level 0…level, level thiếu thì chép bản sao
            CTLvl[] positional = new CTLvl[level + 1];
            for (int i = 0; i <= level; i++) {
                positional[i] = (CTLvl) (lvls[i] != null ? lvls[i] : lvl).copy();
                positional[i].setIlvl(BigInteger.valueOf(i));
            }
            CTLvl target = positional[level];
            target.getLvlText().setVal(text.toString()); // không còn "%n": in nguyên văn
            (target.getNumFmt() != null ? target.getNumFmt() : target.addNewNumFmt())
                    .setVal(STNumberFormat.DECIMAL);
            own.setLvlArray(positional);
            numbering.addAbstractNum(new XWPFAbstractNum(own, numbering));
            numbering.addNum(nextAbstractId, nextNumId);

            CTPPr ppr =
                    paragraph.getCTP().isSetPPr()
                            ? paragraph.getCTP().getPPr()
                            : paragraph.getCTP().addNewPPr();
            CTNumPr numPr = ppr.isSetNumPr() ? ppr.getNumPr() : ppr.addNewNumPr();
            (numPr.isSetNumId() ? numPr.getNumId() : numPr.addNewNumId()).setVal(nextNumId);
            (numPr.isSetIlvl() ? numPr.getIlvl() : numPr.addNewIlvl())
                    .setVal(BigInteger.valueOf(level));
            nextAbstractId = nextAbstractId.add(BigInteger.ONE);
            nextNumId = nextNumId.add(BigInteger.ONE);
        }

        /**
         * Abstract numbering chứa các level (đi theo w:numStyleLink tới numbering của list style).
         */
        private CTAbstractNum definition(BigInteger abstractNumId) {
            XWPFAbstractNum abstractNum = numbering.getAbstractNum(abstractNumId);
            if (abstractNum == null) return null;
            CTAbstractNum ct = abstractNum.getCTAbstractNum();
            if (ct.isSetNumStyleLink() && document.getStyles() != null) {
                XWPFStyle style = document.getStyles().getStyle(ct.getNumStyleLink().getVal());
                if (style != null
                        && style.getCTStyle().isSetPPr()
                        && style.getCTStyle().getPPr().isSetNumPr()
                        && style.getCTStyle().getPPr().getNumPr().isSetNumId()) {
                    XWPFNum linked =
                            numbering.getNum(
                                    style.getCTStyle().getPPr().getNumPr().getNumId().getVal());
                    if (linked != null && linked.getCTNum().getAbstractNumId() != null) {
                        XWPFAbstractNum target =
                                numbering.getAbstractNum(
                                        linked.getCTNum().getAbstractNumId().getVal());
                        if (target != null && target != abstractNum)
                            return target.getCTAbstractNum();
                    }
                }
            }
            return ct;
        }

        private record NumRef(BigInteger numId, Integer level) {}

        /** w:numPr của đoạn, hoặc của style của đoạn (theo w:basedOn). */
        private NumRef numRef(XWPFParagraph paragraph) {
            CTPPr ppr = paragraph.getCTP().getPPr();
            if (ppr != null && ppr.isSetNumPr() && ppr.getNumPr().isSetNumId())
                return new NumRef(
                        ppr.getNumPr().getNumId().getVal(),
                        ppr.getNumPr().isSetIlvl()
                                ? ppr.getNumPr().getIlvl().getVal().intValue()
                                : null);
            String styleId = paragraph.getStyle();
            Set<String> seen = new HashSet<>();
            while (styleId != null && document.getStyles() != null && seen.add(styleId)) {
                XWPFStyle style = document.getStyles().getStyle(styleId);
                if (style == null) return null;
                var spPr = style.getCTStyle().getPPr();
                if (spPr != null && spPr.isSetNumPr() && spPr.getNumPr().isSetNumId())
                    return new NumRef(
                            spPr.getNumPr().getNumId().getVal(),
                            spPr.getNumPr().isSetIlvl()
                                    ? spPr.getNumPr().getIlvl().getVal().intValue()
                                    : null);
                styleId =
                        style.getCTStyle().isSetBasedOn()
                                ? style.getCTStyle().getBasedOn().getVal()
                                : null;
            }
            return null;
        }

        private static int levelOfStyle(CTAbstractNum abstractNum, String styleId) {
            if (styleId != null)
                for (CTLvl l : abstractNum.getLvlArray())
                    if (l.isSetPStyle() && styleId.equals(l.getPStyle().getVal()))
                        return l.getIlvl().intValue();
            return 0;
        }

        private static int start(CTLvl lvl) {
            return lvl != null && lvl.isSetStart() ? lvl.getStart().getVal().intValue() : 1;
        }

        private static boolean isBullet(CTLvl lvl) {
            return lvl.getNumFmt() != null
                    && STNumberFormat.BULLET.equals(lvl.getNumFmt().getVal());
        }

        private static String numFmt(CTLvl lvl) {
            return lvl != null && lvl.getNumFmt() != null && lvl.getNumFmt().getVal() != null
                    ? lvl.getNumFmt().getVal().toString()
                    : "decimal";
        }

        static String format(int n, String fmt) {
            return switch (fmt) {
                case "none" -> "";
                case "decimalZero" -> n < 10 && n >= 0 ? "0" + n : String.valueOf(n);
                case "upperRoman" -> roman(n);
                case "lowerRoman" -> roman(n).toLowerCase();
                case "upperLetter" -> letters(n);
                case "lowerLetter" -> letters(n).toLowerCase();
                default -> String.valueOf(n);
            };
        }

        private static String roman(int n) {
            if (n <= 0 || n >= 4000) return String.valueOf(n);
            int[] v = {1000, 900, 500, 400, 100, 90, 50, 40, 10, 9, 5, 4, 1};
            String[] s = {"M", "CM", "D", "CD", "C", "XC", "L", "XL", "X", "IX", "V", "IV", "I"};
            StringBuilder out = new StringBuilder();
            for (int i = 0; i < v.length; i++)
                while (n >= v[i]) {
                    out.append(s[i]);
                    n -= v[i];
                }
            return out.toString();
        }

        /** Chữ cái kiểu Word: A…Z, rồi AA…ZZ, AAA… */
        private static String letters(int n) {
            if (n <= 0) return String.valueOf(n);
            char c = (char) ('A' + (n - 1) % 26);
            return String.valueOf(c).repeat((n - 1) / 26 + 1);
        }
    }
}
