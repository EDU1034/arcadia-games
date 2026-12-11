package com.arcadiagames.tv.game

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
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
        setContent {
            ArcadiaTheme {
                PauseMenu(title) { action ->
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
        const val EXTRA_ACTION = "action"
        const val ACTION_CONTINUE = "continue"
        const val ACTION_SAVE = "save"
        const val ACTION_LOAD = "load"
        const val ACTION_RESET = "reset"
        const val ACTION_QUIT = "quit"
    }
}

@Composable
private fun PauseMenu(title: String, onAction: (String) -> Unit) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(100)
        runCatching { first.requestFocus() }
    }
    Box(
        Modifier.fillMaxSize().background(Color(0xCC000000)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .width(420.dp)
                .background(ArcadiaColors.Surface, RoundedCornerShape(16.dp))
                .padding(28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("PAUSADO", color = ArcadiaColors.AccentLight, fontSize = 13.sp, letterSpacing = 2.sp)
            Text(title, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
            ActionButton("Continuar", primary = true, modifier = Modifier.focusRequester(first)) { onAction(GameMenuActivity.ACTION_CONTINUE) }
            ActionButton("Salvar progresso") { onAction(GameMenuActivity.ACTION_SAVE) }
            ActionButton("Carregar progresso salvo") { onAction(GameMenuActivity.ACTION_LOAD) }
            ActionButton("Reiniciar o jogo") { onAction(GameMenuActivity.ACTION_RESET) }
            ActionButton("Sair do jogo") { onAction(GameMenuActivity.ACTION_QUIT) }
            Text("O progresso é salvo automaticamente ao sair.", color = ArcadiaColors.TextMuted, fontSize = 13.sp)
        }
    }
}
