package fit.iuh.innovation.service.form.marker;

import fit.iuh.innovation.dto.request.form.MarkerFieldSchema;
import fit.iuh.shared.exception.MarkerTemplateValidationException;
import fit.iuh.shared.service.storage.FileStorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.w3c.dom.*;

import javax.imageio.ImageIO;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.*;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import java.io.*;
import java.math.BigDecimal;
import java.text.*;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.zip.*;

import static fit.iuh.innovation.service.form.marker.DocxMarkerInspector.*;

/** Fills only marker spans in OpenXML. No HTML conversion or coordinate fallback. */
@Service
@RequiredArgsConstructor
public class DocxFillService {
    private final MarkerTemplateValidator templates;
    private final MarkerValueValidator values;
    private final FileStorageService storage;
    private static final String WP="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing";
    private static final String A="http://schemas.openxmlformats.org/drawingml/2006/main";
    private static final String PIC="http://schemas.openxmlformats.org/drawingml/2006/picture";
    private static final String R="http://schemas.openxmlformats.org/officeDocument/2006/relationships";
    private static final String REL="http://schemas.openxmlformats.org/package/2006/relationships";
    private static final String CT="http://schemas.openxmlformats.org/package/2006/content-types";

    public byte[] fill(byte[] compiled,List<MarkerFieldSchema> fields,Map<String,Object> input,boolean missingIsError){
        var schema=templates.validate(compiled,compiled,fields);
        var data=input==null?Map.<String,Object>of():input;
        values.validate(schema,data,missingIsError);
        try{
            var archive=new Archive(compiled);
            Map<String,MarkerFieldSchema> definitions=new LinkedHashMap<>();schema.forEach(f->definitions.put(f.name(),f));
            Map<Element,Map<String,Map<?,?>>> rowValues=new IdentityHashMap<>();
            for(String part:archive.documentParts()){
                Document doc=archive.doc(part);
                var markers=occurrences(part,doc);
                for(var field:schema)if(field.type().equals("table")){
                    var start=markers.stream().filter(m->m.name().equals(field.name())&&m.kind().equals("tableStart")).findFirst().orElse(null);
                    if(start==null)continue;
                    Element prototype=start.row();
                    Object raw=data.get(field.name()); List<?> rows=raw instanceof List<?> list?list:List.of();
                    for(Object rawRow:rows){
                        Element clone=(Element)prototype.cloneNode(true); archive.refreshDrawingIds(clone);
                        prototype.getParentNode().insertBefore(clone,prototype);
                        rowValues.put(clone,Map.of(field.name(),(Map<?,?>)rawRow));
                    }
                    Node table=prototype.getParentNode(); table.removeChild(prototype);
                    if(children((Element)table).stream().noneMatch(e->is(e,"tr"))){
                        Node parent=table.getParentNode(); Element empty=doc.createElementNS(W,"w:p"); parent.insertBefore(empty,table);parent.removeChild(table);
                    }
                    archive.changed.add(part);
                }
                List<Element> paragraphs=new ArrayList<>();collectParagraphs(doc.getDocumentElement(),paragraphs);
                for(Element paragraph:paragraphs){
                    List<Occurrence> own=new ArrayList<>();parseMarkers(part,paragraph,own);
                    own.sort(Comparator.comparingInt(Occurrence::offset).reversed());
                    for(var marker:own){
                        MarkerFieldSchema field=definitions.get(marker.name());
                        if(field==null)fail("Marker chưa được khai báo: "+marker.name());
                        Object raw=data.get(field.name());
                        if(marker.column()!=null){
                            var local=rowValues.get(marker.row());
                            if(local==null||!local.containsKey(field.name()))fail("Marker cột nằm ngoài hàng mẫu: "+marker.name());
                            raw=local.get(field.name()).get(marker.column());
                            field=field.columns().stream().filter(c->c.name().equals(marker.column())).findFirst().orElseThrow();
                        }
                        StringBuilder text=new StringBuilder();text(paragraph,paragraph,text);
                        int end=text.indexOf("}}",marker.offset())+2;
                        if(end<2)fail("Không tìm được điểm kết thúc marker.");
                        if(marker.kind().equals("tableStart")||marker.kind().equals("tableEnd")){replace(paragraph,marker.offset(),end,"");}
                        else if(Set.of("signature","image").contains(field.type())){
                            if(MarkerValueValidator.empty(raw))replace(paragraph,marker.offset(),end,"");
                            else image(archive,part,paragraph,marker.offset(),end,field,String.valueOf(raw));
                        }else if(field.type().equals("file")&&!MarkerValueValidator.empty(raw)){
                            attachment(archive,part,paragraph,marker.offset(),end,(Map<?,?>)raw,field.textStyle());
                        }else {
                            String formatted=format(field,raw,marker);
                            var filled=replace(paragraph,marker.offset(),end,formatted);
                            if(!MarkerValueValidator.empty(raw))DocxTextFormatting.isolateAndApply(paragraph,filled,field.textStyle(),formatted);
                        }
                        archive.changed.add(part);
                    }
                }
            }
            byte[] output=archive.write();
            if(!new DocxMarkerInspector().inspect(output).isEmpty())fail("File xuất còn marker chưa được điền.");
            return output;
        }catch(MarkerTemplateValidationException e){throw e;}
        catch(Exception e){throw new MarkerTemplateValidationException("Không điền được DOCX: "+e.getMessage());}
    }
    private static List<Occurrence> occurrences(String part,Document doc){
        List<Element> paragraphs=new ArrayList<>();collectParagraphs(doc.getDocumentElement(),paragraphs);List<Occurrence> result=new ArrayList<>();for(var p:paragraphs)parseMarkers(part,p,result);return result;
    }
    private static String format(MarkerFieldSchema field,Object raw,Occurrence marker){
        if(marker.kind().equals("check")){
            boolean checked;
            if(marker.option()==null)checked=Boolean.TRUE.equals(raw);
            else{
                int index=field.optionKeys().indexOf(marker.option());String label=field.options().get(index);
                checked=raw instanceof List<?> list?list.contains(label)||list.contains(marker.option()):label.equals(raw)||marker.option().equals(raw);
            }
            return checked?"☒":"☐";
        }
        if(MarkerValueValidator.empty(raw))return "";
        String text=String.valueOf(raw);
        if(field.type().equals("date")){
            LocalDate date=LocalDate.parse(text);
            if(marker.datePart()!=null)return switch(marker.datePart()){case "day"->String.format(Locale.ROOT,"%02d",date.getDayOfMonth());case "month"->String.format(Locale.ROOT,"%02d",date.getMonthValue());default->String.valueOf(date.getYear());};
            return date.format(DateTimeFormatter.ofPattern(field.format()==null?"dd/MM/yyyy":field.format()));
        }
        if(Set.of("number","currency").contains(field.type())){
            BigDecimal number=new BigDecimal(text);NumberFormat formatter=NumberFormat.getNumberInstance(Locale.forLanguageTag("vi-VN"));
            formatter.setMaximumFractionDigits(Math.max(number.scale(),0));formatter.setMinimumFractionDigits(field.type().equals("currency")?Math.max(number.scale(),0):0);
            if(field.format()!=null)formatter=new DecimalFormat(field.format(),DecimalFormatSymbols.getInstance(Locale.forLanguageTag("vi-VN")));
            return formatter.format(number);
        }
        if(field.type().equals("checkbox"))return raw instanceof List<?> list?String.join(", ",list.stream().map(String::valueOf).toList()):Boolean.TRUE.equals(raw)?"☒":"☐";
        if(Set.of("radio","select").contains(field.type())&&field.optionKeys().contains(text))return field.options().get(field.optionKeys().indexOf(text));
        return text;
    }

