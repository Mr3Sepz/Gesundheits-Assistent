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
    private fun verify(bytes:ByteArray) {
        val path=File.createTempFile("report",".pdf",InstrumentationRegistry.getInstrumentation().targetContext.cacheDir)
        try {
            path.writeBytes(bytes)
            PdfRenderer(ParcelFileDescriptor.open(path,ParcelFileDescriptor.MODE_READ_ONLY)).use { doc ->
                assertEquals(2,doc.pageCount)
                repeat(2) { i -> doc.openPage(i).use { page ->
                    assertEquals(595,page.width)
                    assertEquals(842,page.height)
                    val b=Bitmap.createBitmap(595,842,Bitmap.Config.ARGB_8888)
                    b.eraseColor(Color.WHITE)
                    page.render(b,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    assertTrue((80..740 step 4).count { y -> (30..565 step 3).any { x -> Color.red(b.getPixel(x,y))<170 } }>20)
                    b.recycle()
                } }
            }
        } finally { path.delete() }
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
}
