package fit.iuh.innovation.dto.request.form;

import java.util.List;

/** JSON contract shared with template-marker-schema.v1.json and frontend FieldSchema. */
@com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
public record MarkerFieldSchema(
        String name, String label, String type, Boolean required, List<String> options,
        List<String> optionKeys, List<MarkerFieldSchema> columns, String pattern, String format,
        Signature signature, Double confidence, TextStyle textStyle) {
    public MarkerFieldSchema(String name,String label,String type,Boolean required,List<String> options,List<String> optionKeys,
            List<MarkerFieldSchema> columns,String pattern,String format,Signature signature,Double confidence) {
        this(name,label,type,required,options,optionKeys,columns,pattern,format,signature,confidence,null);
    }
    @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
    public record Signature(Double widthPt, String align) {}
    @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
    public record TextStyle(Integer fontSizePt,Double lineSpacing) {}
}
