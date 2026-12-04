package com.jox3.remote.ui

import android.graphics.BitmapFactory
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jox3.remote.BuildConfig
import com.jox3.remote.Phase
import com.jox3.remote.RemoteViewModel
import com.jox3.remote.TvApp
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private val Fondo = Color(0xFF0E1117)
private val Tarjeta = Color(0xFF1A2130)
private val Boton = Color(0xFF242E42)
private val Acento = Color(0xFF00C2FF)

@Composable
fun App(vm: RemoteViewModel) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Acento,
            onPrimary = Color.Black,
            background = Fondo,
            surface = Fondo,
            surfaceVariant = Tarjeta,
            secondaryContainer = Boton,
        )
    ) {
        Surface(Modifier.fillMaxSize(), color = Fondo) {
            Box(Modifier.systemBarsPadding().imePadding()) {
                when (vm.phase) {
                    Phase.Conectado -> ConnectedScreen(vm)
                    else -> ConnectScreen(vm)
                }
            }
            UpdateDialogs(vm)
            vm.notice?.let { msg ->
                AlertDialog(
                    onDismissRequest = { vm.clearNotice() },
                    confirmButton = { TextButton(onClick = { vm.clearNotice() }) { Text("Listo") } },
                    text = { Text(msg) },
                )
            }
            vm.error?.let { msg ->
                AlertDialog(
                    onDismissRequest = { vm.clearError() },
                    confirmButton = { TextButton(onClick = { vm.clearError() }) { Text("Entendido") } },
                    title = { Text("Aviso") },
                    text = { Text(msg) },
                )
            }
        }
    }
}

// ------------------------------------------------------------------ Actualizaciones

@Composable
private fun UpdateDialogs(vm: RemoteViewModel) {
    vm.update?.let { info ->
        val progress = vm.updateProgress
        AlertDialog(
            onDismissRequest = { if (progress == null) vm.dismissUpdate() },
            title = { Text("Nueva versión ${info.name}") },
            text = {
                Column {
                    if (info.notes.isNotBlank()) {
                        Text(info.notes, fontSize = 14.sp, modifier = Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState()))
                    } else {
                        Text("Hay una versión nueva de JOX3 Remote.")
                    }
                    if (progress != null) {
                        Spacer(Modifier.height(12.dp))
                        LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
                        Text("Descargando… $progress%", fontSize = 12.sp, color = Color.Gray)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { vm.startUpdate() }, enabled = progress == null) { Text("Actualizar") }
            },
            dismissButton = {
                if (progress == null) TextButton(onClick = { vm.dismissUpdate() }) { Text("Después") }
            },
        )
    }
    vm.updateNote?.let { msg ->
        AlertDialog(
            onDismissRequest = { vm.clearUpdateNote() },
            confirmButton = { TextButton(onClick = { vm.clearUpdateNote() }) { Text("Entendido") } },
            text = { Text(msg) },
        )
    }
}

// ------------------------------------------------------------------ Nombre del TV box

