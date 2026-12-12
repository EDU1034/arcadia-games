package com.arcadiagames.tv.game

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arcadiagames.tv.ui.ActionButton
import com.arcadiagames.tv.ui.ArcadiaTheme
import com.arcadiagames.tv.ui.ArcadiaColors
import kotlinx.coroutines.delay

/** Menu de pausa (abre por cima do jogo, que fica pausado enquanto ele está aberto). */
class GameMenuActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        val systemId = intent.getStringExtra(EXTRA_SYSTEM).orEmpty()
        val slots = intent.getStringArrayExtra(EXTRA_SLOTS) ?: arrayOf("vazio", "vazio", "vazio", "vazio")
        val speed = intent.getIntExtra(EXTRA_SPEED, 1)
        val canRewind = intent.getBooleanExtra(EXTRA_REWIND, false)
        val core = intent.getStringExtra(EXTRA_CORE)
        setContent {
            ArcadiaTheme {
                PauseMenu(title, systemId, slots, speed, canRewind, core) { action ->
                    setResult(Activity.RESULT_OK, Intent().putExtra(EXTRA_ACTION, action))
                    finish()
                }
            }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        setResult(Activity.RESULT_OK, Intent().putExtra(EXTRA_ACTION, ACTION_CONTINUE))
        finish()
    }

    companion object {
        const val EXTRA_TITLE = "title"
        const val EXTRA_SYSTEM = "system"
        const val ACTION_COIN = "coin"
        const val ACTION_REWIND = "rewind"
        const val EXTRA_SLOTS = "slots"
        const val EXTRA_SPEED = "speed"
        const val EXTRA_REWIND = "can_rewind"
        const val EXTRA_CORE = "arcade_core"
        const val ACTION_CORE = "switch_core"
        const val ACTION_APPLY = "apply"
        const val EXTRA_ACTION = "action"
        const val ACTION_CONTINUE = "continue"
        const val ACTION_SAVE = "save"
        const val ACTION_LOAD = "load"
        const val ACTION_RESET = "reset"
        const val ACTION_QUIT = "quit"
    }
}

private enum class MenuPage { MAIN, VIDEO, CONTROLS, SAVES }