    private record Segment(Element node,int start,int end,String text){}
    private static List<Segment> segments(Element p){List<Segment> list=new ArrayList<>();collect(p,p,list,new int[]{0});return list;}
    private static void collect(Element e,Element root,List<Segment> list,int[] offset){
        if(e!=root&&is(e,"p")||is(e,"pPr")||is(e,"rPr")||is(e,"del")||is(e,"moveFrom"))return;
        if("http://schemas.openxmlformats.org/markup-compatibility/2006".equals(e.getNamespaceURI())&&e.getLocalName().equals("AlternateContent")){var selected=alternate(e);if(selected!=null)collect(selected,root,list,offset);return;}
        String value=is(e,"t")?e.getTextContent():is(e,"tab")?"\t":is(e,"br")||is(e,"cr")?"\n":null;
        if(value!=null){list.add(new Segment(e,offset[0],offset[0]+value.length(),value));offset[0]+=value.length();return;}
        for(var c:children(e))collect(c,root,list,offset);
    }
    private static Element textNode(Document doc,String value){Element t=doc.createElementNS(W,"w:t");t.setAttributeNS(XMLConstants.XML_NS_URI,"xml:space","preserve");t.setTextContent(value);return t;}
    private static Element firstText(Element p,int from,int to){return segments(p).stream().filter(s->s.end>from&&s.start<to&&is(s.node,"t")).findFirst().orElseThrow().node;}
    private static List<Element> replace(Element p,int from,int to,String replacement){
        List<Element> inserted=new ArrayList<>();
        var affected=segments(p).stream().filter(s->s.end>from&&s.start<to).toList();if(affected.isEmpty())fail("Vùng marker không tồn tại.");
        var first=affected.getFirst();if(!is(first.node,"t"))fail("Marker không bắt đầu trong node văn bản.");
        String suffix=first.end>=to?first.text.substring(to-first.start):"";
        String prefix=first.text.substring(0,from-first.start);
        String[] pieces=replacement.replace("\r\n","\n").replace('\r','\n').split("(?<=[\\n\\t])|(?=[\\n\\t])",-1);
        first.node.setTextContent(prefix);first.node.setAttributeNS(XMLConstants.XML_NS_URI,"xml:space","preserve");
        applyTypography(p, first.node, replacement);
        Node position=first.node;
        for(String piece:pieces){
            Element insert=piece.equals("\n")?p.getOwnerDocument().createElementNS(W,"w:br"):piece.equals("\t")?p.getOwnerDocument().createElementNS(W,"w:tab"):textNode(p.getOwnerDocument(),piece);
            position.getParentNode().insertBefore(insert,position.getNextSibling());position=insert;
            inserted.add(insert);
        }
        if(!suffix.isEmpty())position.getParentNode().insertBefore(textNode(p.getOwnerDocument(),suffix),position.getNextSibling());
        for(int i=1;i<affected.size();i++){
            var seg=affected.get(i);if(is(seg.node,"t")){seg.node.setTextContent(seg.end>to?seg.text.substring(to-seg.start):"");seg.node.setAttributeNS(XMLConstants.XML_NS_URI,"xml:space","preserve");}else seg.node.getParentNode().removeChild(seg.node);
        }

        // DỌN DẸP TAB LEADER DOTS:
        // Nếu sau khi điền giá trị có các thẻ <w:tab/> liền kề (vốn dùng để tạo đường chấm bi .....),
        // tiến hành xóa bỏ thẻ tab này để giá trị điền vào không bị dải chấm bi nối đuôi lem nhem.
        if (replacement != null && !replacement.isBlank()) {
            cleanTrailingTabs(p, first.node);
        }

        return inserted;
    }

