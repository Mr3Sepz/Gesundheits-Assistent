package io.github.mr3sepz.gesundheit.ui

/** PdfDocument has no hyperlink API. Only augment our own Skia
 * document with a classic xref. Keep the original on unknown PDF layouts. */
internal data class PdfLink(val x:Float,val y:Float,val width:Float,val url:String) {
    companion object {
        fun annotate(bytes:ByteArray,links:List<PdfLink>):ByteArray = pages(bytes,mapOf(2 to links))
        fun pages(bytes:ByteArray,all:Map<Int,List<PdfLink>>):ByteArray {
            val text=bytes.toString(Charsets.ISO_8859_1)
            fun find(pattern:String,s:String)=Regex(pattern).find(s)?.groupValues?.get(1)
            val prev=find("""startxref\s+(\d+)""",text.takeLast(120))?.toIntOrNull() ?: return bytes
            if(!text.startsWith("xref",prev)) return bytes
            val trailer=text.substringAfterLast("trailer").substringBefore("startxref")
            val root=find("""/Root\s+(\d+\s+0\s+R)""",trailer) ?: return bytes
            val size=find("""/Size\s+(\d+)""",trailer) ?: return bytes
            val ids=Regex("""(?m)^(\d+) 0 obj\s*<<\s*/Type\s*/Page\b""").findAll(text).map { it.groupValues[1] }.toList()
            val kids=Regex("""/Kids\s*\[([^]]+)]""").findAll(text).flatMap { x -> Regex("""(\d+)\s+0\s+R""").findAll(x.groupValues[1]).map { it.groupValues[1] } }.filter { it in ids }.toList()
            if(kids.size!=ids.size || kids.isEmpty()) return bytes
            var previous=prev
            val update=buildString {
              for((n,links) in all) {
                val page=kids.getOrNull(n-1) ?: continue
                val start=text.indexOf("$page 0 obj",text.indexOf("\n$page 0 obj"))
                if(start<0) continue
                val body=text.substring(start,text.indexOf("endobj",start).takeIf { it>start } ?: continue).substringAfter("<<").substringBeforeLast(">>")
                if("/Annots" in body || links.isEmpty()) continue
                val position=bytes.size+length+1
                append("\n$page 0 obj\n<<$body\n/Annots [\n")
                for(l in links) {
                    val y=842f-l.y
                    append("<< /Type /Annot /Subtype /Link /Rect [${l.x} ${y-3} ${l.x+l.width} ${y+10}] /Border [0 0 0] ")
                    append("/A << /S /URI /URI (${l.url}) >> >>\n")
                }
                append("] >>\nendobj\n")
                val offset=bytes.size+length
                append("xref\n$page 1\n${position.toString().padStart(10,'0')} 00000 n \n")
                append("trailer\n<< /Size $size /Root $root /Prev $previous >>\nstartxref\n$offset\n%%EOF\n")
                previous=offset
              }
            }
            return bytes+update.toByteArray(Charsets.ISO_8859_1)
        }
    }
}
