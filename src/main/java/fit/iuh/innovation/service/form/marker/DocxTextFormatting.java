package fit.iuh.innovation.service.form.marker;

import fit.iuh.innovation.dto.request.form.MarkerFieldSchema;
import org.w3c.dom.*;
import java.util.*;

/** Administrative typography applies only to value runs; labels/tables/sections stay intact. */
final class DocxTextFormatting {
    private static final String W=DocxMarkerInspector.W;
    private static final List<String> RUN_ORDER=List.of("rStyle","rFonts","b","bCs","i","iCs","caps","smallCaps","strike","dstrike","outline","shadow","emboss","imprint","noProof","snapToGrid","vanish","webHidden","color","spacing","w","kern","position","sz","szCs","highlight","u","effect","bdr","shd","fitText","vertAlign","rtl","cs","em","lang","eastAsianLayout","specVanish","oMath","rPrChange");
    private static final List<String> PARA_ORDER=List.of("pStyle","keepNext","keepLines","pageBreakBefore","framePr","widowControl","numPr","suppressLineNumbers","pBdr","shd","tabs","suppressAutoHyphens","kinsoku","wordWrap","overflowPunct","topLinePunct","autoSpaceDE","autoSpaceDN","bidi","adjustRightInd","snapToGrid","spacing","ind","contextualSpacing","mirrorIndents","suppressOverlap","jc","textDirection","textAlignment","textboxTightWrap","outlineLvl","divId","cnfStyle","rPr","sectPr","pPrChange");
    private DocxTextFormatting() {}
    static Element child(Element parent,String name){for(Node n=parent.getFirstChild();n!=null;n=n.getNextSibling())if(n instanceof Element e&&W.equals(e.getNamespaceURI())&&name.equals(e.getLocalName()))return e;return null;}
    private static Element property(Element parent,String name,List<String> order){
        var existing=child(parent,name);if(existing!=null)return existing;
        var value=parent.getOwnerDocument().createElementNS(W,"w:"+name);int index=order.indexOf(name);Node before=null;
        for(Node n=parent.getFirstChild();n!=null;n=n.getNextSibling())if(n instanceof Element e&&order.indexOf(e.getLocalName())>index){before=e;break;}
        parent.insertBefore(value,before);return value;
    }
    static void apply(Element run,Element paragraph,MarkerFieldSchema.TextStyle style,String value){
        if(style==null)return;
        Element properties=child(run,"rPr");if(properties==null){properties=run.getOwnerDocument().createElementNS(W,"w:rPr");run.insertBefore(properties,run.getFirstChild());}
        Element fonts=property(properties,"rFonts",RUN_ORDER);
        for(String name:List.of("asciiTheme","hAnsiTheme","eastAsiaTheme","cstheme","csTheme"))fonts.removeAttributeNS(W,name);
        for(String name:List.of("ascii","hAnsi","eastAsia","cs"))fonts.setAttributeNS(W,"w:"+name,"Times New Roman");
        String size=String.valueOf((style.fontSizePt()==null?13:style.fontSizePt())*2);
        property(properties,"sz",RUN_ORDER).setAttributeNS(W,"w:val",size);property(properties,"szCs",RUN_ORDER).setAttributeNS(W,"w:val",size);
        if(!"document".equals(paragraph.getOwnerDocument().getDocumentElement().getLocalName()))return;
        Element ppr=child(paragraph,"pPr");if(ppr==null){ppr=paragraph.getOwnerDocument().createElementNS(W,"w:pPr");paragraph.insertBefore(ppr,paragraph.getFirstChild());}
        Element spacing=property(ppr,"spacing",PARA_ORDER);
        // Reserved signature/file slots retain their minimum vertical space. Default 1.5 line spacing (360)
        if(!"atLeast".equals(spacing.getAttributeNS(W,"lineRule"))){spacing.setAttributeNS(W,"w:line",String.valueOf(Math.round(240*(style.lineSpacing()==null?1.5:style.lineSpacing()))));spacing.setAttributeNS(W,"w:lineRule","auto");}
        Element align=child(ppr,"jc"),paragraphStyle=child(ppr,"pStyle");
        String alignment=align==null?"":align.getAttributeNS(W,"val"),styleName=paragraphStyle==null?"":paragraphStyle.getAttributeNS(W,"val").toLowerCase(Locale.ROOT);
        if(value.length()>=60&&!Set.of("center","right").contains(alignment)&&!styleName.matches(".*(heading|title).*"))property(ppr,"jc",PARA_ORDER).setAttributeNS(W,"w:val","both");
    }
    static void isolateAndApply(Element paragraph,List<Element> filled,MarkerFieldSchema.TextStyle style,String value){
        if(style==null||filled.isEmpty())return;
        Element original=(Element)filled.getFirst().getParentNode();
        if(!"r".equals(original.getLocalName()))throw new IllegalArgumentException("Value must be in a Word run");
        Element valueRun=paragraph.getOwnerDocument().createElementNS(W,"w:r"),tail=paragraph.getOwnerDocument().createElementNS(W,"w:r");
        Element sourceProperties=child(original,"rPr");if(sourceProperties!=null){valueRun.appendChild(sourceProperties.cloneNode(true));tail.appendChild(sourceProperties.cloneNode(true));}
        Node suffix=filled.getLast().getNextSibling();
        while(suffix!=null){Node next=suffix.getNextSibling();tail.appendChild(suffix);suffix=next;}
        for(Element node:filled)valueRun.appendChild(node);
        original.getParentNode().insertBefore(valueRun,original.getNextSibling());
        if(tail.getChildNodes().getLength()>(sourceProperties==null?0:1))original.getParentNode().insertBefore(tail,valueRun.getNextSibling());
        apply(valueRun,paragraph,style,value);
    }
}