    private static void cleanTrailingTabs(Element p, Node startNode) {
        Node curr = startNode != null ? startNode.getNextSibling() : null;
        while (curr != null) {
            Node next = curr.getNextSibling();
            if (is((Element) (curr instanceof Element ? curr : null), "tab")) {
                curr.getParentNode().removeChild(curr);
            } else if (curr instanceof Element el && is(el, "r")) {
                for (Element child : children(el)) {
                    if (is(child, "tab")) {
                        child.getParentNode().removeChild(child);
                    }
                }
            }
            curr = next;
        }
    }
    private static void applyTypography(Element p, Node runChild, String replacement) {
        if (replacement == null || replacement.isBlank()) return;
        Node parent = runChild != null ? runChild.getParentNode() : null;
        if (!(parent instanceof Element run) || !is(run, "r")) return;
        Document doc = p.getOwnerDocument();
        Element rPr = child(run, "rPr");
        if (rPr == null) {
            rPr = doc.createElementNS(W, "w:rPr");
            run.insertBefore(rPr, run.getFirstChild());
        }
        Element rFonts = child(rPr, "rFonts");
        if (rFonts == null) {
            rFonts = doc.createElementNS(W, "w:rFonts");
            rPr.appendChild(rFonts);
        }
        rFonts.setAttributeNS(W, "w:ascii", "Times New Roman");
        rFonts.setAttributeNS(W, "w:hAnsi", "Times New Roman");
        rFonts.setAttributeNS(W, "w:cs", "Times New Roman");

        Element sz = child(rPr, "sz");
        if (sz == null) {
            sz = doc.createElementNS(W, "w:sz");
            rPr.appendChild(sz);
        }
        sz.setAttributeNS(W, "w:val", "26");
        Element szCs = child(rPr, "szCs");
        if (szCs == null) {
            szCs = doc.createElementNS(W, "w:szCs");
            rPr.appendChild(szCs);
        }
        szCs.setAttributeNS(W, "w:val", "26");

        if (replacement.length() > 60 || replacement.contains("\n")) {
            Element pPr = child(p, "pPr");
            if (pPr == null) {
                pPr = doc.createElementNS(W, "w:pPr");
                p.insertBefore(pPr, p.getFirstChild());
            }
            Element jc = child(pPr, "jc");
            if (jc == null) {
                jc = doc.createElementNS(W, "w:jc");
                pPr.appendChild(jc);
                jc.setAttributeNS(W, "w:val", "both");
            }
            Element spacing = child(pPr, "spacing");
            if (spacing == null) {
                spacing = doc.createElementNS(W, "w:spacing");
                pPr.appendChild(spacing);
            }
            spacing.setAttributeNS(W, "w:line", "360");
            spacing.setAttributeNS(W, "w:lineRule", "auto");
        }
    }
    private static Element ancestor(Element e,String tag){for(Node n=e;n instanceof Element el;n=n.getParentNode())if(is(el,tag))return el;return null;}
    private static Element child(Element e,String tag){return children(e).stream().filter(c->is(c,tag)).findFirst().orElse(null);}
    private static double attribute(Element e,String name,double fallback){if(e==null)return fallback;try{return Double.parseDouble(e.getAttributeNS(W,name));}catch(NumberFormatException ignored){return fallback;}}
    private static double cellWidth(Element p){
        Element cell=ancestor(p,"tc");if(cell==null)return pageContent(p,true);
        Element props=child(cell,"tcPr");Element width=props==null?null:child(props,"tcW");double twips=attribute(width,"w",0);
        String type=width==null?"":width.getAttributeNS(W,"type");
        Element table=ancestor(cell,"tbl");Element grid=table==null?null:child(table,"tblGrid");
        if(!type.equals("dxa")||twips<=0){
            Element row=ancestor(cell,"tr");int offset=0,span=1;
            if(row!=null){for(var sibling:children(row))if(is(sibling,"tc")){Element pr=child(sibling,"tcPr");int count=(int)attribute(pr==null?null:child(pr,"gridSpan"),"val",1);if(sibling==cell){span=count;break;}offset+=count;}}
            twips=0;if(grid!=null){var columns=children(grid);for(int i=offset;i<offset+span&&i<columns.size();i++)twips+=attribute(columns.get(i),"w",0);}
            if(twips<=0&&type.equals("pct"))twips=pageContent(p,true)*20*attribute(width,"w",0)/5000;
        }
        if(twips<=0)fail("Không xác định được bề rộng ô chứa ảnh; hãy đặt độ rộng ô trong Word.");
        Element margins=props==null?null:child(props,"tcMar");Element tableProps=table==null?null:child(table,"tblPr");Element defaults=tableProps==null?null:child(tableProps,"tblCellMar");
        double left=attribute(margins==null?null:child(margins,"left"),"w",attribute(defaults==null?null:child(defaults,"left"),"w",108));
        double right=attribute(margins==null?null:child(margins,"right"),"w",attribute(defaults==null?null:child(defaults,"right"),"w",108));
        return Math.max(1,(twips-left-right)/20);
    }
    private static double pageContent(Element p,boolean horizontal){
        var sections=p.getOwnerDocument().getElementsByTagNameNS(W,"sectPr");Element section=sections.getLength()>0?(Element)sections.item(sections.getLength()-1):null;
        Element size=section==null?null:child(section,"pgSz");Element margin=section==null?null:child(section,"pgMar");
        return (attribute(size,horizontal?"w":"h",horizontal?11906:16838)-attribute(margin,horizontal?"left":"top",1440)-attribute(margin,horizontal?"right":"bottom",1440))/20;
    }
    private void image(Archive archive,String part,Element p,int from,int to,MarkerFieldSchema field,String data) throws Exception{
        byte[] bytes=Base64.getDecoder().decode(data.substring(data.indexOf(',')+1));if(bytes.length>4*1024*1024)fail("Ảnh vượt quá 4 MB.");
        int pixelWidth,pixelHeight;String extension;
        try(var input=ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))){
            var readers=ImageIO.getImageReaders(input);if(!readers.hasNext())fail("Ảnh không đọc được.");var reader=readers.next();
            try{reader.setInput(input);pixelWidth=reader.getWidth(0);pixelHeight=reader.getHeight(0);extension=reader.getFormatName().toLowerCase(Locale.ROOT);if(!Set.of("png","jpeg","jpg").contains(extension)||(long)pixelWidth*pixelHeight>25_000_000L)fail("Định dạng hoặc kích thước ảnh không được hỗ trợ.");}finally{reader.dispose();}
        }
        if(extension.equals("jpg"))extension="jpeg";
        // Giảm chiều rộng mặc định chữ ký xuống 90pt (thay vì 120pt) và khống chế chiều cao tối đa 40pt
        // để vừa vặn dưới dòng (Ký và ghi rõ họ tên), tuyệt đối không làm tràn sang trang 2!
        double width=Math.min(field.signature()!=null&&field.signature().widthPt()!=null?field.signature().widthPt():90,cellWidth(p));
        double height=width*pixelHeight/pixelWidth;
        double maximumHeight=Math.min(40, Math.max(12,pageContent(p,false)-12));
        if(height>maximumHeight){width*=maximumHeight/height;height=maximumHeight;}
        int id=archive.nextId++;String name="marker_"+id+"."+extension;archive.entries.put("word/media/"+name,bytes);archive.imageType(extension);
        String relationship=archive.relationship(part,R+"/image","media/"+name,false);
        Element first=firstText(p,from,to);
        replace(p,from,to,"");
        // replace() writes the suffix into a following node, so the drawing belongs immediately after the prefix.
        Element drawing=drawing(p.getOwnerDocument(),relationship,id,Math.round(width*12700),Math.round(height*12700));
        first.getParentNode().insertBefore(drawing,first.getNextSibling());
        if(field.signature()!=null&&field.signature().align()!=null){
            Element pr=child(p,"pPr");
            if(pr==null){
                pr=p.getOwnerDocument().createElementNS(W,"w:pPr");
                p.insertBefore(pr,p.getFirstChild());
            }
            boolean inTable = ancestor(p, "tc") != null;
            if (!inTable && "right".equalsIgnoreCase(field.signature().align())) {
                Element ind = child(pr, "ind");
                if (ind == null) {
                    ind = p.getOwnerDocument().createElementNS(W, "w:ind");
                    Node following = children(pr).stream().filter(e -> Set.of("contextualSpacing", "mirrorIndents", "suppressOverlap", "jc", "textDirection", "textAlignment", "textboxTightWrap", "outlineLvl", "divId", "cnfStyle", "rPr", "sectPr", "pPrChange").contains(e.getLocalName())).findFirst().orElse(null);
                    pr.insertBefore(ind, following);
                }
                double leftVal = attribute(ind, "left", 0);
                if (leftVal < 2880) {
                    ind.setAttributeNS(W, "w:left", "4320");
                }
                Element align = child(pr, "jc");
                if (align == null) {
                    align = p.getOwnerDocument().createElementNS(W, "w:jc");
                    Node following = children(pr).stream().filter(e -> Set.of("textDirection", "textAlignment", "textboxTightWrap", "outlineLvl", "divId", "cnfStyle", "rPr", "sectPr", "pPrChange").contains(e.getLocalName())).findFirst().orElse(null);
                    pr.insertBefore(align, following);
                }
                align.setAttributeNS(W, "w:val", "center");
            } else {
                Element align=child(pr,"jc");
                if(align==null){
                    align=p.getOwnerDocument().createElementNS(W,"w:jc");
                    Node following=children(pr).stream().filter(e->Set.of("textDirection","textAlignment","textboxTightWrap","outlineLvl","divId","cnfStyle","rPr","sectPr","pPrChange").contains(e.getLocalName())).findFirst().orElse(null);
                    pr.insertBefore(align,following);
                }
                align.setAttributeNS(W,"w:val",field.signature().align());
            }
        }
    }
    private void attachment(Archive archive,String part,Element p,int from,int to,Map<?,?> file,MarkerFieldSchema.TextStyle textStyle){
        String key=String.valueOf(file.get("fileKey"));if(!key.startsWith("attachments/")||key.contains(".."))fail("Tham chiếu tệp đính kèm không hợp lệ.");
        String url=storage.getPresignedUrl(key,60*24*7);String relation=archive.relationship(part,R+"/hyperlink",url,true);
        Element first=firstText(p,from,to);Element run=ancestor(first,"r");if(run==null||!(run.getParentNode() instanceof Element parent)||is(parent,"hyperlink"))fail("Không đặt được liên kết tệp tại marker này.");
        replace(p,from,to,"");
        Element rest=p.getOwnerDocument().createElementNS(W,"w:r");Element style=child(run,"rPr");if(style!=null)rest.appendChild(style.cloneNode(true));
        for(Node n=first.getNextSibling();n!=null;){Node next=n.getNextSibling();rest.appendChild(n);n=next;}
        Element link=p.getOwnerDocument().createElementNS(W,"w:hyperlink");link.setAttributeNS(R,"r:id",relation);
        Element linkRun=p.getOwnerDocument().createElementNS(W,"w:r");if(style!=null)linkRun.appendChild(style.cloneNode(true));linkRun.appendChild(textNode(p.getOwnerDocument(),String.valueOf(file.get("fileName"))));link.appendChild(linkRun);
        DocxTextFormatting.apply(linkRun,p,textStyle,String.valueOf(file.get("fileName")));
        run.getParentNode().insertBefore(link,run.getNextSibling());run.getParentNode().insertBefore(rest,link.getNextSibling());
    }
    private static Element el(Document doc,String ns,String name,Element parent,String...attributes){Element e=doc.createElementNS(ns,name);for(int i=0;i<attributes.length;i+=2)e.setAttribute(attributes[i],attributes[i+1]);if(parent!=null)parent.appendChild(e);return e;}
    private static Element drawing(Document doc,String relation,int id,long width,long height){
        Element drawing=el(doc,W,"w:drawing",null);Element inline=el(doc,WP,"wp:inline",drawing,"distT","0","distB","0","distL","0","distR","0");
        el(doc,WP,"wp:extent",inline,"cx",String.valueOf(width),"cy",String.valueOf(height));el(doc,WP,"wp:effectExtent",inline,"l","0","t","0","r","0","b","0");
        el(doc,WP,"wp:docPr",inline,"id",String.valueOf(id),"name","Marker image "+id);Element nonVisual=el(doc,WP,"wp:cNvGraphicFramePr",inline);el(doc,A,"a:graphicFrameLocks",nonVisual,"noChangeAspect","1");
        Element graphic=el(doc,A,"a:graphic",inline);Element graphicData=el(doc,A,"a:graphicData",graphic,"uri",PIC);Element picture=el(doc,PIC,"pic:pic",graphicData);
        Element properties=el(doc,PIC,"pic:nvPicPr",picture);el(doc,PIC,"pic:cNvPr",properties,"id",String.valueOf(id),"name","Marker image "+id);el(doc,PIC,"pic:cNvPicPr",properties);
        Element fill=el(doc,PIC,"pic:blipFill",picture);Element blip=el(doc,A,"a:blip",fill);blip.setAttributeNS(R,"r:embed",relation);Element stretch=el(doc,A,"a:stretch",fill);el(doc,A,"a:fillRect",stretch);
        Element shape=el(doc,PIC,"pic:spPr",picture);Element transform=el(doc,A,"a:xfrm",shape);el(doc,A,"a:off",transform,"x","0","y","0");el(doc,A,"a:ext",transform,"cx",String.valueOf(width),"cy",String.valueOf(height));Element geometry=el(doc,A,"a:prstGeom",shape,"prst","rect");el(doc,A,"a:avLst",geometry);return drawing;
    }
    private static final class Archive{
        final Map<String,byte[]> entries=new LinkedHashMap<>();final Map<String,Long> times=new HashMap<>();final Map<String,Document> documents=new HashMap<>();final Set<String> changed=new LinkedHashSet<>();int nextId=1000;
        Archive(byte[] input)throws Exception{try(var zip=new ZipInputStream(new ByteArrayInputStream(input))){for(var e=zip.getNextEntry();e!=null;e=zip.getNextEntry()){entries.put(e.getName(),zip.readAllBytes());times.put(e.getName(),e.getTime());}}
            for(String part:documentParts()){var nodes=doc(part).getElementsByTagNameNS(WP,"docPr");for(int i=0;i<nodes.getLength();i++)try{nextId=Math.max(nextId,Integer.parseInt(((Element)nodes.item(i)).getAttribute("id"))+1);}catch(NumberFormatException ignored){}}
        }
        List<String> documentParts(){return entries.keySet().stream().filter(s->s.matches("word/(document|header\\d*|footer\\d*)\\.xml")).toList();}
        Document doc(String part){return documents.computeIfAbsent(part,key->{try{var factory=DocumentBuilderFactory.newInstance();factory.setNamespaceAware(true);factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl",true);factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD,"");factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA,"");return factory.newDocumentBuilder().parse(new ByteArrayInputStream(entries.get(key)));}catch(Exception e){throw new MarkerTemplateValidationException("Không đọc được XML: "+key);}});}
        String relationship(String part,String type,String target,boolean external){String path=part.substring(0,part.lastIndexOf('/')+1)+"_rels/"+part.substring(part.lastIndexOf('/')+1)+".rels";
            if(!entries.containsKey(path)){entries.put(path,("<Relationships xmlns=\""+REL+"\"/>").getBytes(java.nio.charset.StandardCharsets.UTF_8));}
            Document doc=doc(path);String id;do{id="rIdMarker"+nextId++;}while(hasRelationship(doc,id));
            Element rel=doc.createElementNS(REL,"Relationship");rel.setAttribute("Id",id);rel.setAttribute("Type",type);rel.setAttribute("Target",target);if(external)rel.setAttribute("TargetMode","External");doc.getDocumentElement().appendChild(rel);changed.add(path);return id;
        }
        boolean hasRelationship(Document doc,String id){var nodes=doc.getElementsByTagNameNS(REL,"Relationship");for(int i=0;i<nodes.getLength();i++)if(((Element)nodes.item(i)).getAttribute("Id").equals(id))return true;return false;}
        void imageType(String extension){Document doc=doc("[Content_Types].xml");var defaults=doc.getElementsByTagNameNS(CT,"Default");for(int i=0;i<defaults.getLength();i++)if(((Element)defaults.item(i)).getAttribute("Extension").equals(extension))return;
            Element type=doc.createElementNS(CT,"Default");type.setAttribute("Extension",extension);type.setAttribute("ContentType","image/"+extension);doc.getDocumentElement().appendChild(type);changed.add("[Content_Types].xml");}
        void refreshDrawingIds(Element row){var nodes=row.getElementsByTagNameNS(WP,"docPr");for(int i=0;i<nodes.getLength();i++)((Element)nodes.item(i)).setAttribute("id",String.valueOf(nextId++));}
        byte[] write()throws Exception{var factory=TransformerFactory.newInstance();factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD,"");factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_STYLESHEET,"");for(String part:changed){var buffer=new ByteArrayOutputStream();var transformer=factory.newTransformer();transformer.setOutputProperty(OutputKeys.ENCODING,"UTF-8");transformer.transform(new DOMSource(doc(part)),new StreamResult(buffer));entries.put(part,buffer.toByteArray());}
            var buffer=new ByteArrayOutputStream();try(var zip=new ZipOutputStream(buffer)){for(var entry:entries.entrySet()){var target=new ZipEntry(entry.getKey());if(times.containsKey(entry.getKey()))target.setTime(times.get(entry.getKey()));zip.putNextEntry(target);zip.write(entry.getValue());zip.closeEntry();}}return buffer.toByteArray();}
    }
    private static void fail(String message){throw new MarkerTemplateValidationException(message);}
}