@Composable
private fun RenameDialog(host: String, initial: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by remember(host) { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nombre del TV box") },
        text = {
            Column {
                Text("IP: $host", color = Color.Gray, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(30) },
                    singleLine = true,
                    placeholder = { Text("Ej: Sala, Cuarto, Onn") },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { onSave(name) }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onSave(name) }) { Text("Guardar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

// ------------------------------------------------------------------ Conexión

@Composable
private fun ConnectScreen(vm: RemoteViewModel) {
    var ip by remember { mutableStateOf(vm.lastHost) }
    val connecting = vm.phase == Phase.Conectando

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("JOX3 Remote", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Acento)
        Text("Controla tu TV box desde el celular", color = Color.LightGray)

        if (connecting) {
            Card {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
                    Spacer(Modifier.width(14.dp))
                    Text(vm.status, Modifier.weight(1f))
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(onClick = { vm.cancelConnect() }) { Text("Cancelar") }
            }
            return@Column
        }

        var renaming by remember { mutableStateOf<String?>(null) }
        renaming?.let { host ->
            RenameDialog(
                host = host,
                initial = vm.devices.firstOrNull { it.host == host }?.name ?: "",
                onDismiss = { renaming = null },
                onSave = { vm.rename(host, it); renaming = null },
            )
        }

        if (vm.devices.isNotEmpty()) {
            Card {
                Text("Mis TV box", fontWeight = FontWeight.SemiBold)
                vm.devices.forEach { dev ->
                    Spacer(Modifier.height(8.dp))
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Boton)
                            .clickable { vm.connect(dev.host) }.padding(start = 14.dp, top = 6.dp, bottom = 6.dp, end = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("📺", fontSize = 22.sp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(dev.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                listOf(dev.host, dev.model).filter { it.isNotBlank() && it != dev.title }.joinToString(" · "),
                                color = Color.Gray, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = { renaming = dev.host }) { Icon(Icons.Filled.Edit, "Cambiar nombre") }
                        IconButton(onClick = { vm.forget(dev.host) }) { Icon(Icons.Filled.Delete, "Olvidar", tint = Color.Gray) }
                    }
                }
            }
        }

        Card {
            Text("Buscar en mi Wi‑Fi", fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Button(onClick = { vm.scan() }, enabled = !vm.scanning, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Search, null)
                Spacer(Modifier.width(8.dp))
                Text(if (vm.scanning) "Buscando… ${vm.scanProgress}%" else "Buscar TV box")
            }
            if (vm.scanning) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(progress = { vm.scanProgress / 100f }, modifier = Modifier.fillMaxWidth())
            }
            vm.found.forEach { host ->
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Boton)
                        .clickable { vm.connect(host) }.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("📺", fontSize = 22.sp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(vm.titleFor(host), fontWeight = FontWeight.Medium)
                        if (vm.titleFor(host) != host) Text(host, color = Color.Gray, fontSize = 12.sp)
                    }
                    Text("Conectar", color = Acento)
                }
            }
        }

        Card {
            Text("O escribe la IP del TV box", fontWeight = FontWeight.SemiBold)
            Text(
                "La ves en el TV: Configuración → Internet y red → tu Wi‑Fi.",
                color = Color.Gray, fontSize = 13.sp,
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = ip,
                onValueChange = { ip = it.filter { c -> c.isDigit() || c == '.' } },
                label = { Text("Ej: 192.168.1.50") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal,
                    imeAction = ImeAction.Go,
                ),
                keyboardActions = KeyboardActions(onGo = { vm.connect(ip) }),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            Button(onClick = { vm.connect(ip) }, enabled = ip.count { it == '.' } == 3, modifier = Modifier.fillMaxWidth()) {
                Text("Conectar")
            }
        }

        Card {
            Text("Antes de la primera vez", fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Text(
                "1. En el TV: Configuración → Preferencias del dispositivo → Información.\n" +
                    "2. Baja a «Compilación» y presiona OK 7 veces.\n" +
                    "3. Regresa: entra a «Opciones para desarrolladores» y activa «Depuración USB».\n" +
                    "4. El celular y el TV box deben estar en la misma red Wi‑Fi.\n" +
                    "5. Al conectar, acepta en el TV «Permitir siempre desde este equipo».",
                color = Color.LightGray, fontSize = 14.sp, lineHeight = 20.sp,
            )
        }

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Versión ${BuildConfig.VERSION_NAME}", color = Color.Gray, fontSize = 13.sp, modifier = Modifier.weight(1f))
            TextButton(onClick = { vm.checkUpdate(manual = true) }) { Text("Buscar actualización") }
        }
    }
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Tarjeta).padding(16.dp)
    ) { content() }
}

// ------------------------------------------------------------------ Conectado

