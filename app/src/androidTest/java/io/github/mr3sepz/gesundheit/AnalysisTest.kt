package io.github.mr3sepz.gesundheit

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.test.platform.app.InstrumentationRegistry
import io.github.mr3sepz.gesundheit.core.*
import io.github.mr3sepz.gesundheit.ui.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.time.*

class AnalysisTest {
    @Test fun alcoholInBothPdfModes() {
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        fun firstPage(bytes:ByteArray):Bitmap {
            val file=File.createTempFile("alcohol-", ".pdf",ctx.cacheDir)
            try {
                file.writeBytes(bytes)
                val pdf=PdfRenderer(ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY))
                try {
                    val page=pdf.openPage(0)
                    val bitmap=Bitmap.createBitmap(595,842,Bitmap.Config.ARGB_8888)
                    try { page.render(bitmap,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY) } finally { page.close() }
                    return bitmap
                } finally { pdf.close() }
            } finally { file.delete() }
        }
        val blue=alcoholBlue.toArgb()
        val rows=listOf(0L,2L,3L).map { NightResult(d.plusDays(it),13.0,Oxygen(3600,8,89,6)) }
        val amounts=mapOf(d.minusDays(1) to 14.0,d.plusDays(1) to 0.0)
        fun report(compact:Boolean,values:Map<LocalDate,Double>?)=
            firstPage(OxygenPdf.render(rows,d,d.plusDays(3),compact,values))
        report(false,amounts).apply {
            for(x in listOf(76,254,432)) {
                assertEquals(blue,getPixel(x,314))
                assertNotEquals(blue,getPixel(x+35,341))
                assertEquals(blue,getPixel(x+70,341))
            }
            recycle()
        }
        report(true,amounts).apply { assertEquals(blue,getPixel(123,341)); recycle() }
        report(false,null).apply { assertNotEquals(blue,getPixel(76,314)); recycle() }
        val long=List(31) { NightResult(d.plusDays(it.toLong()),4.0,null) }
        firstPage(OxygenPdf.render(long,d,d.plusDays(30),false,amounts)).apply {
            assertEquals(blue,getPixel(68,406)); recycle()
        }
        val track=DoseTrack("Alkohol","g",d,d.plusDays(1),mapOf(d to 14.0),alcohol=true)
        val chart=PrintChart("Test",listOf(s),"mmHg",emptyList(),emptyList(),track,
            Viewport(a.sec(),a.plusDays(2).sec()),Viewport(90.0,140.0),Viewport(0.0,20.0),false,false)
        firstPage(AnalysisPdf.render(listOf(chart),d,d.plusDays(2),false,emptyList())).apply {
            assertTrue((500..765).any { getPixel(319,it)==blue }); recycle()
        }
    }

    @Test fun nightReports() {
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        for(n in listOf(1,30,31,365)) {
            val rows=List(n) { NightResult(d.plusDays(it.toLong()),it.toDouble(),Oxygen(3600,12,89,5)) }
            val bytes=OxygenPdf.render(rows,d,rows.last().day,n==30)
            val file=File(ctx.cacheDir,"test-oxygen.pdf").apply { writeBytes(bytes) }
            val doc=PdfRenderer(ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY))
            try {
                assertEquals(2,doc.pageCount)
                repeat(2) { i -> val page=doc.openPage(i); try { page.render(Bitmap.createBitmap(595,842,Bitmap.Config.ARGB_8888),null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY) } finally { page.close() } }
            } finally { doc.close() }
            assertTrue(bytes.toString(Charsets.ISO_8859_1).contains("/Annots"))
            file.delete()
        }
    }
    private val d=LocalDate.of(2035,5,4)
    private val a=d.atStartOfDay()
    private val rules=BpRules(skipFlagged=true,weighted24h=true)
    @Test fun detailsAndNotes() {
        val entries=listOf(
            Sleep.make(d.plusDays(1),LocalTime.of(0,30),LocalTime.of(8,0),Sleep.MANUAL),
            Entry(type=T.NOTE,at=a,note="A"),Entry(type=T.NOTE,at=a.plusDays(1),note="B"),
            Entry(type=T.NOTE,at=a.plusDays(2),note="C")
        )+listOf(500,1440,1470,1475,1510,1920).map { m ->
            Entry(type=T.PRESS,at=a.plusMinutes(m.toLong()),v1=120.0,v2=75.0,v3=if(m==1510) null else 60.0,
                attrs=if(m==1475) mapOf("flag" to "x") else emptyMap())
        }
        val avgs=Pressure.averages(entries,rules)
        fun detail(type:String,pulse:Boolean=false)=PressureDetail(avgs.single { it.type==type },entries,rules,pulse)
        assertEquals(2,detail(T.PRESS_DAY).rows.size)
        assertEquals(2,detail(T.PRESS_NIGHT).rows.size)
        assertEquals(1,detail(T.PRESS_NIGHT,true).rows.size)
        assertEquals(4,detail(T.PRESS_24H).rows.size)
        assertEquals(listOf("A","B"),detail(T.PRESS_NIGHT).notes.map { it.note })
        assertEquals(1,detail(T.PRESS_DAY).notes.size)
        assertEquals(2,detail(T.PRESS_24H).notes.size)
        assertTrue(PressureDetail(avgs.first().copy(attrs=emptyMap()),entries,rules,false).rows.isEmpty())
    }
    private val s=Series("Wachphase",Color.Blue,listOf(0,1,2,3,5,7).map { a.plusDays(it.toLong()) to 120.0 },pressure=T.PRESS_DAY)
    @Test fun gaps() {
        assertEquals(listOf(4,1,1),s.runs().map { smooth(it).size })
        assertEquals(1,s.copy(pressure=T.PRESS).runs().size)
    }
    @Test fun printLayout() {
        val chart=PrintChart("Blutdruck",listOf(s),"mmHg",emptyList(),emptyList(),null,Viewport(a.sec(),a.plusDays(8).sec()),Viewport(90.0,140.0),Viewport(0.0,10.0),true,false)
        fun checkPdf(plots:List<PrintChart>,notes:List<Entry> = emptyList(),stats:Boolean=true):Int {
            val file=File.createTempFile("a4-", ".pdf",InstrumentationRegistry.getInstrumentation().targetContext.cacheDir)
            try {
                file.writeBytes(AnalysisPdf.render(plots,d,d.plusDays(8),stats,notes))
                val pdf=PdfRenderer(ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY))
                return try {
                    repeat(pdf.pageCount) { i ->
                        val page=pdf.openPage(i)
                        try {
                            assertEquals(595,page.width)
                            assertEquals(842,page.height)
                            val b=Bitmap.createBitmap(595,842,Bitmap.Config.ARGB_8888)
                            page.render(b,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            for(y in 0 until 842) for(x in listOf(10,584)) assertEquals(-1,b.getPixel(x,y))
                            assertTrue((80..780).any { y -> (34..560).any { x -> b.getPixel(x,y)!=-1 } })
                            if(i==0 && plots.first().series.first().quartiles) {
                                for(tint in oxiColors) {
                                    val rgb=tint.toArgb()
                                    assertTrue("Fehlende Balkenfarbe $rgb",(90..550).any { x -> b.getPixel(x,735)==rgb })
                                }
                            }
                            b.recycle()
                        } finally { page.close() }
                    }
                    pdf.pageCount
                } finally { pdf.close() }
            } finally { file.delete() }
        }
        assertEquals(2,checkPdf(List(3) { chart }))
        val values=listOf(15.0,25.0,40.0,60.0)
        val hb=chart.copy(title="HBₒₓᵢ",unit="%·min/h",upper=Viewport(0.0,70.0),trend=false,
            series=listOf(Series("HBₒₓᵢ",Color.Blue,values.mapIndexed { i,z -> a.plusDays(i.toLong()) to z },
                style=PlotStyle.DAY_BAR,wear=true,quartiles=true)))
        assertEquals(2,checkPdf(listOf(hb),stats=false))
        val lower=chart.copy(track=DoseTrack("O₂","%·min/h",d,d.plusDays(3),
            values.mapIndexed { i,z -> d.plusDays(i.toLong()) to z }.toMap(),wear=true,burden=true,quartiles=true),
            lower=Viewport(0.0,70.0))
        assertEquals(2,checkPdf(listOf(lower)))
        val tall=chart.copy(series=List(8) { s.copy(name="Lange Bezeichnung ".repeat(6)+it) },
            track=DoseTrack("Beispiel","mg",d,d.plusDays(2),mapOf(d to 4.0)))
        assertEquals(2,checkPdf(listOf(tall,tall)))
        assertTrue(checkPdf(listOf(chart),listOf(Entry(type=T.NOTE,at=a,note="Text\n".repeat(90))),false)>=4)
    }
}
