package com.arcadiagames.tv.game

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.arcadiagames.tv.data.ArcadiaPaths
import com.arcadiagames.tv.data.CoreManager
import com.arcadiagames.tv.data.DeviceProfile
import com.arcadiagames.tv.data.GameSystem
import com.arcadiagames.tv.data.Systems
import com.swordfish.libretrodroid.GLRetroView
import com.swordfish.libretrodroid.GLRetroViewData
import com.swordfish.libretrodroid.ShaderConfig
import com.swordfish.libretrodroid.Variable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Tela do jogo: roda o emulador libretro embutido (LibretroDroid) em tela cheia.
 * - Carrega automaticamente o último progresso salvo (continuar de onde parou).
 * - Botão Voltar / Home do controle (ou Select + Start) abre o menu de pausa.
 * - Ao sair, salva o progresso e a memória do cartucho.
 */
class GameActivity : ComponentActivity() {

    private var retroView: GLRetroView? = null
    private lateinit var saves: SaveStore
    private var selectDown = false
    private var startDown = false
    private var loadingLabel: TextView? = null
    private var systemId: String = ""
    private var padMaps: Map<Pad, Map<Int, PadAction>> = emptyMap()
    private var crashFallback = false
    private var speed = 1
    /** Últimos estados do jogo (1 por segundo) para "voltar no tempo". */
    private val rewind = java.util.ArrayDeque<ByteArray>()
    private var rewindBytes = 0L
    private var rewindEnabled = false
    private var menuOpen = false
    @Volatile private var gameStarted = false

    private val menuLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val action = result.data?.getStringExtra(GameMenuActivity.EXTRA_ACTION) ?: GameMenuActivity.ACTION_CONTINUE
        menuOpen = false
        // Aplica sempre o que foi escolhido no menu (mesmo se saiu pelo botão Voltar).
        applySettings()
        if (result.resultCode == Activity.RESULT_OK) runAfterResume(action)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.arcadiagames.tv.data.CrashLog.install(this)
        com.arcadiagames.tv.data.CrashLog.markGame(this, intent.getStringExtra(EXTRA_TITLE).orEmpty())
        hideSystemBars()
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val baseSystem = intent.getStringExtra(EXTRA_SYSTEM)?.let { id ->
            Systems.byId(id) ?: intent.getStringExtra(EXTRA_CORE)?.let { core ->
                GameSystem(id, intent.getStringExtra(EXTRA_TITLE).orEmpty(), "", 0, "", emptySet(), core, 0xFF000000,
                    extractZip = false, buildbot = intent.getBooleanExtra(EXTRA_BUILDBOT, false))
            }
        }
        val gamePath = intent.getStringExtra(EXTRA_GAME_PATH)
        val originalPath = intent.getStringExtra(EXTRA_ORIGINAL_PATH) ?: gamePath
        // Arcade: o jogador pode ter escolhido outro emulador para este jogo (romsets diferentes).
        val chosen = if (baseSystem != null && originalPath != null && baseSystem.core in GameSettings.ARCADE_CORES)
            GameSettings.coreFor(this, originalPath)?.takeIf { it != baseSystem.core } else null
        val system = if (chosen != null) baseSystem!!.copy(core = chosen, buildbot = chosen != "fbneo") else baseSystem
        launchPath = originalPath; launchGamePath = gamePath
        if (system == null || gamePath == null || originalPath == null) {
            finish()
            return
        }

        saves = SaveStore(system, File(originalPath))
        systemId = system.id
        padMaps = Pad.entries.associateWith { GameSettings.padMap(this, it) }
        val coreFile = CoreManager(this).coreFile(system)
        currentCore = system.core
        com.arcadiagames.tv.data.CrashLog.markGame(
            this, "${intent.getStringExtra(EXTRA_TITLE).orEmpty()} — console: ${system.name} — núcleo: ${coreFile.name} — arquivo: ${File(originalPath).name}",
        )
        ArcadiaPaths.bios.mkdirs()

