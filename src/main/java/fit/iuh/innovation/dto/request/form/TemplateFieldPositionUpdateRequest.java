package fit.iuh.innovation.dto.request.form;

import fit.iuh.innovation.entity.enums.TemplateFieldDataType;

public class TemplateFieldPositionUpdateRequest {
    private Integer paragraphIndex;
    private Integer runIndex;
    private Integer startOffset;
    private Integer endOffset;
    private Integer tableIndex;
    private Integer tableRowIndex;
    private TemplateFieldDataType dataType;

    public TemplateFieldPositionUpdateRequest() {
    }

    public TemplateFieldPositionUpdateRequest(Integer paragraphIndex, Integer runIndex, Integer startOffset, Integer endOffset, Integer tableIndex, Integer tableRowIndex) {
        this.paragraphIndex = paragraphIndex;
        this.runIndex = runIndex;
        this.startOffset = startOffset;
        this.endOffset = endOffset;
        this.tableIndex = tableIndex;
        this.tableRowIndex = tableRowIndex;
    }

    public Integer getParagraphIndex() {
        return paragraphIndex;
    }

    public void setParagraphIndex(Integer paragraphIndex) {
        this.paragraphIndex = paragraphIndex;
    }

    public Integer getRunIndex() {
        return runIndex;
    }

    public void setRunIndex(Integer runIndex) {
        this.runIndex = runIndex;
    }

    public Integer getStartOffset() {
        return startOffset;
    }

    public void setStartOffset(Integer startOffset) {
        this.startOffset = startOffset;
    }

    public Integer getEndOffset() {
        return endOffset;
    }

    public void setEndOffset(Integer endOffset) {
        this.endOffset = endOffset;
    }

    public Integer getTableIndex() {
        return tableIndex;
    }

    public void setTableIndex(Integer tableIndex) {
        this.tableIndex = tableIndex;
    }

    public Integer getTableRowIndex() {
        return tableRowIndex;
    }

    public void setTableRowIndex(Integer tableRowIndex) {
        this.tableRowIndex = tableRowIndex;
    }

    private String tableColumns;

    public String getTableColumns() {
        return tableColumns;
    }

    public void setTableColumns(String tableColumns) {
        this.tableColumns = tableColumns;
    }

    public TemplateFieldDataType getDataType() {
        return dataType;
    }

    public void setDataType(TemplateFieldDataType dataType) {
        this.dataType = dataType;
    }
}
