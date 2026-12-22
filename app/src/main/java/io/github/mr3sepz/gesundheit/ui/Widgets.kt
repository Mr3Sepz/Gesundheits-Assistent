@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
package io.github.mr3sepz.gesundheit.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.mr3sepz.gesundheit.data.Look
import java.time.*
import java.time.format.DateTimeFormatter

val dDate: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy")
val dShort: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yy HH:mm")
val dTime: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

@Composable
fun TitleBar(title: String, onBack: (() -> Unit)? = null, onMenu: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    val x = LocalExtra.current; val classic = LocalLook.current == Look.CLASSIC
    val bg = if (classic) Modifier.background(Brush.horizontalGradient(listOf(Color(0xFF000080), Color(0xFF1084D0)))) else Modifier.background(x.bar)
    CompositionLocalProvider(LocalContentColor provides x.onBar) {
        Row(Modifier.fillMaxWidth().then(bg).statusBarsPadding().heightIn(min = if (classic) 48.dp else 60.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück") } else if (onMenu != null) IconButton(onMenu) { Icon(Icons.Default.Menu, "Menü") } else Spacer(Modifier.width(12.dp))
            Text(title, Modifier.weight(1f).padding(start = 4.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge, fontWeight = if (classic) FontWeight.Bold else null, maxLines = 1, overflow = TextOverflow.Ellipsis)
            actions()
        }
    }
}

/** Einfache Unterseite mit Titelzeile und scrollendem Inhalt. */
@Composable
fun Page(title: String, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit = {}, bottom: (@Composable RowScope.() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        TitleBar(title, onBack, actions = actions)
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp).widthIn(max = 720.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
        if (bottom != null) Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer).navigationBarsPadding().imePadding().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End), content = bottom)
        else Spacer(Modifier.navigationBarsPadding().imePadding())
    }
}

@Composable
fun Panel(title: String? = null, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val look = LocalLook.current; val s = MaterialTheme.shapes.large; val c = MaterialTheme.colorScheme
    val m = modifier.fillMaxWidth().clip2(s).background(if (look == Look.MATERIAL) c.surfaceContainer else c.surfaceContainerLow).then(when (look) { Look.CLASSIC -> Modifier.bevel(); Look.ORIGINAL -> Modifier.border(1.dp, c.outlineVariant, s); else -> Modifier })
    Column((if (onClick != null) m.clickable(onClick = onClick) else m).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (title != null) Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        content()
    }
}
private fun Modifier.clip2(s: Shape) = this.graphicsLayer { shape = s; clip = true }

@Composable
fun Btn(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, primary: Boolean = false, enabled: Boolean = true, icon: ImageVector? = null) {
    if (LocalLook.current == Look.CLASSIC) {
        val src = remember { MutableInteractionSource() }; val down by src.collectIsPressedAsState()
        Row(modifier.heightIn(min = 48.dp).background(Color(0xFFC0C0C0)).bevel(down).clickable(src, null, enabled, role = Role.Button, onClick = onClick).padding(horizontal = 18.dp, vertical = 10.dp), Arrangement.Center, Alignment.CenterVertically) {
            val col = if (enabled) Color.Black else Color(0xFF707070)
            if (icon != null) { Icon(icon, null, Modifier.size(18.dp), col); Spacer(Modifier.width(8.dp)) }
            Text(text, color = col, fontWeight = if (primary) FontWeight.Bold else FontWeight.Normal, style = MaterialTheme.typography.labelLarge) }
        return
    }
    val inner: @Composable RowScope.() -> Unit = { if (icon != null) { Icon(icon, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)) }; Text(text) }
    val shape = if (LocalLook.current == Look.ORIGINAL) MaterialTheme.shapes.small else ButtonDefaults.shape
    if (primary) Button(onClick, modifier.heightIn(min = 48.dp), enabled, shape, content = inner) else FilledTonalButton(onClick, modifier.heightIn(min = 48.dp), enabled, shape, content = inner)
}

@Composable
fun Field(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier.fillMaxWidth(), number: Boolean = false, suffix: String? = null, error: String? = null, hint: String? = null, lines: Int = 1) {
    OutlinedTextField(value, onChange, modifier, label = { Text(label) }, singleLine = lines == 1, minLines = lines, isError = error != null, suffix = suffix?.let { { Text(it) } },
        supportingText = (error ?: hint)?.let { { Text(it) } }, keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Decimal) else KeyboardOptions.Default,
        colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = if (LocalLook.current == Look.MATERIAL) Color.Transparent else Color.White, focusedContainerColor = if (LocalLook.current == Look.MATERIAL) Color.Transparent else Color.White))
}

