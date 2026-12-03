"""Regenerate the team's original DOCX demonstration using only Python's standard library."""
from pathlib import Path
from xml.sax.saxutils import escape
from zipfile import ZipFile, ZipInfo, ZIP_DEFLATED

root = Path(__file__).resolve().parents[1]
lines = [
    "문서를 내 방식으로 읽기",
    "화면 아래의 찾기를 눌러 이 문서에서 원하는 단어를 찾아보세요.",
    "수정하고 싶은 문단을 누르세요. 내용을 바꾼 뒤 적용을 누르면 읽기 화면으로 돌아옵니다.",
    "도구에서 글자 크기를 바꿀 수 있습니다.",
    "복사본 저장을 누르고 위치를 고르세요. 이 예제도 직접 편집해서 저장할 수 있습니다.",
]
word = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"
paragraphs = "".join("<w:p><w:r><w:t>"+escape(t)+"</w:t></w:r></w:p>" for t in lines)
parts = {
    "[Content_Types].xml": '<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/></Types>',
    "_rels/.rels": '<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/></Relationships>',
    "word/document.xml": '<w:document xmlns:w="'+word+'"><w:body>'+paragraphs+'<w:sectPr/></w:body></w:document>',
}
with ZipFile(root / "app/src/main/assets/guide.docx", "w") as out:
    for path, content in parts.items():
        info = ZipInfo(path, (2026, 1, 1, 0, 0, 0))
        out.writestr(info, content.encode("utf-8"), compress_type=ZIP_DEFLATED)