        val data = GLRetroViewData(this).apply {
            coreFilePath = coreFile.absolutePath
            gameFilePath = gamePath
            systemDirectory = ArcadiaPaths.bios.absolutePath
            savesDirectory = saves.dir.absolutePath
            variables = DeviceProfile.variables(system).map { Variable(it.key, it.value) }.toTypedArray()
            saveRAMState = saves.readSram()
            shader = GameSettings.beginLaunch(this@GameActivity, system.id).shader()
                .also { crashFallback = GameSettings.consumeCrashFallback(this@GameActivity) }
            preferLowLatencyAudio = true
            rumbleEventsEnabled = true
        }

        val view = GLRetroView(this, data).apply {
            isFocusable = false
            isFocusableInTouchMode = false
        }
        setupSurfaceSize(view)
        lifecycle.addObserver(view)
        retroView = view

        val root = FrameLayout(this)
        root.addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val label = TextView(this).apply {
            text = "Carregando ${intent.getStringExtra(EXTRA_TITLE).orEmpty()}…"
            setTextColor(0xFFFFFFFF.toInt())
            textSize = 20f
            setBackgroundColor(0xFF0D0D12.toInt())
            gravity = android.view.Gravity.CENTER
        }
        root.addView(label, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        loadingLabel = label
        setContentView(root)

        lifecycleScope.launch {
            view.getGLRetroErrors().collect { code -> showErrorAndExit(code, system.biosNote) }
        }
        lifecycleScope.launch {
            view.getGLRetroEvents().first { it is GLRetroView.GLRetroEvents.FrameRendered }
            gameStarted = true

            val fresh = intent.getBooleanExtra(EXTRA_FRESH, false) || crashFallback
            val state = if (fresh) null else withContext(Dispatchers.IO) { saves.readState() }
            if (state != null) {
                withContext(Dispatchers.IO) { runCatching { view.unserializeState(state) } }
            }
            loadingLabel?.let { root.removeView(it) }
            loadingLabel = null

            // Voltar no tempo: guarda um estado por segundo (até ~30 s / 96 MB). Desligado nos sistemas pesados.
            rewindEnabled = system.core !in setOf("mame2010", "mame2003_plus", "fbneo", "mupen64plus_next_gles3", "ppsspp", "flycast",
                "mednafen_saturn", "dolphin", "citra", "melonds", "dosbox_pure")
            if (rewindEnabled) launch {
                while (true) {
                    delay(1000)
                    if (menuOpen || isFinishing) continue
                    val st = withContext(Dispatchers.IO) { runCatching { view.serializeState() }.getOrNull() } ?: continue
                    if (st.isEmpty()) continue
                    rewind.addLast(st); rewindBytes += st.size
                    while (rewind.size > 30 || rewindBytes > 96L * 1024 * 1024) rewindBytes -= rewind.removeFirst().size
                }
            }

        }
    }

    private fun showErrorAndExit(code: Int, biosNote: String?) {
        val msg = when (code) {
            GLRetroView.ERROR_LOAD_LIBRARY -> "Não foi possível iniciar o emulador."
            GLRetroView.ERROR_LOAD_GAME -> "Não foi possível abrir o jogo." + (biosNote?.let { "\n$it" } ?: "")
            GLRetroView.ERROR_GL_NOT_COMPATIBLE -> "Este aparelho não suporta este sistema."
            GLRetroView.ERROR_SERIALIZATION -> "Não foi possível carregar o progresso salvo."
            else -> "Ocorreu um erro no emulador."
        }
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
        com.arcadiagames.tv.data.CrashLog.gameOk(this)
        if (code != GLRetroView.ERROR_SERIALIZATION) {
            // Erro de imagem: volta para o filtro simples na próxima vez.
            if (code == GLRetroView.ERROR_GL_NOT_COMPATIBLE) GameSettings.setFilter(this, systemId, VideoFilter.PIXELS)
            GameSettings.launchOk(this)
            finish()
        }
    }

    private fun openMenu() {
        menuOpen = true
        menuLauncher.launch(
            Intent(this, GameMenuActivity::class.java)
                .putExtra(GameMenuActivity.EXTRA_TITLE, intent.getStringExtra(EXTRA_TITLE))
                .putExtra(GameMenuActivity.EXTRA_SYSTEM, systemId)
                .putExtra(GameMenuActivity.EXTRA_SLOTS, Array(4) { saves.slotLabel(it + 1) })
                .putExtra(GameMenuActivity.EXTRA_SPEED, speed)
                .putExtra(GameMenuActivity.EXTRA_REWIND, rewindEnabled && rewind.isNotEmpty())
                .putExtra(GameMenuActivity.EXTRA_CORE, if (currentCore in GameSettings.ARCADE_CORES) currentCore else null)
        )
    }

