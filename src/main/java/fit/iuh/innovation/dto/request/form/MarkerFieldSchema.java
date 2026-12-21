package fit.iuh.innovation.dto.request.form;

import java.util.List;

/** JSON contract shared with template-marker-schema.v1.json and frontend FieldSchema. */
@com.fasterxml.jackson.annotation.JsonInclude(
        com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
public record MarkerFieldSchema(
        String name,
        String label,
        String type,
        Boolean required,
        List<String> options,
        List<String> optionKeys,
        List<MarkerFieldSchema> columns,
        String pattern,
        String format,
        Signature signature,
        Double confidence,
        TextStyle textStyle,
        /**
         * Where the form takes a default value from: user_data, innovation_data, academic_year,
         * current_date.
         */
        String smartType,
        /** Which attribute of the user / innovation (user_data, innovation_data). */
        String userFieldKey,
        Boolean repeatable,
        String placeholder,
        FieldSource source,
        /** Bounds of a number / currency value (inclusive). */
        Double min,
        Double max,
        /**
         * Validation preset picked in the editor (UI label only; the rule itself is type + pattern
         * + options + min/max).
         */
        String preset,
        /** Signature fields: who signs and at which step of the template's signing flow. */
        Signer signer,
        /** Read-only value computed from other fields (tổng điểm, mức đã chọn). */
        Compute compute,
        /**
         * Filled by the signer of this step of the signing flow (cột BGH chấm…), not by the person
         * who sends it.
         */
        Integer fillStep,
        /** Mục của văn bản (vd. "I. Thông tin chung") để form nhập chia thẻ; chỉ dùng hiển thị. */
        String section) {
    public MarkerFieldSchema(
            String name,
            String label,
            String type,
            Boolean required,
            List<String> options,
            List<String> optionKeys,
            List<MarkerFieldSchema> columns,
            String pattern,
            String format,
            Signature signature,
            Double confidence,
            TextStyle textStyle,
            String smartType,
            String userFieldKey,
            Boolean repeatable,
            String placeholder,
            FieldSource source,
            Double min,
            Double max,
            String preset,
            Signer signer,
            Compute compute,
            Integer fillStep) {
        this(
                name,
                label,
                type,
                required,
                options,
                optionKeys,
                columns,
                pattern,
                format,
                signature,
                confidence,
                textStyle,
                smartType,
                userFieldKey,
                repeatable,
                placeholder,
                source,
                min,
                max,
                preset,
                signer,
                compute,
                fillStep,
                null);
    }

    public MarkerFieldSchema(
            String name,
            String label,
            String type,
            Boolean required,
            List<String> options,
            List<String> optionKeys,
            List<MarkerFieldSchema> columns,
            String pattern,
            String format,
            Signature signature,
            Double confidence,
            TextStyle textStyle,
            String smartType,
            String userFieldKey,
            Boolean repeatable,
            String placeholder,
            FieldSource source,
            Double min,
            Double max,
            String preset,
            Signer signer) {
        this(
                name,
                label,
                type,
                required,
                options,
                optionKeys,
                columns,
                pattern,
                format,
                signature,
                confidence,
                textStyle,
                smartType,
                userFieldKey,
                repeatable,
                placeholder,
                source,
                min,
                max,
                preset,
                signer,
                null,
                null,
                null);
    }

    public MarkerFieldSchema(
            String name,
            String label,
            String type,
            Boolean required,
            List<String> options,
            List<String> optionKeys,
            List<MarkerFieldSchema> columns,
            String pattern,
            String format,
            Signature signature,
            Double confidence,
            TextStyle textStyle,
            String smartType,
            String userFieldKey,
            Boolean repeatable,
            String placeholder,
            FieldSource source) {
        this(
                name,
                label,
                type,
                required,
                options,
                optionKeys,
                columns,
                pattern,
                format,
                signature,
                confidence,
                textStyle,
                smartType,
                userFieldKey,
                repeatable,
                placeholder,
                source,
                null,
                null,
                null,
                null);
    }

    public MarkerFieldSchema(
            String name,
            String label,
            String type,
            Boolean required,
            List<String> options,
            List<String> optionKeys,
            List<MarkerFieldSchema> columns,
            String pattern,
            String format,
            Signature signature,
            Double confidence,
            TextStyle textStyle,
            String smartType,
            String userFieldKey,
            Boolean repeatable,
            String placeholder) {
        this(
                name,
                label,
                type,
                required,
                options,
                optionKeys,
                columns,
                pattern,
                format,
                signature,
                confidence,
                textStyle,
                smartType,
                userFieldKey,
                repeatable,
                placeholder,
                null);
    }

    public MarkerFieldSchema(
            String name,
            String label,
            String type,
            Boolean required,
            List<String> options,
            List<String> optionKeys,
            List<MarkerFieldSchema> columns,
            String pattern,
            String format,
            Signature signature,
            Double confidence,
            TextStyle textStyle,
            String smartType,
            String userFieldKey,
            Boolean repeatable) {
        this(
                name,
                label,
                type,
                required,
                options,
                optionKeys,
                columns,
                pattern,
                format,
                signature,
                confidence,
                textStyle,
                smartType,
                userFieldKey,
                repeatable,
                null);
    }

    public MarkerFieldSchema(
            String name,
            String label,
            String type,
            Boolean required,
            List<String> options,
            List<String> optionKeys,
            List<MarkerFieldSchema> columns,
            String pattern,
            String format,
            Signature signature,
            Double confidence,
            TextStyle textStyle,
            String smartType,
            String userFieldKey) {
        this(
                name,
                label,
                type,
                required,
                options,
                optionKeys,
                columns,
                pattern,
                format,
                signature,
                confidence,
                textStyle,
                smartType,
                userFieldKey,
                null);
    }

    public MarkerFieldSchema(
            String name,
            String label,
            String type,
            Boolean required,
            List<String> options,
            List<String> optionKeys,
            List<MarkerFieldSchema> columns,
            String pattern,
            String format,
            Signature signature,
            Double confidence,
            TextStyle textStyle) {
        this(
                name,
                label,
                type,
                required,
                options,
                optionKeys,
                columns,
                pattern,
                format,
                signature,
                confidence,
                textStyle,
                null,
                null);
    }

    public MarkerFieldSchema(
            String name,
            String label,
            String type,
            Boolean required,
            List<String> options,
            List<String> optionKeys,
            List<MarkerFieldSchema> columns,
            String pattern,
            String format,
            Signature signature,
            Double confidence) {
        this(
                name,
                label,
                type,
                required,
                options,
                optionKeys,
                columns,
                pattern,
                format,
                signature,
                confidence,
                null);
    }

    @com.fasterxml.jackson.annotation.JsonInclude(
            com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
    public record Signature(Double widthPt, String align) {}

    /**
     * kind: CREATOR (người lập), SUBJECT (người được đánh giá), MEETING_SECRETARY (thư ký họp),
     * UNIT_ROLE (role trong đơn vị của văn bản), SCHOOL_ROLE (role cấp trường), PICK (người gửi
     * chọn). Cùng step = ký song song.
     */
    /**
     * op "sum": tổng các trường `of`; op "pick": chỉ một trong `of` được điền (chọn 1 mức) và giá
     * trị là trường đó.
     */
    @com.fasterxml.jackson.annotation.JsonInclude(
            com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
    public record Compute(String op, List<String> of) {}

    @com.fasterxml.jackson.annotation.JsonInclude(
            com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
    public record Signer(String kind, String role, Integer step) {}

    @com.fasterxml.jackson.annotation.JsonInclude(
            com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
    public record TextStyle(Integer fontSizePt, Double lineSpacing) {}
}