@Composable
private fun ConnectedScreen(vm: RemoteViewModel) {
    val tab = vm.tab
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            var renaming by remember { mutableStateOf(false) }
            var switching by remember { mutableStateOf(false) }
            if (renaming) {
                RenameDialog(
                    host = vm.currentHost,
                    initial = vm.devices.firstOrNull { it.host == vm.currentHost }?.name ?: "",
                    onDismiss = { renaming = false },
                    onSave = { vm.rename(vm.currentHost, it); renaming = false },
                )
            }
            Column(Modifier.weight(1f).clickable { renaming = true }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        vm.deviceName, fontWeight = FontWeight.Bold, fontSize = 18.sp, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.Filled.Edit, "Cambiar nombre", Modifier.size(16.dp), tint = Color.Gray)
                }
                Text(
                    when {
                        vm.reconnecting -> "Reconectando…"
                        vm.fastKeys -> "Conectado · respuesta rápida"
                        else -> "Conectado · modo básico"
                    },
                    color = if (vm.reconnecting) Color(0xFFFFC107) else if (vm.fastKeys) Acento else Color.Gray,
                    fontSize = 12.sp,
                )
            }
            val others = vm.devices.filter { it.host != vm.currentHost }
            if (others.isNotEmpty()) {
                Box {
                    IconButton(onClick = { switching = true }) { Text("📺", fontSize = 20.sp) }
                    DropdownMenu(expanded = switching, onDismissRequest = { switching = false }) {
                        Text("Cambiar a:", color = Color.Gray, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                        others.forEach { dev ->
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(dev.title)
                                        Text(dev.host, color = Color.Gray, fontSize = 12.sp)
                                    }
                                },
                                onClick = { switching = false; vm.connect(dev.host) },
                            )
                        }
                    }
                }
            }
            IconButton(onClick = { vm.openSettings() }) { Icon(Icons.Filled.Settings, "Ajustes del TV") }
            IconButton(onClick = { vm.disconnect(forget = true) }) { Icon(Icons.Filled.Close, "Desconectar") }
        }
        Box(Modifier.weight(1f)) {
            when (tab) {
                0 -> RemoteScreen(vm)
                1 -> PointerScreen(vm)
                else -> AppsScreen(vm)
            }
        }
        NavigationBar(containerColor = Tarjeta) {
            NavigationBarItem(
                selected = tab == 0, onClick = { vm.tab = 0 },
                icon = { Text("🎮", fontSize = 20.sp) }, label = { Text("Control") },
            )
            NavigationBarItem(
                selected = tab == 1, onClick = { vm.tab = 1 },
                icon = { Text("🖱️", fontSize = 20.sp) }, label = { Text("Puntero") },
            )
            NavigationBarItem(
                selected = tab == 2, onClick = { vm.tab = 2 },
                icon = { Icon(Icons.Filled.List, null) }, label = { Text("Apps") },
            )
        }
    }
}

// ------------------------------------------------------------------ Control

