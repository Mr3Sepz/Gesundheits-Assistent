package io.github.mr3sepz.gesundheit

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import io.github.mr3sepz.gesundheit.data.Store
import io.github.mr3sepz.gesundheit.ui.*

class MainActivity : ComponentActivity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b); enableEdgeToEdge()
        setContent { val s by Store.state.collectAsState(); AppTheme(s.config) { Root(s) } }
    }
    override fun onResume() { super.onResume(); Store.refreshSchedule() }
}
