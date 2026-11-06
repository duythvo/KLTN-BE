$ErrorActionPreference = 'Stop'
$markerDirectory = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '../target/marker-fill'))
$markerWord = New-Object -ComObject Word.Application
$markerWord.Visible = $false
$markerWord.DisplayAlerts = 0
$markerResults = @()
try {
    $markerReferencePath = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '../src/test/resources/docx-marker/mau02/original.docx'))
    $markerReferenceDocument = $markerWord.Documents.Open($markerReferencePath, $false, $true)
    try {
        $markerHeaderLines = $markerReferenceDocument.Tables.Item(1).Range.ComputeStatistics(1)
        $markerHeaderWidths = @(1,2 | ForEach-Object { $markerReferenceDocument.Tables.Item(1).Rows.Item(1).Cells.Item($_).Width })
    } finally { $markerReferenceDocument.Close([ref]0) }
    foreach ($markerName in @('baseline', 'expanded', 'mau02-filled', 'browser-output')) {
        $markerPath = Join-Path $markerDirectory "$markerName.docx"
        if (-not (Test-Path -LiteralPath $markerPath)) { throw "Missing $markerPath. Run DocxFillServiceTest and MarkerWorkflowBrowserTest first." }
        $markerDocument = $markerWord.Documents.Open($markerPath, $false, $true)
        try {
            $markerDocument.Repaginate()
            if ($markerName -in @('mau02-filled', 'browser-output')) {
                if ($markerDocument.Tables.Item(1).Range.ComputeStatistics(1) -ne $markerHeaderLines) { throw "$markerName changed wrapping in the document header" }
                foreach ($markerColumn in @(1,2)) {
                    if ([Math]::Abs($markerDocument.Tables.Item(1).Rows.Item(1).Cells.Item($markerColumn).Width - $markerHeaderWidths[$markerColumn-1]) -gt 0.1) { throw "$markerName changed a header column width" }
                }
            }
            if ($markerDocument.InlineShapes.Count -ne 2) { throw "$markerName must have exactly two inline signatures" }
            $markerPages = @()
            $markerColumns = @()
            foreach ($markerShape in $markerDocument.InlineShapes) {
                if (-not $markerShape.Range.Information(12)) { throw "$markerName has a signature outside its table cell" }
                $markerPages += $markerShape.Range.Information(3)
                $markerColumns += $markerShape.Range.Cells.Item(1).ColumnIndex
            }
            if (($markerColumns | Sort-Object -Unique).Count -ne 2) { throw "$markerName signatures overlap in one cell" }
            if ($markerPages[0] -ne $markerPages[1]) { throw "$markerName signatures are on different pages" }
            $markerResults += [pscustomobject]@{file=$markerName; opened=$true; signaturePages=$markerPages; columns=$markerColumns; pages=$markerDocument.ComputeStatistics(2)}
            Write-Output "PASS Word $markerName : two inline signatures in separate cells, page $($markerPages[0])"
        } finally { $markerDocument.Close([ref]0) }
    }
    $markerSlotPath = Join-Path $markerDirectory 'digitized-slots-filled.docx'
    if (Test-Path -LiteralPath $markerSlotPath) {
        $markerDocument = $markerWord.Documents.Open($markerSlotPath, $false, $true)
        try {
            $markerDocument.Repaginate()
            if ($markerDocument.InlineShapes.Count -ne 1) { throw 'Reserved-slot output must contain one inline signature' }
            if ($markerDocument.InlineShapes.Item(1).Range.Cells.Item(1).ColumnIndex -ne 1) { throw 'Signature moved outside the left slot' }
            if ($markerDocument.Hyperlinks.Count -ne 1 -or $markerDocument.Hyperlinks.Item(1).Range.Cells.Item(1).ColumnIndex -ne 2) { throw 'Attachment moved outside the right slot' }
            foreach ($markerColumn in @(1,2)) {
                $markerCell = $markerDocument.Tables.Item(1).Rows.Item(1).Cells.Item($markerColumn)
                if ($markerCell.Range.Paragraphs.Count -ne 4) { throw 'Reserved-slot output changed the title/slot/name paragraph structure' }
                if ([Math]::Abs($markerCell.Width - 225) -gt 0.1) { throw 'Reserved-slot output changed a column width' }
            }
            Write-Output 'PASS Word reserved slots: inline signature left, attachment right, four paragraphs per cell, original column widths'
        } finally { $markerDocument.Close([ref]0) }
    }
    $markerTextPath = Join-Path $markerDirectory 'administrative-text.docx'
    if (Test-Path -LiteralPath $markerTextPath) {
        $markerDocument = $markerWord.Documents.Open($markerTextPath, $false, $true)
        try {
            $markerRange = $markerDocument.Range(7,8)
            if ($markerRange.Font.Name -ne 'Times New Roman' -or $markerRange.Font.Size -ne 13) { throw 'Filled text must use Times New Roman 13pt in Word' }
            if ($markerDocument.Range(0,1).Font.Size -ne 10) { throw 'Original label font size changed' }
            Write-Output 'PASS Word administrative text: Times New Roman 13pt value, original label size retained'
        } finally { $markerDocument.Close([ref]0) }
    }
} finally { $markerWord.Quit([ref]0) }
$markerBaseline = ($markerResults | Where-Object file -eq 'baseline').signaturePages[0]
$markerExpanded = ($markerResults | Where-Object file -eq 'expanded').signaturePages[0]
if ($markerExpanded -le $markerBaseline) { throw 'Signatures must move down with the expanded text above them' }
$markerResults | ConvertTo-Json -Depth 4 | Set-Content -LiteralPath (Join-Path $markerDirectory 'word-verification.json') -Encoding UTF8