    /**
     * Tela cheia sem borrão: o emulador desenha o jogo direto num quadro 4:3 em resolução alta
     * (2x a altura da tela, ex.: 2880x2160) e a TV reduz para a tela inteira — nada de esticar a imagem pronta.
     * Original: quadro do tamanho da tela, jogo na proporção certa.
     */
    private var startedFull = false
    private var startedHq = 1
    private var startedFilter: VideoFilter? = null

    /** Define o tamanho do quadro ANTES de o emulador começar (trocar com o jogo rodando derruba o emulador). */
    private fun setupSurfaceSize(view: GLRetroView) {
        startedFull = GameSettings.size(this, systemId) == ScreenSize.FULL
        startedHq = GameSettings.hqLevel(this).coerceIn(1, 2)
        startedFilter = GameSettings.filter(this, systemId)
        if (!startedFull) return
        // Tela cheia (wide) sempre usa o quadro 4:3 esticado; a qualidade só escolhe 1x ou 2x.
        val level = GameSettings.hqLevel(this).coerceIn(1, 2)
        runCatching {
            val m = resources.displayMetrics
            val h = minOf(m.widthPixels, m.heightPixels)
            val bh = (h * level).coerceAtMost(2160)
            view.holder.setFixedSize(bh * 4 / 3, bh)
        }
    }

    /** Mudança de tamanho feita no menu vale a partir da próxima vez que o jogo abrir. */
    private fun applyScreenSize() {
        val full = GameSettings.size(this, systemId) == ScreenSize.FULL
        val hq = GameSettings.hqLevel(this).coerceIn(1, 2)
        val filter = GameSettings.filter(this, systemId)
        if (full != startedFull || hq != startedHq || filter != startedFilter) restartWithNewVideo()
    }

    /** Imagem mudou no menu: salva onde está e reabre o jogo na hora, já com a imagem nova. */
    private fun restartWithNewVideo() {
        val orig = launchPath ?: return; val gp = launchGamePath ?: return
        val view = retroView ?: return
        Toast.makeText(this, "Aplicando a nova imagem…", Toast.LENGTH_SHORT).show()
        lifecycleScope.launch {
            withContext(Dispatchers.IO) { runCatching { saves.writeState(view.serializeState()) } }
            GameSettings.launchOk(this@GameActivity)
            com.arcadiagames.tv.data.CrashLog.gameOk(this@GameActivity)
            reopen(gp, orig)
        }
    }

