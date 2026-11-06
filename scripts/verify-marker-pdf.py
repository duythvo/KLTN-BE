"""Optional PDF geometry check after verify-marker-libreoffice.ps1.

Install PyMuPDF locally with: python -m pip install --target target/marker-pdf-tools pymupdf
"""
import json
import sys
from pathlib import Path

root = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(root / "target/marker-pdf-tools"))
import pymupdf  # noqa: E402

directory = root / "target/marker-libreoffice"
results = []
for name in ("baseline", "expanded", "mau02-filled", "browser-output"):
    with pymupdf.open(directory / f"{name}.pdf") as document:
        images = [
            {"page": page.number + 1, "box": block["bbox"]}
            for page in document
            for block in page.get_text("dict")["blocks"]
            if block["type"] == 1
        ]
        assert len(images) == 2, (name, images)
        assert images[0]["page"] == images[1]["page"], (name, images)
        assert abs(images[0]["box"][0] - images[1]["box"][0]) > 50, (name, images)
        results.append({"file": name, "pages": len(document), "images": images})
        if name == "browser-output":
            document[0].get_pixmap(matrix=pymupdf.Matrix(1.3, 1.3)).save(directory / "browser-header.png")
            document[images[0]["page"] - 1].get_pixmap(matrix=pymupdf.Matrix(1.3, 1.3)).save(directory / "browser-signatures.png")
        print("PASS LibreOffice PDF", name, "signature page", images[0]["page"])
assert results[1]["images"][0]["page"] > results[0]["images"][0]["page"]
(directory / "verification.json").write_text(json.dumps(results, indent=2), encoding="utf-8")
if (directory / "original.pdf").exists():
    with pymupdf.open(directory / "original.pdf") as original, pymupdf.open(directory / "browser-output.pdf") as output:
        def header_lines(page):
            return [
                {"box": line["bbox"], "spans": [(span["text"], span["font"], span["size"], span["flags"]) for span in line["spans"]]}
                for block in page.get_text("dict")["blocks"]
                for line in block.get("lines", []) if line["bbox"][1] < 150
            ]
        source_lines, filled_lines = header_lines(original[0]), header_lines(output[0])
        assert len(source_lines) == len(filled_lines), "Header wrapping changed"
        for source_line, filled_line in zip(source_lines, filled_lines):
            source_text = "".join(span[0] for span in source_line["spans"])
            if source_text.startswith("KHOA/VI\u1ec6N"):
                # New-upload digitization intentionally removes this handwritten blank.
                # Its shorter centered line can move horizontally; font and baseline cannot.
                expected = [(text.rstrip("\u2026"), font, size, flags) for text, font, size, flags in source_line["spans"]]
                assert filled_line["spans"] == expected, (source_line, filled_line)
                assert source_line["box"][1::2] == filled_line["box"][1::2]
            else:
                assert source_line == filled_line, "Unchanged header text, font or position moved"
    print("PASS LibreOffice: stable header text/fonts/geometry match; writing blank removed with label and baseline preserved")

slots_pdf = directory / "digitized-slots-filled.pdf"
if slots_pdf.exists():
    with pymupdf.open(slots_pdf) as document:
        assert len(document) == 1
        page = document[0]
        blocks = page.get_text("dict")["blocks"]
        images = [block["bbox"] for block in blocks if block["type"] == 1]
        spans = [span for block in blocks for line in block.get("lines", []) for span in line["spans"]]
        def find_span(text):
            return next(span for span in spans if text in span["text"])
        assert len(images) == 1
        left_name = find_span("Nguy\u1ec5n V\u0103n A")
        right_name = find_span("Tr\u1ea7n V\u0103n B")
        attachment = find_span(".docx")
        assert images[0][2] < right_name["bbox"][0], "Signature crossed into the other column"
        assert images[0][3] < left_name["bbox"][1], "Signature overlaps the person's name"
        assert attachment["bbox"][3] < right_name["bbox"][1], "Attachment overlaps the person's name"
        assert attachment["bbox"][0] > images[0][2], "Attachment crossed into the signature column"
        assert attachment["size"] == 13 and attachment["font"].startswith("TimesNewRoman")
        # Hyperlink relationships are asserted in DOCX/Word checks. This PDF pass
        # verifies layout; Writer's PDF conversion may omit external annotations.
        assert "{{" not in page.get_text()
        page.get_pixmap(matrix=pymupdf.Matrix(1.3, 1.3)).save(directory / "digitized-slots.png")
    print("PASS LibreOffice reserved slots: signature/file in separate columns, neither overlaps names, 13pt attachment label")

text_pdf = directory / "administrative-text.pdf"
if text_pdf.exists():
    with pymupdf.open(text_pdf) as document:
        spans = [span for page in document for block in page.get_text("dict")["blocks"] for line in block.get("lines", []) for span in line["spans"]]
        values = [span for span in spans if not span["text"].startswith("Prefix") and span["text"] != " tail"]
        assert values and all(span["font"].startswith("TimesNewRoman") and span["size"] == 13 for span in values)
        assert any(span["text"] == "Prefix " and span["size"] == 10 for span in spans)
        assert any(span["text"] == " tail" and span["size"] == 9 for span in spans)
    print("PASS LibreOffice administrative text: 13pt Times New Roman values, original prefix/suffix sizes preserved")
