package io.github.mr3sepz.gesundheit

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.test.platform.app.InstrumentationRegistry
import io.github.mr3sepz.gesundheit.core.*
import io.github.mr3sepz.gesundheit.data.*
import io.github.mr3sepz.gesundheit.ui.*
import java.time.*
import java.io.File
import org.junit.Assert.*
import org.junit.Test

class ReportTest {
    private fun verify(bytes:ByteArray,pages:Int=2,blocks:List<Int> = emptyList(),inspect:(Bitmap)->Unit={}) {
        val path=File.createTempFile("report",".pdf",InstrumentationRegistry.getInstrumentation().targetContext.cacheDir)
        try {
            path.writeBytes(bytes)
            PdfRenderer(ParcelFileDescriptor.open(path,ParcelFileDescriptor.MODE_READ_ONLY)).use { doc ->
                assertEquals(pages,doc.pageCount)
                repeat(pages) { i -> doc.openPage(i).use { page ->
                    assertEquals(595,page.width)
                    assertEquals(842,page.height)
                    val b=Bitmap.createBitmap(595,842,Bitmap.Config.ARGB_8888)
                    b.eraseColor(Color.WHITE)
                    page.render(b,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    fun inkRows(range:IntProgression)=range.count { y -> (30..565 step 2).any { x -> Color.red(b.getPixel(x,y))<170 } }
                    if(blocks.isEmpty()) assertTrue("Einzelbericht Seite ${i+1}",inkRows(80..740 step 4)>20)
                    else {
                        // Sparse exports can have just one lab value. Check each selected block separately.
                        assertTrue("Kopf Seite ${i+1}",inkRows(20..77)>12)
                        assertTrue("Fuß Seite ${i+1}",inkRows(802..816)>3)
                        if(blocks[i]==0) assertTrue("Details Seite ${i+1}",inkRows(80..740)>22)
                        repeat(blocks[i]) { j ->
                            val y=98+225*j
                            assertTrue("Titel Seite ${i+1} Block ${j+1}",inkRows(y-12..y+2)>4)
                            assertTrue("Auswertung Seite ${i+1} Block ${j+1}",inkRows(y+15..y+145)>10)
                            assertTrue("Erläuterung Seite ${i+1} Block ${j+1}",inkRows(y+145..y+190)>3)
                            assertTrue("Quelle Seite ${i+1} Block ${j+1}",inkRows(y+194..y+204)>3)
                        }
                    }
                    if(i==0) inspect(b)
                    b.recycle()
                } }
            }
        } finally { path.delete() }
    }
    @Test fun completeOverview() {
        val d=LocalDate.of(2040,5,7)
        val n=Oxi.night(d,listOf(98,96,92,92,95,98).mapIndexed { i,o ->
            WearO2.Sample(d.atStartOfDay().plusSeconds(i*4L),o,null,null,null,null)
        })
        val sleep=Oxygen.attach(n,Sleep.make(d,LocalTime.MIDNIGHT,LocalTime.of(2,0),Sleep.MANUAL))
        val entries=listOf(n.copy(v2=2.0),sleep)+Overview.phases.map { k ->
            Entry(type=k,at=Pressure.stamp(k,if(k==T.PRESS_DAY) d.minusDays(1) else d),v1=123.0,v2=67.0)
        }+listOf(T.TC,T.VIT_D,"ALT","AST").map { Entry(type=it,at=d.atStartOfDay(),v1=32.0) }
        val s=AppState(entries=entries)
        val full=OverviewPdf.render(OverviewData(s,d,null))!!
        verify(full,12,listOf(0,0,0,0,0,0,1,3,0,1,0,0))
        val links=full.toString(Charsets.ISO_8859_1)
        assertTrue("Link zur Leberstudie fehlt",links.contains("15208167"))
        assertEquals("Seiten mit Quellen",8,Regex("/Annots ").findAll(links).count())
        val picked=OverviewPdf.render(OverviewData(s,d,null,OverviewPlan(setOf("ODI",T.TC))))!!
        verify(picked,3,listOf(1,0,0))
        assertFalse("Abgewählte Quelle enthalten",picked.toString(Charsets.ISO_8859_1).contains("15208167"))
        val one=OverviewPdf.render(OverviewData(s,d,null,OverviewPlan(setOf(T.VIT_D))))!!
        verify(one,1,listOf(1)) { b ->
            val colors=(118..172).map { b.getPixel(125,it) }
            assertTrue("Vitamin D unterhalb",colors.any { Color.red(it)>Color.green(it)+10 })
            assertTrue("Vitamin D im Bereich",colors.any { Color.green(it)>Color.red(it)+10 })
        }
        val active=Entry(type=T.HOLO_TC,at=d.atStartOfDay(),v1=65.0)
        verify(OverviewPdf.render(OverviewData(AppState(entries=listOf(active)),d,null,OverviewPlan(setOf(T.VIT_B12))))!!,1,listOf(1))
        assertTrue("Quelle Vitamin D fehlt",one.toString(Charsets.ISO_8859_1).contains("VitaminD-HealthProfessional"))
        assertNull(OverviewPdf.render(OverviewData(s,d,null,OverviewPlan(setOf(T.APOB)))))
    }
    @Test fun liverBothPages() {
        val start=LocalDate.of(2040,3,1)
        val end=start.plusDays(90)
        val rows=listOf(start,end).flatMap { day ->
            (Liver.labs+listOf(T.TGC,T.WAIST,T.WEIGHT,T.HEIGHT)).mapIndexed { i,k ->
                Entry(type=k,at=day.atStartOfDay(),v1=if(k==T.HEIGHT) 172.0 else 76.0+i,
                    attrs=mapOf("ref" to LabRange("Labor",1.0,50.0).encode()))
            }
        }
        val data=Liver.evaluate(rows,Config(),start,end)
        val tracks=List(3) { DoseTrack("M$it","mg",start,end,mapOf(start to 1.0,end to 4.0)) }
        for(c in listOf(Comparison(),Comparison(tracks))) {
            val bytes=LiverPdf.render(LiverReport(data,c,rows,c.primary!=null,false),start,end)
            verify(bytes)
            assertTrue(bytes.toString(Charsets.ISO_8859_1).contains("15208167"))
        }
    }
    @Test fun reports() {
        val start=LocalDate.of(2040,5,1)
        val days=(0L..13L).map { start.plusDays(it) }
        val rows=bpTypes.flatMap { id -> days.mapIndexed { i,d ->
            Entry(type=id,at=d.atStartOfDay(),v1=110.0+i+(if(id==T.PRESS_DAY) 16 else 0),v2=67.0+i,v3=60.0+i)
        } }
        val s=AppState(rows,config=Config(person=Person(start.minusYears(55))))
        val c=Comparison((1..3).map { DoseTrack("Test "+it,"mg",start,days.last(),days.associateWith { it.dayOfMonth.toDouble() }) },EventMode.WITH)
        for(id in bpTypes) verify(PressurePdf.render(PressureReport(id,s,rows),start,days.last(),c,true))
        verify(PressurePdf.render(PressureReport(T.PRESS_NIGHT,s,listOf(rows[14])),start,start,Comparison(),true))
        verify(OxygenPdf.render(days.mapIndexed { i,d -> NightResult(d,2.0+i,Oxygen(25000,25,88,10),listOf(null,0,90)[i%3]) },start,days.last(),true,null,c))
    }

    @Test fun pressureBackgroundAndPeak() {
        val d=LocalDate.of(2040,5,1)
        val rows=listOf(Entry(type=T.PRESS_DAY,at=d.atStartOfDay(),v1=175.0,v2=115.0))
        val r=PressureReport(T.PRESS_DAY,AppState(rows),rows)
        verify(PressurePdf.render(r,d,d,Comparison(),false)) { b ->
            // Links von den Messpunkten und zwischen den Gitternetzlinien.
            fun pixel(z:Double)=b.getPixel(110,(124+(181-z)*158/121).toInt())
            fun red(z:Double)=Color.red(pixel(z))-Color.green(pixel(z))
            assertTrue(red(175.0)>15)
            assertTrue(red(115.0)>15)
            assertTrue(Color.green(pixel(65.0))>Color.red(pixel(65.0)))
            assertTrue(Color.red(pixel(125.0))-Color.blue(pixel(125.0))>40)
        }
        for(dark in listOf(false,true)) {
            val b=Bitmap.createBitmap(200,280,Bitmap.Config.ARGB_8888)
            val bg=if(dark) Color.rgb(30,30,34) else Color.WHITE
            b.eraseColor(bg)
            android.graphics.Canvas(b).pressureBackground(PressureBands(T.PRESS_DAY,175.0,115.0),0f,200f,0f,280f,dark,bg) { ((190-it)*2).toFloat() }
            fun color(z:Int)=b.getPixel(50,(190-z)*2)
            assertTrue(Color.red(color(115))>Color.green(color(115)))
            assertTrue(Color.red(color(175))>Color.green(color(175)))
            assertEquals(bg,color(181))
            assertEquals(bg,color(59))
            assertTrue(Color.green(color(68))>Color.red(color(68)))
            b.recycle()
        }
    }
}
