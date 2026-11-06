$ErrorActionPreference = 'Stop'
$layoutDirectory = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '../target/signature-layout'))
$wordLayout = New-Object -ComObject Word.Application
$wordLayout.Visible = $false
$wordLayout.DisplayAlerts = 0
$pageResults = @{}
try {
    foreach ($sampleName in @('baseline', 'expanded')) {
        $samplePath = Join-Path $layoutDirectory ($sampleName + '.docx')
        $layoutDocument = $wordLayout.Documents.Open($samplePath, $false, $true)
        try {
            $layoutDocument.Repaginate()
            $signatures = @($layoutDocument.Shapes | Where-Object { $_.Name -like 'Drawing*' })
            if ($signatures.Count -ne 2) { throw "$sampleName must contain two floating signatures; got $($signatures.Count)" }
            $pages = @()
            foreach ($signature in $signatures) {
                if ([Math]::Abs($signature.Width - 145.5) -gt 0.1 -or [Math]::Abs($signature.Height - 93) -gt 0.1) {
                    throw "$sampleName has incorrect pixel-to-point signature dimensions"
                }
                if (-not $signature.Anchor.Information(12)) { throw "$sampleName signature must stay anchored inside its table cell" }
                $pages += $signature.Anchor.Information(3)
                $pageX = $signature.Left
                if ($signature.RelativeHorizontalPosition -eq 2) { $pageX += $signature.Anchor.Information(5) }
                if ($pageX -lt 0 -or ($pageX + $signature.Width) -gt $layoutDocument.PageSetup.PageWidth) {
                    throw "$sampleName signature is outside the Word page at X=$pageX"
                }
            }
            if ($pages[0] -ne $pages[1]) { throw "$sampleName signatures must be on the same page" }
            $pageResults[$sampleName] = $pages[0]
            Write-Output "$sampleName signatures: page $($pages[0]), 145.5 x 93 pt"
        } finally { $layoutDocument.Close([ref]0) }
    }
    if ($pageResults['expanded'] -le $pageResults['baseline']) { throw 'Expanded content must move both signatures onto a later page' }
    $numberingPath = Join-Path $layoutDirectory 'numbering.docx'
    if (Test-Path -LiteralPath $numberingPath) {
        $numberingDocument = $wordLayout.Documents.Open($numberingPath, $false, $true)
        try {
            $numberingDocument.Repaginate()
            $titleFound = $false
            foreach ($paragraph in $numberingDocument.Paragraphs) {
                if ($paragraph.Range.Text.StartsWith("T$([char]0x00EA)n s$([char]0x00E1)ng ki$([char]0x1EBF)n:")) {
                    $titleFound = $true
                    $lines = $paragraph.Range.ComputeStatistics(1)
                    if ($lines -gt 1) { throw "Numbered title still wraps unexpectedly into $lines lines" }
                    Write-Output 'PASS: downloaded numbered title fits on one line after leader repair.'
                }
            }
            if (-not $titleFound) { throw 'Downloaded title paragraph was not found for verification' }
        } finally { $numberingDocument.Close([ref]0) }
    }
    $editedPath = Join-Path $layoutDirectory 'edited-layout.docx'
    if (Test-Path -LiteralPath $editedPath) {
        $editedDocument = $wordLayout.Documents.Open($editedPath, $false, $true)
        try {
            $editedDocument.Repaginate()
            $leftCell = $editedDocument.Tables.Item(1).Cell(1, 1)
            $picture = $editedDocument.InlineShapes.Item(1)
            $note = $leftCell.Range.Paragraphs.Item(3)
            if ($picture.Range.Start -ge $note.Range.Start) { throw 'Inline image moved after the note from its saved editor slot' }
            $floatingPicture = @($editedDocument.Shapes | Where-Object { $_.Name -like 'Drawing*' })[0]
            if ([Math]::Abs($floatingPicture.Anchor.ParagraphFormat.SpaceAfter - 12) -gt 0.1) {
                throw 'Floating image changed the caption spacing from the saved editor layout'
            }
            Write-Output 'PASS: saved inline image precedes its note; floating caption spacing remains 12 pt.'
        } finally { $editedDocument.Close([ref]0) }
    }
    Write-Output 'PASS: Microsoft Word preserves cell anchors and dimensions; both signatures follow expanded content.'
} finally { $wordLayout.Quit([ref]0) }