@Composable
private fun RemoteScreen(vm: RemoteViewModel) {
    var text by remember { mutableStateOf("") }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            RoundKey("", "Apagar / encender", color = Color(0xFF5A1F27), icon = { PowerIcon() }) { vm.key(KeyEvent.KEYCODE_POWER) }
            RoundKey("🔇", "Silencio") { vm.key(KeyEvent.KEYCODE_VOLUME_MUTE) }
        }

        DPad(vm)

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            IconKey(Icons.Filled.ArrowBack, "Atrás") { vm.key(KeyEvent.KEYCODE_BACK) }
            IconKey(Icons.Filled.Home, "Inicio") { vm.key(KeyEvent.KEYCODE_HOME) }
            IconKey(Icons.Filled.Menu, "Menú") { vm.key(KeyEvent.KEYCODE_MENU) }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            HoldKey(KeyEvent.KEYCODE_VOLUME_DOWN, vm, Modifier.size(width = 96.dp, height = 56.dp), RoundedCornerShape(28.dp)) {
                Text("Vol −", fontWeight = FontWeight.SemiBold)
            }
            HoldKey(KeyEvent.KEYCODE_VOLUME_UP, vm, Modifier.size(width = 96.dp, height = 56.dp), RoundedCornerShape(28.dp)) {
                Text("Vol +", fontWeight = FontWeight.SemiBold)
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            HoldKey(KeyEvent.KEYCODE_MEDIA_REWIND, vm, Modifier.size(64.dp), CircleShape) { Text("⏪", fontSize = 22.sp) }
            RoundKey("⏯", "Play / pausa", size = 72.dp) { vm.key(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) }
            HoldKey(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD, vm, Modifier.size(64.dp), CircleShape) { Text("⏩", fontSize = 22.sp) }
        }

        Card {
            Text("Escribir en el TV", fontWeight = FontWeight.SemiBold)
            Text("Pon el cursor en un buscador del TV y escribe aquí.", color = Color.Gray, fontSize = 13.sp)
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    placeholder = { Text("Película, canal…") },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = {
                        vm.sendText(text); vm.key(KeyEvent.KEYCODE_ENTER); text = ""
                    }),
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { vm.sendText(text); text = "" }) { Icon(Icons.Filled.Send, "Enviar") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { vm.key(KeyEvent.KEYCODE_DEL) }) { Text("⌫ Borrar") }
                TextButton(onClick = { vm.key(KeyEvent.KEYCODE_ENTER) }) { Text("↵ Enter") }
            }
        }
        Text(
            "Tip: los botones de volumen del celular también suben y bajan el volumen del TV.",
            color = Color.Gray, fontSize = 12.sp, textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun DPad(vm: RemoteViewModel) {
    val size = 250.dp
    Box(
        Modifier.size(size).clip(CircleShape).background(Tarjeta).border(2.dp, Boton, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        val arrow = 74.dp
        Box(Modifier.align(Alignment.TopCenter).padding(top = 6.dp)) {
            HoldKey(KeyEvent.KEYCODE_DPAD_UP, vm, Modifier.size(arrow), CircleShape, Color.Transparent) {
                Icon(Icons.Filled.KeyboardArrowUp, "Arriba", Modifier.size(44.dp))
            }
        }
        Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp)) {
            HoldKey(KeyEvent.KEYCODE_DPAD_DOWN, vm, Modifier.size(arrow), CircleShape, Color.Transparent) {
                Icon(Icons.Filled.KeyboardArrowDown, "Abajo", Modifier.size(44.dp))
            }
        }
        Box(Modifier.align(Alignment.CenterStart).padding(start = 6.dp)) {
            HoldKey(KeyEvent.KEYCODE_DPAD_LEFT, vm, Modifier.size(arrow), CircleShape, Color.Transparent) {
                Icon(Icons.Filled.KeyboardArrowLeft, "Izquierda", Modifier.size(44.dp))
            }
        }
        Box(Modifier.align(Alignment.CenterEnd).padding(end = 6.dp)) {
            HoldKey(KeyEvent.KEYCODE_DPAD_RIGHT, vm, Modifier.size(arrow), CircleShape, Color.Transparent) {
                Icon(Icons.Filled.KeyboardArrowRight, "Derecha", Modifier.size(44.dp))
            }
        }
        HoldKey(KeyEvent.KEYCODE_DPAD_CENTER, vm, Modifier.size(92.dp), CircleShape, Acento) {
            Text("OK", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 22.sp)
        }
    }
}

/**
 * Botón que se comporta como el del control físico: al presionar manda "tecla abajo",
 * si se deja presionado repite (sirve para desplazarse rápido o para la pulsación larga)
 * y al soltar manda "tecla arriba".
 */
@Composable
private fun HoldKey(
    code: Int,
    vm: RemoteViewModel,
    modifier: Modifier,
    shape: androidx.compose.ui.graphics.Shape,
    color: Color = Boton,
    content: @Composable () -> Unit,
) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    var pressed by remember { mutableStateOf(false) }
    Box(
        modifier
            .clip(shape)
            .background(if (pressed) Acento.copy(alpha = 0.35f) else color)
            .pointerInput(code) {
                awaitEachGesture {
                    awaitFirstDown()
                    pressed = true
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    vm.keyDown(code)
                    val repeat = scope.launch {
                        delay(450)
                        while (isActive) {
                            vm.keyRepeat(code)
                            delay(110)
                        }
                    }
                    waitForUpOrCancellation()
                    repeat.cancel()
                    vm.keyUp(code)
                    pressed = false
                }
            },
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
private fun RoundKey(
    symbol: String,
    description: String,
    size: Dp = 60.dp,
    color: Color = Boton,
    icon: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    val view = LocalView.current
    Box(
        Modifier.size(size).clip(CircleShape).background(color).clickable {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            onClick()
        },
        contentAlignment = Alignment.Center,
    ) { if (icon != null) icon() else Text(symbol, fontSize = 24.sp) }
}

/** Símbolo de encendido dibujado (el carácter ⏻ no existe en muchas fuentes de Android). */
@Composable
private fun PowerIcon() {
    Canvas(Modifier.size(28.dp)) {
        val s = size.minDimension
        val w = s * 0.11f
        drawArc(
            color = Color.White, startAngle = -60f, sweepAngle = 300f, useCenter = false,
            topLeft = Offset(s * 0.12f, s * 0.16f), size = Size(s * 0.76f, s * 0.76f),
            style = Stroke(width = w, cap = StrokeCap.Round),
        )
        drawLine(Color.White, Offset(s / 2, s * 0.06f), Offset(s / 2, s * 0.5f), strokeWidth = w, cap = StrokeCap.Round)
    }
}

@Composable
private fun IconKey(icon: ImageVector, description: String, onClick: () -> Unit) {
    val view = LocalView.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(64.dp).clip(CircleShape).background(Boton).clickable {
                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onClick()
            },
            contentAlignment = Alignment.Center,
        ) { Icon(icon, description, Modifier.size(30.dp)) }
        Text(description, fontSize = 12.sp, color = Color.Gray)
    }
}

