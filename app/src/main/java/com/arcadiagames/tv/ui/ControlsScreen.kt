package com.arcadiagames.tv.ui

import android.view.KeyEvent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arcadiagames.tv.game.GameSettings
import com.arcadiagames.tv.game.Pad
import com.arcadiagames.tv.game.PadAction
import kotlinx.coroutines.delay

/**
 * Configuração manual dos controles: um desenho de cada controle (PS4 e Shield) mostra onde fica
 * o botão de cada ação. Cada controle tem a sua configuração e os dois funcionam ao mesmo tempo.
 */
@Composable
fun ControlsScreen(state: AppState) {
    val context = LocalContext.current
    var pad by remember { mutableStateOf(Pad.PS4) }
    var selected by remember { mutableStateOf(PadAction.CROSS) }
    var waiting by remember { mutableStateOf<PadAction?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    var notice by remember { mutableStateOf<String?>(null) }
    var lastKey by remember { mutableStateOf("Aperte qualquer botão para ver o que o controle manda") }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(150); runCatching { first.requestFocus() } }
    // Espera o botão por até 8 segundos
    LaunchedEffect(waiting) { if (waiting != null) { delay(8000); if (waiting != null) { waiting = null; notice = "Tempo esgotado — nada foi trocado." } } }

    Column(
        Modifier.fillMaxSize().background(Color(0xFF0C0C14))
            .onPreviewKeyEvent { e ->
                if (e.type == KeyEventType.KeyDown) {
                    val k = e.nativeKeyEvent; val d = k.device
                    lastKey = "Último botão: ${KeyEvent.keyCodeToString(k.keyCode).removePrefix("KEYCODE_")} (${k.keyCode}) · " +
                        "aparelho: ${d?.name ?: "?"} · fabricante 0x${Integer.toHexString(d?.vendorId ?: 0)} · controle nº ${d?.controllerNumber ?: 0} · " +
                        "visto como ${Pad.of(d).label}"
                }
                val w = waiting ?: return@onPreviewKeyEvent false
                // Capturando: o próximo botão apertado (de qualquer controle) vira o botão da ação
                if (e.type == KeyEventType.KeyDown) {
                    val code = e.nativeKeyEvent.keyCode
                    if (code == KeyEvent.KEYCODE_HOME) return@onPreviewKeyEvent false
                    // direcional e Voltar (no PS4) cancelam: não dá para trocar o direcional
                    if (!GameSettings.canAssign(code) || (pad == Pad.PS4 && code == KeyEvent.KEYCODE_BACK)) {
                        waiting = null; notice = "Cancelado (o direcional não pode ser trocado)."; return@onPreviewKeyEvent true
                    }
                    GameSettings.assign(context, pad, w, code)
                    notice = "${w.label} → ${GameSettings.keyName(code, pad)}"
                    waiting = null; refresh++
                }
                true
            },
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 40.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Controles", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Escolha a ação e aperte o botão que vai fazer ela. Os dois controles funcionam juntos (jogador 1 e jogador 2).",
                    color = Color(0xFFB4B4C4), fontSize = 13.sp,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Pad.entries.forEach { p ->
                    FocusBox(Modifier.width(220.dp).height(48.dp), focusedScale = 1.03f, onClick = { pad = p; waiting = null; notice = null; refresh++ }) { focused ->
                        Box(
                            Modifier.fillMaxSize().background(
                                if (pad == p) ArcadiaColors.Accent else if (focused) Color(0xFF2A2A40) else Color(0x1AFFFFFF), RoundedCornerShape(10.dp),
                            ),
                            contentAlignment = Alignment.Center,
                        ) { Text(p.label, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }
        Row(Modifier.fillMaxSize().padding(start = 40.dp, end = 40.dp, bottom = 20.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            // Desenho do controle com o botão da ação escolhida aceso
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val physical = remember(pad, selected, refresh) { GameSettings.physicalFor(context, pad, selected) }
                Box(Modifier.fillMaxWidth().aspectRatio(1.6f).background(Color(0xFF14141F), RoundedCornerShape(16.dp)).padding(18.dp)) {
                    ControllerDrawing(pad, highlight = physical, modifier = Modifier.fillMaxSize())
                }
                val w = waiting
                Text(
                    when {
                        w != null -> "Aperte agora no ${pad.label} o botão para: ${w.label}"
                        notice != null -> notice!!
                        else -> "${selected.label}: ${GameSettings.keyName(physical, pad)}  ·  ${selected.role}"
                    },
                    color = if (w != null) Color(0xFFFFD36B) else Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                )
                Text("Dica: no fliperama, Ficha = colocar crédito e Options/Start = começar. \"Inserir 20 fichas\" coloca 20 de uma vez.",
                    color = Color(0xFF9090A4), fontSize = 13.sp)
                Text(lastKey, color = Color(0xFF7FD3FF), fontSize = 13.sp)
            }
            LazyColumn(Modifier.width(470.dp).fillMaxHeight(), contentPadding = PaddingValues(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                itemsIndexed(PadAction.entries.toList()) { i, a ->
                    val key = remember(pad, refresh) { GameSettings.keyName(GameSettings.physicalFor(context, pad, a), pad) }
                    FocusBox(
                        Modifier.fillMaxWidth().height(50.dp).then(if (i == 0) Modifier.focusRequester(first) else Modifier),
                        focusedScale = 1.02f, onFocused = { if (waiting == null) { selected = a; notice = null } },
                        onClick = { selected = a; waiting = a; notice = null },
                    ) { focused ->
                        Row(
                            Modifier.fillMaxSize().background(
                                if (waiting == a) Color(0xFF5A4A1A) else if (focused) Color(0xFF2A2A40) else Color(0x14FFFFFF), RoundedCornerShape(10.dp),
                            ).padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(actionName(a), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            Text(if (waiting == a) "aperte…" else key, color = Color(0xFFD6B46E), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                item {
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ActionButton("Restaurar padrão do ${pad.label}") { GameSettings.resetControls(context, pad); refresh++; notice = "Padrão restaurado" }
                        ActionButton("← Voltar", primary = true) { state.back() }
                    }
                }
            }
        }
    }
}

/** Nome da ação para a lista (o que ela faz no jogo). */
private fun actionName(a: PadAction): String = when (a) {
    PadAction.CROSS -> "Botão 1 (pular / confirmar)"
    PadAction.CIRCLE -> "Botão 2"
    PadAction.SQUARE -> "Botão 3 (atirar)"
    PadAction.TRIANGLE -> "Botão 4"
    PadAction.L1 -> "Botão 5 (L1)"
    PadAction.R1 -> "Botão 6 (R1)"
    PadAction.L2 -> "Botão 7 (L2)"
    PadAction.R2 -> "Botão 8 (R2)"
    PadAction.SHARE -> "Ficha / Select"
    PadAction.OPTIONS -> "Start (começar)"
    PadAction.L3 -> "L3"
    PadAction.R3 -> "R3"
    PadAction.COIN20 -> "Inserir 20 fichas"
    PadAction.MENU -> "Menu do Arcadia (pausa)"
}

/** Desenho simples do controle (formas próprias, sem marcas), com o botão [highlight] aceso. */
@Composable
fun ControllerDrawing(pad: Pad, highlight: Int, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width; val h = size.height
        val body = Color(0xFF2B2B38); val edge = Color(0xFF4A4A60); val on = Color(0xFFFFC94D); val off = Color(0xFF3C3C50)
        fun lit(code: Int) = code == highlight && highlight != 0
        fun fillFor(code: Int) = if (lit(code)) on else off
        // corpo
        val p = Path().apply {
            moveTo(w * 0.22f, h * 0.18f); lineTo(w * 0.78f, h * 0.18f)
            cubicTo(w * 0.93f, h * 0.18f, w * 0.99f, h * 0.55f, w * 0.97f, h * 0.82f)
            cubicTo(w * 0.95f, h * 0.98f, w * 0.80f, h * 0.98f, w * 0.74f, h * 0.80f)
            lineTo(w * 0.66f, h * 0.64f); lineTo(w * 0.34f, h * 0.64f); lineTo(w * 0.26f, h * 0.80f)
            cubicTo(w * 0.20f, h * 0.98f, w * 0.05f, h * 0.98f, w * 0.03f, h * 0.82f)
            cubicTo(w * 0.01f, h * 0.55f, w * 0.07f, h * 0.18f, w * 0.22f, h * 0.18f); close()
        }
        drawPath(p, body); drawPath(p, edge, style = Stroke(3f))
        // gatilhos e ombros
        fun shoulder(x: Float, y: Float, code: Int, label: String) {
            drawRoundRect(fillFor(code), Offset(x, y), Size(w * 0.16f, h * 0.07f), CornerRadius(12f))
            label(label, x + w * 0.08f, y + h * 0.05f, lit(code))
        }
        shoulder(w * 0.12f, h * 0.02f, KeyEvent.KEYCODE_BUTTON_L2, "L2")
        shoulder(w * 0.72f, h * 0.02f, KeyEvent.KEYCODE_BUTTON_R2, "R2")
        shoulder(w * 0.12f, h * 0.10f, KeyEvent.KEYCODE_BUTTON_L1, "L1")
        shoulder(w * 0.72f, h * 0.10f, KeyEvent.KEYCODE_BUTTON_R1, "R1")
        // direcional
        val dx = w * 0.20f; val dy = h * 0.40f; val s = w * 0.04f
        drawRect(fillFor(KeyEvent.KEYCODE_DPAD_UP), Offset(dx - s / 2, dy - s * 1.6f), Size(s, s * 1.1f))
        drawRect(fillFor(KeyEvent.KEYCODE_DPAD_DOWN), Offset(dx - s / 2, dy + s * 0.5f), Size(s, s * 1.1f))
        drawRect(fillFor(KeyEvent.KEYCODE_DPAD_LEFT), Offset(dx - s * 1.6f, dy - s / 2), Size(s * 1.1f, s))
        drawRect(fillFor(KeyEvent.KEYCODE_DPAD_RIGHT), Offset(dx + s * 0.5f, dy - s / 2), Size(s * 1.1f, s))
        // botões de ação
        val bx = w * 0.80f; val by = h * 0.40f; val r = w * 0.028f; val g = w * 0.055f
        val names = if (pad == Pad.PS4) listOf("△", "○", "✕", "□") else listOf("Y", "B", "A", "X")
        listOf(
            Triple(Offset(bx, by - g), KeyEvent.KEYCODE_BUTTON_Y, names[0]),
            Triple(Offset(bx + g, by), KeyEvent.KEYCODE_BUTTON_B, names[1]),
            Triple(Offset(bx, by + g), KeyEvent.KEYCODE_BUTTON_A, names[2]),
            Triple(Offset(bx - g, by), KeyEvent.KEYCODE_BUTTON_X, names[3]),
        ).forEach { (c, code, n) -> drawCircle(fillFor(code), r, c); label(n, c.x, c.y + r * 0.4f, lit(code)) }
        // analógicos (L3 / R3)
        val sl = Offset(w * 0.34f, h * 0.56f); val sr = Offset(w * 0.66f, h * 0.56f)
        drawCircle(fillFor(KeyEvent.KEYCODE_BUTTON_THUMBL), w * 0.05f, sl); label("L3", sl.x, sl.y + 8f, lit(KeyEvent.KEYCODE_BUTTON_THUMBL))
        drawCircle(fillFor(KeyEvent.KEYCODE_BUTTON_THUMBR), w * 0.05f, sr); label("R3", sr.x, sr.y + 8f, lit(KeyEvent.KEYCODE_BUTTON_THUMBR))
        // botões do meio
        if (pad == Pad.PS4) {
            drawRoundRect(fillFor(KeyEvent.KEYCODE_BUTTON_SELECT), Offset(w * 0.31f, h * 0.27f), Size(w * 0.05f, h * 0.05f), CornerRadius(8f))
            label("Share", w * 0.335f, h * 0.25f, lit(KeyEvent.KEYCODE_BUTTON_SELECT))
            val opt = if (lit(KeyEvent.KEYCODE_MENU)) KeyEvent.KEYCODE_MENU else KeyEvent.KEYCODE_BUTTON_START
            drawRoundRect(fillFor(opt), Offset(w * 0.64f, h * 0.27f), Size(w * 0.05f, h * 0.05f), CornerRadius(8f))
            label("Options", w * 0.665f, h * 0.25f, lit(opt))
            drawRoundRect(Color(0xFF1E1E2A), Offset(w * 0.40f, h * 0.22f), Size(w * 0.20f, h * 0.20f), CornerRadius(14f))
            label("touchpad", w * 0.50f, h * 0.33f, false)
            drawCircle(fillFor(KeyEvent.KEYCODE_BUTTON_MODE), w * 0.022f, Offset(w * 0.50f, h * 0.50f))
            label("PS", w * 0.50f, h * 0.505f + 6f, lit(KeyEvent.KEYCODE_BUTTON_MODE))
        } else {
            drawCircle(fillFor(KeyEvent.KEYCODE_BACK), w * 0.025f, Offset(w * 0.40f, h * 0.36f)); label("Voltar", w * 0.40f, h * 0.30f, lit(KeyEvent.KEYCODE_BACK))
            drawCircle(Color(0xFF1E1E2A), w * 0.032f, Offset(w * 0.50f, h * 0.30f)); label("Home", w * 0.50f, h * 0.23f, false)
            drawCircle(fillFor(KeyEvent.KEYCODE_BUTTON_START), w * 0.025f, Offset(w * 0.60f, h * 0.36f)); label("Start", w * 0.60f, h * 0.30f, lit(KeyEvent.KEYCODE_BUTTON_START))
        }
    }
}

private fun DrawScope.label(text: String, x: Float, y: Float, lit: Boolean) {
    val paint = android.graphics.Paint().apply {
        isAntiAlias = true; textAlign = android.graphics.Paint.Align.CENTER
        textSize = size.width * 0.026f; isFakeBoldText = true
        color = if (lit) android.graphics.Color.BLACK else android.graphics.Color.rgb(220, 220, 232)
    }
    drawContext.canvas.nativeCanvas.drawText(text, x, y, paint)
}
