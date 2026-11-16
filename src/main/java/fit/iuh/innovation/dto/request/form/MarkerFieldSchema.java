package fit.iuh.innovation.dto.request.form;

import java.util.List;

/** JSON contract shared with template-marker-schema.v1.json and frontend FieldSchema. */
@com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
public record MarkerFieldSchema(
        String name, String label, String type, Boolean required, List<String> options,
        List<String> optionKeys, List<MarkerFieldSchema> columns, String pattern, String format,
        Signature signature, Double confidence, TextStyle textStyle,
        /** Where the form takes a default value from: user_data, innovation_data, academic_year, current_date. */
        String smartType,
        /** Which attribute of the user / innovation (user_data, innovation_data). */
        String userFieldKey, Boolean repeatable, String placeholder, FieldSource source) {
    public MarkerFieldSchema(String name,String label,String type,Boolean required,List<String> options,List<String> optionKeys,
            List<MarkerFieldSchema> columns,String pattern,String format,Signature signature,Double confidence,TextStyle textStyle,
            String smartType,String userFieldKey,Boolean repeatable,String placeholder) {
        this(name,label,type,required,options,optionKeys,columns,pattern,format,signature,confidence,textStyle,smartType,userFieldKey,repeatable,placeholder,null);
    }
    public MarkerFieldSchema(String name,String label,String type,Boolean required,List<String> options,List<String> optionKeys,
            List<MarkerFieldSchema> columns,String pattern,String format,Signature signature,Double confidence,TextStyle textStyle,
            String smartType,String userFieldKey,Boolean repeatable) {
        this(name,label,type,required,options,optionKeys,columns,pattern,format,signature,confidence,textStyle,smartType,userFieldKey,repeatable,null);
    }
    public MarkerFieldSchema(String name,String label,String type,Boolean required,List<String> options,List<String> optionKeys,
            List<MarkerFieldSchema> columns,String pattern,String format,Signature signature,Double confidence,TextStyle textStyle,
            String smartType,String userFieldKey) {
        this(name,label,type,required,options,optionKeys,columns,pattern,format,signature,confidence,textStyle,smartType,userFieldKey,null);
    }
    public MarkerFieldSchema(String name,String label,String type,Boolean required,List<String> options,List<String> optionKeys,
            List<MarkerFieldSchema> columns,String pattern,String format,Signature signature,Double confidence,TextStyle textStyle) {
        this(name,label,type,required,options,optionKeys,columns,pattern,format,signature,confidence,textStyle,null,null);
    }
    public MarkerFieldSchema(String name,String label,String type,Boolean required,List<String> options,List<String> optionKeys,
            List<MarkerFieldSchema> columns,String pattern,String format,Signature signature,Double confidence) {
        this(name,label,type,required,options,optionKeys,columns,pattern,format,signature,confidence,null);
    }
    @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
    public record Signature(Double widthPt, String align) {}
    @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
    public record TextStyle(Integer fontSizePt,Double lineSpacing) {}
}