// ------------------------------------------------------------------ Puntero

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PointerScreen(vm: RemoteViewModel) {
    LaunchedEffect(vm.connId) { vm.startCursor() }
    DisposableEffect(Unit) { onDispose { vm.cursorHide() } }
    val view = LocalView.current
    val speed = 2.6f

    Column(
        Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        when (vm.cursorReady) {
            null -> Text("Preparando el puntero en el TV…", color = Color.Gray, fontSize = 13.sp)
            false -> Row(verticalAlignment = Alignment.CenterVertically) {
                Text("No se pudo activar el puntero en el TV.", color = Color(0xFFFF8A80), fontSize = 13.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = { vm.startCursor() }) { Text("Reintentar") }
            }
            true -> Text(
                "Mueve el dedo en el cuadro para llevar la flecha. Para hacer clic, levanta el dedo y da " +
                    "un toque corto en el cuadro o usa el botón CLIC. La franja de la derecha sube y baja.",
                color = Color.Gray, fontSize = 13.sp,
            )
        }

        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            // Touchpad
            Box(
                Modifier.weight(1f).fillMaxSize().clip(RoundedCornerShape(22.dp)).background(Tarjeta)
                    .border(1.dp, Boton, RoundedCornerShape(22.dp))
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            val start = down.uptimeMillis
                            var moved = 0f
                            var last = down.position
                            var longDone = false
                            while (true) {
                                val ev = awaitPointerEvent()
                                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                if (!ch.pressed) break
                                val d = ch.position - last
                                last = ch.position
                                moved += kotlin.math.abs(d.x) + kotlin.math.abs(d.y)
                                if (d.x != 0f || d.y != 0f) vm.cursorMove(d.x * speed / density, d.y * speed / density)
                                if (!longDone && moved < 24f && ch.uptimeMillis - start > 650) {
                                    longDone = true
                                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                    vm.cursorLongClick()
                                }
                                ch.consume()
                            }
                            if (!longDone && moved < 24f) {
                                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                vm.cursorClick()
                            }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text("🖱️", fontSize = 40.sp, color = Color.Gray.copy(alpha = 0.4f))
            }
            // Franja de desplazamiento (rueda)
            Box(
                Modifier.width(56.dp).fillMaxSize().clip(RoundedCornerShape(22.dp)).background(Boton)
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            var last = down.position
                            while (true) {
                                val ev = awaitPointerEvent()
                                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                if (!ch.pressed) break
                                val dy = ch.position.y - last.y
                                last = ch.position
                                if (dy != 0f) vm.cursorScroll(dy / density)
                                ch.consume()
                            }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Filled.KeyboardArrowUp, null, tint = Color.Gray)
                    Text("⋮", color = Color.Gray, fontSize = 22.sp)
                    Icon(Icons.Filled.KeyboardArrowDown, null, tint = Color.Gray)
                }
            }
        }

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.Top,
        ) {
            IconKey(Icons.Filled.ArrowBack, "Atrás") { vm.key(KeyEvent.KEYCODE_BACK) }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.size(width = 130.dp, height = 64.dp).clip(RoundedCornerShape(32.dp)).background(Acento)
                        .combinedClickable(
                            onClick = {
                                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                vm.cursorClick()
                            },
                            onLongClick = {
                                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                vm.cursorLongClick()
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) { Text("CLIC", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 20.sp) }
                Text("Clic donde está la flecha", fontSize = 12.sp, color = Color.Gray)
            }
            IconKey(Icons.Filled.Home, "Inicio") { vm.key(KeyEvent.KEYCODE_HOME) }
        }
    }
}

