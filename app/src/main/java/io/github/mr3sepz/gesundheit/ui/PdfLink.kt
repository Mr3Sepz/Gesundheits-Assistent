package io.github.mr3sepz.gesundheit.ui

/** PdfDocument has no hyperlink API. Only augment our own two-page Skia
 * document with a classic xref. Keep the original on unknown PDF layouts. */
internal data class PdfLink(val x:Float,val y:Float,val width:Float,val url:String) {
    companion object {
        fun annotate(bytes:ByteArray,links:List<PdfLink>):ByteArray {
            val text=bytes.toString(Charsets.ISO_8859_1)
            fun find(pattern:String,s:String)=Regex(pattern).find(s)?.groupValues?.get(1)
            val prev=find("""startxref\s+(\d+)""",text.takeLast(120))?.toIntOrNull() ?: return bytes
            if(!text.startsWith("xref",prev)) return bytes
            val trailer=text.substringAfterLast("trailer").substringBefore("startxref")
            val root=find("""/Root\s+(\d+\s+0\s+R)""",trailer) ?: return bytes
            val size=find("""/Size\s+(\d+)""",trailer) ?: return bytes
            val page=find("""/Kids\s*\[\s*\d+\s+0\s+R\s+(\d+)\s+0\s+R""",text) ?: return bytes
            val body=find("""(?s)(?:^|\n)$page 0 obj\s*<<(.*?)>>\s*endobj""",text) ?: return bytes
            if(!Regex("""/Type\s*/Page\b""").containsMatchIn(body) || "/Annots" in body) return bytes
            val update=buildString {
                append("\n$page 0 obj\n<<$body\n/Annots [\n")
                for(l in links) {
                    val y=842f-l.y
                    append("<< /Type /Annot /Subtype /Link /Rect [${l.x} ${y-3} ${l.x+l.width} ${y+10}] /Border [0 0 0] ")
                    append("/A << /S /URI /URI (${l.url}) >> >>\n")
                }
                append("] >>\nendobj\n")
                val offset=bytes.size+length
                append("xref\n$page 1\n${(bytes.size+1).toString().padStart(10,'0')} 00000 n \n")
                append("trailer\n<< /Size $size /Root $root /Prev $prev >>\nstartxref\n$offset\n%%EOF\n")
            }
            return bytes+update.toByteArray(Charsets.ISO_8859_1)
        }
    }
}