@Composable
fun <K> Choice(label: String, options: List<Pair<K, String>>, value: K, onChange: (K) -> Unit, modifier: Modifier = Modifier.fillMaxWidth()) {
    var open by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(open, { open = it }, modifier) {
        OutlinedTextField(options.firstOrNull { it.first == value }?.second ?: "", {}, Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable), readOnly = true, singleLine = true, label = { Text(label) }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) },
            colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = if (LocalLook.current == Look.MATERIAL) Color.Transparent else Color.White, focusedContainerColor = if (LocalLook.current == Look.MATERIAL) Color.Transparent else Color.White))
        ExposedDropdownMenu(open, { open = false }) { options.forEach { (k, t) -> DropdownMenuItem({ Text(t) }, { onChange(k); open = false }) } }
    }
}

@Composable
fun Toggle(label: String, value: Boolean, hint: String? = null, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).selectableToggle(value, onChange), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) { Text(label); if (hint != null) Small(hint) }
        if (LocalLook.current == Look.CLASSIC) Checkbox(value, null) else Switch(value, null)
    }
}
private fun Modifier.selectableToggle(v: Boolean, f: (Boolean) -> Unit) = this.then(Modifier.toggleableCompat(v, f))
private fun Modifier.toggleableCompat(v: Boolean, f: (Boolean) -> Unit) = clickable(role = Role.Switch) { f(!v) }.semantics { toggleableState = if (v) androidx.compose.ui.state.ToggleableState.On else androidx.compose.ui.state.ToggleableState.Off }

@Composable fun Small(t: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant, modifier: Modifier = Modifier) = Text(t, modifier, style = MaterialTheme.typography.bodySmall, color = color)

@Composable
fun Chips(options: List<Pair<String, String>>, selected: Set<String>, onClick: (String) -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    options.forEach { (k, t) -> FilterChip(k in selected, { onClick(k) }, { Text(t) }, shape = if (LocalLook.current == Look.MATERIAL) FilterChipDefaults.shape else MaterialTheme.shapes.small, leadingIcon = if (k in selected) { { Icon(Icons.Default.Check, null, Modifier.size(16.dp)) } } else null) } }

@Composable
fun DateField(label: String, d: LocalDate, onChange: (LocalDate) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Tap(label, d.format(dDate), Icons.Default.CalendarMonth, modifier) { open = true }
    if (open) { val s = rememberDatePickerState(d.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(), yearRange = 1900..2100)
        DatePickerDialog({ open = false }, { TextButton({ s.selectedDateMillis?.let { onChange(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }; open = false }) { Text("OK") } }, dismissButton = { TextButton({ open = false }) { Text("Abbrechen") } }) { DatePicker(s, title = null) } }
}
@Composable
fun TimeField(label: String, t: LocalTime, onChange: (LocalTime) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Tap(label, t.format(dTime), Icons.Default.Schedule, modifier) { open = true }
    if (open) { val s = rememberTimePickerState(t.hour, t.minute, true)
        AlertDialog({ open = false }, { TextButton({ onChange(LocalTime.of(s.hour, s.minute)); open = false }) { Text("OK") } }, dismissButton = { TextButton({ open = false }) { Text("Abbrechen") } }, title = { Text(label) }, text = { TimeInput(s) }) }
}
@Composable
private fun Tap(label: String, text: String, icon: ImageVector, modifier: Modifier, onClick: () -> Unit) {
    val classic = LocalLook.current != Look.MATERIAL; val s = MaterialTheme.shapes.extraSmall
    Row(modifier.heightIn(min = 56.dp).graphicsLayer { shape = s; clip = true }.background(if (classic) Color.White else Color.Transparent).border(1.dp, MaterialTheme.colorScheme.outline, s).clickable(role = Role.Button, onClickLabel = "$label ändern", onClick = onClick).padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Small(label); Text(text) }; Icon(icon, null, Modifier.size(20.dp), MaterialTheme.colorScheme.onSurfaceVariant) }
}
@Composable
fun DateTimeRow(at: LocalDateTime, onChange: (LocalDateTime) -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    DateField("Datum", at.toLocalDate(), { onChange(it.atTime(at.toLocalTime())) }, Modifier.weight(1.3f)); TimeField("Uhrzeit", at.toLocalTime(), { onChange(at.toLocalDate().atTime(it)) }, Modifier.weight(1f)) }

@Composable
fun Confirm(title: String, text: String, yes: String, onNo: () -> Unit, onYes: () -> Unit) =
    AlertDialog(onNo, { TextButton(onYes) { Text(yes) } }, dismissButton = { TextButton(onNo) { Text("Abbrechen") } }, title = { Text(title) }, text = { Text(text) })

@Composable fun levelColor(l: Int): Color = LocalExtra.current.let { listOf(it.good, it.warn, it.warn, it.bad, it.bad)[l.coerceIn(0, 4)] }

@Composable
fun NavRow(title: String, sub: String?, icon: ImageVector, onClick: () -> Unit) = Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClick = onClick).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
    Icon(icon, null, tint = MaterialTheme.colorScheme.primary); Column(Modifier.weight(1f).padding(horizontal = 16.dp)) { Text(title); if (sub != null) Small(sub) }; Icon(Icons.Default.ChevronRight, null) }