// ------------------------------------------------------------------ Apps

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppsScreen(vm: RemoteViewModel) {
    var query by remember { mutableStateOf("") }
    var showHidden by remember { mutableStateOf(false) }
    var toUninstall by remember { mutableStateOf<TvApp?>(null) }
    toUninstall?.let { app ->
        AlertDialog(
            onDismissRequest = { toUninstall = null },
            title = { Text("¿Desinstalar «${app.label}»?") },
            text = {
                Text(
                    if (app.isSystem) "Es una app que vino con el TV box. Se quita para tu usuario y deja de aparecer; " +
                        "si después la necesitas, se puede recuperar. Quita solo apps que estés seguro de no usar."
                    else "Se borra del TV box junto con sus datos."
                )
            },
            confirmButton = {
                TextButton(onClick = { vm.uninstall(app); toUninstall = null }) {
                    Text("Desinstalar", color = Color(0xFFFF8A80))
                }
            },
            dismissButton = { TextButton(onClick = { toUninstall = null }) { Text("Cancelar") } },
        )
    }
    val hiddenCount = vm.apps.count { vm.isHidden(it) }
    val list = vm.apps.filter {
        (showHidden || !vm.isHidden(it)) &&
            (query.isBlank() || it.label.contains(query.trim(), ignoreCase = true))
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                placeholder = { Text("Buscar app") },
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { vm.refreshApps() }) { Icon(Icons.Filled.Refresh, "Actualizar") }
        }
        if (vm.loadingApps && vm.apps.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(10.dp))
                    Text("Leyendo las apps del TV…", color = Color.Gray)
                }
            }
            return@Column
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(92.dp),
            contentPadding = PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(list, key = { it.pkg }) { app ->
                var menu by remember { mutableStateOf(false) }
                val view = LocalView.current
                Box {
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                            .combinedClickable(
                                onClick = {
                                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                    vm.launch(app)
                                },
                                onLongClick = { menu = true },
                            )
                            .padding(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        AppIcon(app)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            app.label, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center, lineHeight = 14.sp,
                        )
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Abrir en el TV") }, onClick = { menu = false; vm.launch(app) })
                        DropdownMenuItem(text = { Text("Cerrar app (forzar)") }, onClick = { menu = false; vm.forceStop(app) })
                        DropdownMenuItem(
                            text = { Text("Desinstalar", color = Color(0xFFFF8A80)) },
                            onClick = { menu = false; toUninstall = app },
                        )
                        if (vm.isHidden(app)) {
                            DropdownMenuItem(text = { Text("Volver a mostrar") }, onClick = { menu = false; vm.setHidden(app, false) })
                        } else {
                            DropdownMenuItem(text = { Text("Ocultar de la lista") }, onClick = { menu = false; vm.setHidden(app, true) })
                        }
                    }
                }
            }
            if (hiddenCount > 0) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    TextButton(onClick = { showHidden = !showHidden }) {
                        Text(if (showHidden) "Esconder las apps ocultas" else "Mostrar apps ocultas ($hiddenCount)", color = Color.Gray)
                    }
                }
            }
        }
    }
}

@Composable
private fun AppIcon(app: TvApp) {
    val bmp = remember(app.pkg) {
        app.iconPng?.let { runCatching { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }.getOrNull() }
    }
    Box(
        Modifier.size(64.dp).aspectRatio(1f).clip(RoundedCornerShape(14.dp)).background(Boton),
        contentAlignment = Alignment.Center,
    ) {
        if (bmp != null) {
            Image(bmp, app.label, Modifier.fillMaxSize())
        } else {
            Text(app.label.take(1).uppercase(), fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Acento)
        }
    }
}
