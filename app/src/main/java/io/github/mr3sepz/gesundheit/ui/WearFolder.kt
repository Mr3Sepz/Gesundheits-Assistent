package io.github.mr3sepz.gesundheit.ui

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import io.github.mr3sepz.gesundheit.core.*
import io.github.mr3sepz.gesundheit.data.Backup

internal fun wearFolder(ctx:Context,tree:Uri):Pair<String,Pair<List<Entry>,Map<java.time.LocalDate,Pair<java.time.LocalDateTime,java.time.LocalDateTime>>>> {
    val children=DocumentsContract.buildChildDocumentsUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree))
    val batch=WearO2.Batch()
    val notes=mutableListOf<String>()
    var count=0
    val columns=arrayOf(Document.COLUMN_DOCUMENT_ID,Document.COLUMN_DISPLAY_NAME,Document.COLUMN_MIME_TYPE)
    val cursor=ctx.contentResolver.query(children,columns,null,null,null) ?: error("Ordner nicht lesbar")
    cursor.use {
        while(it.moveToNext()) {
            val name=it.getString(1) ?: continue
            if(!name.endsWith(".csv",true) || it.getString(2)==Document.MIME_TYPE_DIR) continue
            count++
            try {
                val uri=DocumentsContract.buildDocumentUriUsingTree(tree,it.getString(0))
                batch.add(TableReader.read(Backup.read(ctx,uri)))
            } catch(e:Exception) { notes.add("$name übersprungen · ${e.message ?: "Lesefehler"}") }
        }
    }
    val result=batch.finish()
    notes.addAll(batch.conflicts)
    return (listOf("$count CSV-Dateien · ${batch.duplicates} Duplikate · ${result.first.size} importierbare Nächte")+notes).joinToString("\n") to result
}