@Composable
private fun PauseMenu(title: String, systemId: String, slots: Array<String>, speed: Int, canRewind: Boolean, core: String?, onAction: (String) -> Unit) {
    val context = LocalContext.current
    var page by remember { mutableStateOf(MenuPage.MAIN) }
    var changed by remember { mutableStateOf(false) }
    val first = remember { FocusRequester() }
    LaunchedEffect(page) {
        delay(100)
        runCatching { first.requestFocus() }
    }
    // Esperando o jogador apertar um botão para uma ação do controle
    var waiting by remember { mutableStateOf<PadAction?>(null) }
    var refresh by remember { mutableStateOf(0) }

    Box(
        Modifier.fillMaxSize().background(Color(0xCC000000))
            .onPreviewKeyEvent { e ->
                val w = waiting ?: return@onPreviewKeyEvent false
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent true
                val code = e.nativeKeyEvent.keyCode
                if (code == android.view.KeyEvent.KEYCODE_BACK) { waiting = null; return@onPreviewKeyEvent true }
                GameSettings.assign(context, w, code)
                waiting = null; refresh++; changed = true
                true
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .width(if (page == MenuPage.MAIN) 440.dp else 620.dp)
                .background(ArcadiaColors.Surface, RoundedCornerShape(16.dp))
                .padding(26.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            when (page) {
                MenuPage.MAIN -> {
                    Text("PAUSADO", color = ArcadiaColors.AccentLight, fontSize = 13.sp, letterSpacing = 2.sp)
                    Text(title, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
                    ActionButton("Continuar", primary = true, modifier = Modifier.focusRequester(first)) { onAction(if (changed) GameMenuActivity.ACTION_APPLY else GameMenuActivity.ACTION_CONTINUE) }
                    ActionButton("🪙  Inserir 20 fichas (créditos)") { onAction(GameMenuActivity.ACTION_COIN) }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        val next = when (speed) { 1 -> 2; 2 -> 4; else -> 1 }
                        ActionButton("⏩  Acelerar: ${if (speed > 1) "${speed}x" else "não"}") { onAction("speed:$next") }
                        if (canRewind) ActionButton("⏪  Voltar 10 s") { onAction(GameMenuActivity.ACTION_REWIND) }
                    }
                    if (core != null) {
                        ActionButton("🕹  Emulador: ${GameSettings.coreLabel(core)} — trocar") { onAction(GameMenuActivity.ACTION_CORE) }
                        Text("Se o jogo não abrir ou mostrar \"ROM missing\", troque o emulador.", color = ArcadiaColors.TextMuted, fontSize = 12.sp)
                    }
                    ActionButton("💾  Slots de save (4)") { page = MenuPage.SAVES }
                    ActionButton("🖥  Imagem e resolução") { page = MenuPage.VIDEO }
                    ActionButton("🎮  Controle (padrão PS4)") { page = MenuPage.CONTROLS }

                    ActionButton("Reiniciar o jogo") { onAction(GameMenuActivity.ACTION_RESET) }
                    ActionButton("Sair do jogo") { onAction(GameMenuActivity.ACTION_QUIT) }
                    Text("Ficha: Share · Começar: Options (Start) · Menu: botão PS ou Voltar.\nO progresso é salvo automaticamente ao sair.", color = ArcadiaColors.TextMuted, fontSize = 13.sp)
                }
                MenuPage.VIDEO -> {
                    Text("IMAGEM E RESOLUÇÃO", color = ArcadiaColors.AccentLight, fontSize = 13.sp, letterSpacing = 2.sp)
                    Text("Filtro", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    val curF = remember(refresh) { GameSettings.filter(context, systemId) }
                    VideoFilter.entries.forEachIndexed { i, f ->
                        OptionRow(f.label, f.hint, selected = f == curF, modifier = if (i == 0) Modifier.focusRequester(first) else Modifier) {
                            GameSettings.setFilter(context, systemId, f); refresh++; changed = true
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("Tamanho na tela", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    val curS = remember(refresh) { GameSettings.size(context, systemId) }
                    ScreenSize.entries.forEach { sz ->
                        OptionRow(sz.label, sz.hint, selected = sz == curS) { GameSettings.setSize(context, systemId, sz); refresh++; changed = true }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("Qualidade do quadro (tela cheia)", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    val curQ = remember(refresh) { GameSettings.hqLevel(context) }
                    OptionRow("Normal (Full HD)", "Mais leve e estável", selected = curQ <= 1) { GameSettings.setHqLevel(context, 1); refresh++; changed = true }
                    OptionRow("Ultra HD (2x)", "Mais nítido; se algum jogo fechar, o app volta sozinho para o Normal", selected = curQ >= 2) { GameSettings.setHqLevel(context, 2); refresh++; changed = true }
                    Text("A qualidade e o tamanho valem quando o jogo abrir de novo.", color = ArcadiaColors.TextMuted, fontSize = 12.sp)
                    ActionButton("← Voltar", primary = true) { page = MenuPage.MAIN }
                }
                MenuPage.SAVES -> {
                    Text("SLOTS DE SAVE", color = ArcadiaColors.AccentLight, fontSize = 13.sp, letterSpacing = 2.sp)
                    Text("Salve em qualquer ponto e volte depois. O progresso também é salvo sozinho ao sair.", color = ArcadiaColors.TextMuted, fontSize = 13.sp)
                    for (n in 1..4) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Slot $n", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(64.dp))
                            Text(slots[n - 1], color = ArcadiaColors.TextMuted, fontSize = 13.sp, modifier = Modifier.width(110.dp))
                            ActionButton("Salvar", modifier = if (n == 1) Modifier.focusRequester(first) else Modifier) { onAction("saveslot:$n") }
                            if (slots[n - 1] != "vazio") ActionButton("Carregar") { onAction("loadslot:$n") }
                        }
                    }
                    var hk by remember { mutableStateOf(GameSettings.hotkeys(context)) }
                    ActionButton("Atalhos R3 acelerar / L3 voltar: ${if (hk) "ligados" else "desligados"}") {
                        hk = !hk; GameSettings.setHotkeys(context, hk)
                    }
                    ActionButton("← Voltar", primary = true) { page = MenuPage.MAIN }
                }
                MenuPage.CONTROLS -> {
                    Text("CONTROLE · PADRÃO PS4", color = ArcadiaColors.AccentLight, fontSize = 13.sp, letterSpacing = 2.sp)
                    Text("Escolha uma ação e aperte o botão que você quer usar nela.", color = ArcadiaColors.TextMuted, fontSize = 13.sp)
                    PadAction.entries.forEachIndexed { i, a ->
                        val key = remember(refresh) { GameSettings.keyName(GameSettings.physicalFor(context, a)) }
                        OptionRow(
                            "${a.label}   →   $key", if (waiting == a) "Aperte agora o botão para: ${a.role}  (Voltar cancela)" else a.role,
                            selected = waiting == a, modifier = if (i == 0) Modifier.focusRequester(first) else Modifier,
                        ) { waiting = a }
                    }
                    ActionButton("Restaurar padrão PS4") { GameSettings.resetControls(context); refresh++; changed = true }
                    ActionButton("← Voltar", primary = true) { page = MenuPage.MAIN }
                }
            }
        }
    }
}

@Composable
private fun OptionRow(title: String, hint: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier.fillMaxWidth()
            .background(
                when { focused -> Color.White; selected -> ArcadiaColors.Accent.copy(alpha = 0.35f); else -> Color(0x22FFFFFF) },
                RoundedCornerShape(10.dp),
            )
            .border(if (selected) 2.dp else 0.dp, if (selected) ArcadiaColors.AccentLight else Color.Transparent, RoundedCornerShape(10.dp))
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = if (focused) Color(0xFF0D0D12) else Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(hint, color = if (focused) Color(0xFF3A3A48) else ArcadiaColors.TextMuted, fontSize = 12.sp)
        }
        if (selected) Text("✓", color = if (focused) Color(0xFF0D0D12) else ArcadiaColors.AccentLight, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
}