    /** Fecha este jogo e abre de novo (o emulador só pode existir uma vez: espera o antigo fechar). */
    private fun reopen(gamePath: String, originalPath: String) {
        val app = applicationContext; val sys = systemId; val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        finish()
        overridePendingTransition(0, 0)
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ start(app, sys, gamePath, originalPath, title) }, 900)
    }

    /** Volta o jogo alguns segundos usando os estados guardados. */
    private fun rewindSeconds(sec: Int) {
        val view = retroView ?: return
        if (!rewindEnabled || rewind.isEmpty()) {
            Toast.makeText(this, "Voltar no tempo não está disponível neste jogo", Toast.LENGTH_SHORT).show(); return
        }
        var st: ByteArray? = null
        repeat(sec.coerceAtMost(rewind.size)) { st = rewind.removeLast().also { rewindBytes -= it.size } }
        val target = st ?: return
        lifecycleScope.launch(Dispatchers.IO) { runCatching { view.unserializeState(target) } }
        Toast.makeText(this, "⏪ Voltou $sec segundos", Toast.LENGTH_SHORT).show()
    }

    /** Aplica filtro, tamanho e controle escolhidos no menu. */
    private fun applySettings() {
        retroView?.shader = GameSettings.filter(this, systemId).shader()
        applyScreenSize()
        padMaps = Pad.entries.associateWith { GameSettings.padMap(this, it) }
    }

    /** As ações do menu rodam depois que o jogo volta a rodar (o emulador precisa estar ativo). */
    private fun runAfterResume(action: String) {
        val view = retroView ?: return
        lifecycleScope.launch {
            delay(250)
            when (action) {
                GameMenuActivity.ACTION_SAVE -> {
                    val ok = withContext(Dispatchers.IO) { runCatching { saves.writeState(view.serializeState()) }.isSuccess }
                    Toast.makeText(this@GameActivity, if (ok) "Progresso salvo" else "Não foi possível salvar", Toast.LENGTH_SHORT).show()
                }
                GameMenuActivity.ACTION_LOAD -> {
                    val state = withContext(Dispatchers.IO) { saves.readState() }
                    if (state == null) {
                        Toast.makeText(this@GameActivity, "Nenhum progresso salvo ainda", Toast.LENGTH_SHORT).show()
                    } else {
                        withContext(Dispatchers.IO) { runCatching { view.unserializeState(state) } }
                    }
                }
                GameMenuActivity.ACTION_RESET -> view.reset()
                GameMenuActivity.ACTION_REWIND -> rewindSeconds(10)
                GameMenuActivity.ACTION_CORE -> switchCore()
                GameMenuActivity.ACTION_APPLY -> applySettings()
                GameMenuActivity.ACTION_COIN -> { applySettings(); insertCoins(view) }
                GameMenuActivity.ACTION_QUIT -> {
                    GameSettings.launchOk(this@GameActivity)
                    com.arcadiagames.tv.data.CrashLog.gameOk(this@GameActivity)
                    finish()
                }
                else -> when {
                    action.startsWith("speed:") -> {
                        speed = action.removePrefix("speed:").toIntOrNull() ?: 1
                        view.frameSpeed = speed
                        Toast.makeText(this@GameActivity, if (speed > 1) "Acelerado ${speed}x" else "Velocidade normal", Toast.LENGTH_SHORT).show()
                    }
                    action.startsWith("saveslot:") -> {
                        val n = action.removePrefix("saveslot:").toIntOrNull() ?: 1
                        val ok = withContext(Dispatchers.IO) { runCatching { saves.writeSlot(n, view.serializeState()) }.isSuccess }
                        Toast.makeText(this@GameActivity, if (ok) "Salvo no slot $n" else "Não foi possível salvar", Toast.LENGTH_SHORT).show()
                    }
                    action.startsWith("loadslot:") -> {
                        val n = action.removePrefix("loadslot:").toIntOrNull() ?: 1
                        val st = withContext(Dispatchers.IO) { saves.readSlot(n) }
                        if (st == null) Toast.makeText(this@GameActivity, "Slot $n está vazio", Toast.LENGTH_SHORT).show()
                        else { withContext(Dispatchers.IO) { runCatching { view.unserializeState(st) } }; rewind.clear(); rewindBytes = 0 }
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        // Saiu do jogo normalmente: tira as marcas de "fechou no meio".
        GameSettings.launchOk(this)
        com.arcadiagames.tv.data.CrashLog.gameOk(this)
        super.onDestroy()
    }

    override fun onStop() {
        // Emulação já está pausada aqui: salva direto, sem passar pela thread do emulador.
        retroView?.takeIf { gameStarted }?.let { view ->
            runCatching { saves.writeSram(view.serializeSRAM(false)) }
            runCatching { saves.writeState(view.serializeState(false)) }
        }
        super.onStop()
    }

    private val shortPressDown = HashMap<Int, Long>()

    /** Se o botão veio de um aparelho que não é controle de jogo, refaz o evento como se viesse do controle conectado. */
    private fun asGamepad(e: KeyEvent): KeyEvent {
        if ((e.device?.controllerNumber ?: 0) > 0) return e
        val pad = android.view.InputDevice.getDeviceIds().firstOrNull { (android.view.InputDevice.getDevice(it)?.controllerNumber ?: 0) > 0 } ?: return e
        return KeyEvent(e.downTime, e.eventTime, e.action, e.keyCode, e.repeatCount, e.metaState, pad, e.scanCode, e.flags,
            android.view.InputDevice.SOURCE_GAMEPAD)
    }
    private var coining = false

    /** 20 fichas de uma vez. Ficha = Select do RetroPad (no MAME/Neo Geo é o botão de crédito). */
    private suspend fun insertCoins(view: GLRetroView) {
        if (coining) return
        coining = true
        Toast.makeText(this, "Colocando 20 fichas…", Toast.LENGTH_SHORT).show()
        repeat(COINS_PER_INSERT) {
            view.sendKeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BUTTON_SELECT, 0)
            delay(110)
            view.sendKeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BUTTON_SELECT, 0)
            delay(110)
        }
        coining = false
        Toast.makeText(this, "20 fichas inseridas. Aperte Start para começar.", Toast.LENGTH_LONG).show()
    }
    private var launchPath: String? = null
    private var launchGamePath: String? = null
    private var currentCore: String = ""

    /** Troca o emulador de arcade deste jogo e abre de novo (baixa o emulador se precisar). */
    private fun switchCore() {
        val orig = launchPath ?: return; val gp = launchGamePath ?: return
        val i = GameSettings.ARCADE_CORES.indexOf(currentCore)
        val next = GameSettings.ARCADE_CORES[(i + 1) % GameSettings.ARCADE_CORES.size]
        val base = Systems.byId(systemId) ?: GameSystem(systemId, "", "", 0, "", emptySet(), next, 0xFF000000, extractZip = false)
        val sys = base.copy(core = next, buildbot = next != "fbneo")
        Toast.makeText(this, "Trocando para ${GameSettings.coreLabel(next)}…", Toast.LENGTH_LONG).show()
        lifecycleScope.launch {
            val ok = runCatching { CoreManager(this@GameActivity).download(sys) {} }.isSuccess
            if (!ok) { Toast.makeText(this@GameActivity, "Não foi possível baixar o ${GameSettings.coreLabel(next)}", Toast.LENGTH_LONG).show(); return@launch }
            GameSettings.setCoreFor(this@GameActivity, orig, next)
            GameSettings.launchOk(this@GameActivity)
            com.arcadiagames.tv.data.CrashLog.gameOk(this@GameActivity)
            reopen(gp, orig)
        }
    }

    override fun dispatchKeyEvent(original: KeyEvent): Boolean {
        // Cada controle (PS4 ou Shield) tem a sua configuração; os dois funcionam juntos (jogador 1 e 2).
        val pad = Pad.of(original.device)
        val action = padMaps[pad]?.get(original.keyCode)
        if (action == PadAction.MENU) { if (original.action == KeyEvent.ACTION_UP) openMenu(); return true }
        if (action == PadAction.COIN20) {
            if (original.action == KeyEvent.ACTION_DOWN && original.repeatCount == 0) retroView?.let { v -> lifecycleScope.launch { insertCoins(v) } }
            return true
        }
        val mapped = action?.keyCode?.takeIf { it > 0 && it != original.keyCode }
        val event = if (mapped != null) KeyEvent(
            original.downTime, original.eventTime, original.action, mapped, original.repeatCount,
            original.metaState, original.deviceId, original.scanCode, original.flags, original.source,
        ) else original
        val code = event.keyCode
        val down = event.action == KeyEvent.ACTION_DOWN
        // Atalhos: segurar R3 acelera (3x); L3 volta 5 segundos.
        if (code == KeyEvent.KEYCODE_BUTTON_THUMBR && GameSettings.hotkeys(this)) {
            retroView?.frameSpeed = if (down) 3 else speed; return true
        }
        if (code == KeyEvent.KEYCODE_BUTTON_THUMBL && GameSettings.hotkeys(this)) {
            if (down && event.repeatCount == 0) rewindSeconds(5); return true
        }

        when (code) {
            // Menu de pausa: botão PS ou Voltar (ou Share + Options juntos).
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_BUTTON_MODE -> if (action == null) {
                if (event.action == KeyEvent.ACTION_UP) openMenu()
                return true
            }
            KeyEvent.KEYCODE_BUTTON_SELECT -> selectDown = down
            KeyEvent.KEYCODE_BUTTON_START -> startDown = down
        }
        if (selectDown && startDown) {
            selectDown = false
            startDown = false
            openMenu()
            return true
        }

        val view = retroView ?: return super.dispatchKeyEvent(event)
        // Start/Select: o emulador só aceita botão vindo de um "controle de jogo". No Shield o Options do PS4
        // pode chegar por outro aparelho (não conta como controle) — aí trocamos pelo controle conectado,
        // pelo caminho normal do emulador (o mesmo dos outros botões). E segura o toque 150 ms (jogo de console
        // lê o botão quadro a quadro).
        if (code == KeyEvent.KEYCODE_BUTTON_START || code == KeyEvent.KEYCODE_BUTTON_SELECT) {
            val ev = asGamepad(event)
            if (down) {
                if (event.repeatCount == 0) shortPressDown[code] = android.os.SystemClock.uptimeMillis()
                view.onKeyDown(code, ev)
            } else {
                val held = android.os.SystemClock.uptimeMillis() - (shortPressDown[code] ?: 0L)
                val wait = (150 - held).coerceAtLeast(0)
                if (wait == 0L) view.onKeyUp(code, ev) else window.decorView.postDelayed({ retroView?.onKeyUp(code, ev) }, wait)
            }
            return true
        }
        // Todos os botões passam como vindos de um controle de jogo reconhecido (senão o emulador ignora).
        val ev = asGamepad(event)
        val handled = when (event.action) {
            KeyEvent.ACTION_DOWN -> view.onKeyDown(code, ev)
            KeyEvent.ACTION_UP -> view.onKeyUp(code, ev)
            else -> false
        }
        return handled || super.dispatchKeyEvent(event)
    }

    /** Jogador (0 = jogador 1) do aparelho; se o Android não deu número de controle, usa o jogador 1. */
    private fun portOf(device: android.view.InputDevice?): Int = ((device?.controllerNumber ?: 0) - 1).coerceIn(0, 3)

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        val view = retroView ?: return true
        // Direcional (HAT) e analógicos mandados direto, no jogador certo — funciona mesmo quando o Android
        // não marca o controle com número (aí o emulador sozinho ignorava tudo).
        if (event.isFromSource(android.view.InputDevice.SOURCE_JOYSTICK) && event.action == MotionEvent.ACTION_MOVE) {
            val port = portOf(event.device)
            view.sendMotionEvent(GLRetroView.MOTION_SOURCE_DPAD, event.getAxisValue(MotionEvent.AXIS_HAT_X), event.getAxisValue(MotionEvent.AXIS_HAT_Y), port)
            view.sendMotionEvent(GLRetroView.MOTION_SOURCE_ANALOG_LEFT, event.getAxisValue(MotionEvent.AXIS_X), event.getAxisValue(MotionEvent.AXIS_Y), port)
            view.sendMotionEvent(GLRetroView.MOTION_SOURCE_ANALOG_RIGHT, event.getAxisValue(MotionEvent.AXIS_Z), event.getAxisValue(MotionEvent.AXIS_RZ), port)
            return true
        }
        view.onGenericMotionEvent(event)
        return true
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    companion object {
        private const val EXTRA_SYSTEM = "system"
        private const val EXTRA_GAME_PATH = "game_path"
        private const val EXTRA_ORIGINAL_PATH = "original_path"
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_FRESH = "fresh"
        private const val COINS_PER_INSERT = 20
        private const val EXTRA_CORE = "core"
        private const val EXTRA_BUILDBOT = "buildbot"

        fun start(context: Context, systemId: String, gamePath: String, originalPath: String, title: String, fresh: Boolean = false) {
            val sys = Systems.byId(systemId)
            context.startActivity(
                Intent(context, GameActivity::class.java)
                    .apply { if (context !is android.app.Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                    .putExtra(EXTRA_CORE, sys?.core)
                    .putExtra(EXTRA_BUILDBOT, sys?.buildbot == true)
                    .putExtra(EXTRA_FRESH, fresh)
                    .putExtra(EXTRA_SYSTEM, systemId)
                    .putExtra(EXTRA_GAME_PATH, gamePath)
                    .putExtra(EXTRA_ORIGINAL_PATH, originalPath)
                    .putExtra(EXTRA_TITLE, title)
            )
        }
    }
}
