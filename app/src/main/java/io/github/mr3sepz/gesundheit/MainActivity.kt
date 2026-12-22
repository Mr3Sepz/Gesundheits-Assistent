package io.github.mr3sepz.gesundheit

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.IntentCompat
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import io.github.mr3sepz.gesundheit.data.Store
import io.github.mr3sepz.gesundheit.ui.*

class MainActivity : ComponentActivity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b); enableEdgeToEdge(); if (b == null) take(intent)
        setContent { val s by Store.state.collectAsState(); AppTheme(s.config) { Root(s) } }
    }
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); take(i) }
    /** Eine geteilte oder geöffnete Tabelle landet direkt im Import. Dort entscheidet der Nutzer. */
    private fun take(i: Intent?) { val u = when (i?.action) { Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(i, Intent.EXTRA_STREAM, Uri::class.java); Intent.ACTION_VIEW -> i.data; else -> null }; if (u?.scheme == "content") Shared.uri = u }
    override fun onResume() { super.onResume(); Store.refreshSchedule() }
}
