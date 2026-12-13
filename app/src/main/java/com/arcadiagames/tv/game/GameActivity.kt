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
    private var controlMap: Map<Int, Int> = emptyMap()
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
        controlMap = GameSettings.controlMap(this)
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
        // moldura com a arte do jogo nas faixas pretas (desenhada por cima; não mexe no emulador)
        val sideInfo = SideArtInfo(
            intent.getStringExtra(EXTRA_TITLE).orEmpty(),
            intent.getStringExtra(EXTRA_COVER)?.let { java.io.File(it) }?.takeIf { it.exists() },
            intent.getStringExtra(EXTRA_LOGO)?.let { java.io.File(it) }?.takeIf { it.exists() },
            intent.getStringExtra(EXTRA_YEAR), intent.getStringExtra(EXTRA_COMPANY),
            intent.getStringExtra(EXTRA_THEME)?.let { java.io.File(it) }?.takeIf { it.exists() },
        )
        val sideCompose = androidx.compose.ui.platform.ComposeView(this).apply {
            isFocusable = false
            setContent { if (bars.value.first > 0f || bars.value.second > 0f) SideArt(sideInfo, bars.value.first, bars.value.second) }
        }
        root.addView(sideCompose, 1, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        setContentView(root)

        lifecycleScope.launch {
            view.getGLRetroErrors().collect { code -> showErrorAndExit(code, system.biosNote) }
        }
        lifecycleScope.launch {
            view.getGLRetroEvents().first { it is GLRetroView.GLRetroEvents.FrameRendered }
            gameStarted = true
            runCatching { watchBars(view) }

            val fresh = intent.getBooleanExtra(EXTRA_FRESH, false) || crashFallback
            val slot = intent.getIntExtra(EXTRA_SLOT, 0)
            // Fechou na última vez: o "onde parou" pode estar estragado — apaga para não fechar de novo.
            if (crashFallback) {
                withContext(Dispatchers.IO) { runCatching { saves.deleteState() } }
                // se este emulador já fechou ao voltar de onde parou, não tenta mais com ele
                if (lastLaunchResumed()) getSharedPreferences("game_settings", 0).edit().putBoolean("noresume_$currentCore", true).apply()
            }
            val state = when {
                slot in 1..4 && !crashFallback && !noAutoResume -> withContext(Dispatchers.IO) { saves.readSlot(slot) }
                fresh || noAutoResume -> null
                else -> withContext(Dispatchers.IO) { saves.readState() }
            }
            getSharedPreferences("game_settings", 0).edit().putBoolean("resumed_$currentCore", state != null).commit()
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

    /** Define o tamanho do quadro ANTES de o emulador começar (trocar com o jogo rodando derruba o emulador). */
    private fun setupSurfaceSize(view: GLRetroView) {
        startedFull = GameSettings.size(this, systemId) == ScreenSize.FULL
        android.util.Log.i("ArcadiaBars", "abrindo sistema=$systemId tamanho=${GameSettings.size(this, systemId)}")
        if (!startedFull) return
        val level = GameSettings.hqLevel(this)
        if (level <= 0) return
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
        if (full != startedFull) {
            Toast.makeText(this, "O novo tamanho de tela vale quando o jogo abrir de novo.", Toast.LENGTH_LONG).show()
            startedFull = full
        }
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
        controlMap = GameSettings.controlMap(this)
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
                GameMenuActivity.ACTION_COIN -> {
                    applySettings()
                    // 20 fichas de uma vez. Ficha = Select do RetroPad (no MAME/Neo Geo é o botão de crédito).
                    Toast.makeText(this@GameActivity, "Colocando 20 fichas…", Toast.LENGTH_SHORT).show()
                    repeat(COINS_PER_INSERT) {
                        view.sendKeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BUTTON_SELECT, 0)
                        delay(110)
                        view.sendKeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BUTTON_SELECT, 0)
                        delay(110)
                    }
                    Toast.makeText(this@GameActivity, "20 fichas inseridas. Aperte Options (Start) para começar.", Toast.LENGTH_LONG).show()
                }
                GameMenuActivity.ACTION_QUIT -> finish()
                else -> when {
                    action.startsWith("speed:") -> {
                        speed = action.removePrefix("speed:").toIntOrNull() ?: 1
                        view.frameSpeed = speed
                        Toast.makeText(this@GameActivity, if (speed > 1) "Acelerado ${speed}x" else "Velocidade normal", Toast.LENGTH_SHORT).show()
                    }
                    action.startsWith("saveslot:") -> {
                        val n = action.removePrefix("saveslot:").toIntOrNull() ?: 1
                        val ok = withContext(Dispatchers.IO) { runCatching { saves.writeSlot(n, view.serializeState()) }.isSuccess }
                        if (ok) snapshotSlot(view, n)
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
            if (!noAutoResume) runCatching { saves.writeState(view.serializeState(false)) }
        }
        super.onStop()
    }

    private val shortPressDown = HashMap<Int, Long>()

    /** Largura das faixas pretas (esquerda, direita), medida da imagem do jogo. */
    private val bars = androidx.compose.runtime.mutableStateOf(0f to 0f)

    private fun watchBars(view: GLRetroView) {
        lifecycleScope.launch {
            delay(2500)
            while (true) {
                BarDetector.measure(view) { l, r ->
                    android.util.Log.i("ArcadiaBars", "faixas esq=$l dir=$r tela=${view.width}x${view.height} sistema=$systemId tamanho=${GameSettings.size(this@GameActivity, systemId)}")
                    val (ol, or) = bars.value
                    if (kotlin.math.abs(l - ol) > 0.01f || kotlin.math.abs(r - or) > 0.01f) bars.value = l to r
                }
                delay(4000)
            }
        }
    }
    private var launchPath: String? = null
    private var launchGamePath: String? = null
    private var currentCore: String = ""

    /** MAME: voltar "de onde parou" sozinho fecha o emulador (o save do MAME não volta bem). Abre do começo. */
    private val noAutoResume: Boolean get() = currentCore.startsWith("mame") ||
        getSharedPreferences("game_settings", 0).getBoolean("noresume_$currentCore", false)

    /** A última abertura carregou um "onde parou"? (marcado antes de carregar, desmarcado ao sair bem) */
    private fun lastLaunchResumed(): Boolean = getSharedPreferences("game_settings", 0).getBoolean("resumed_$currentCore", false)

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
            start(this@GameActivity, systemId, gp, orig, intent.getStringExtra(EXTRA_TITLE).orEmpty())
            finish()
        }
    }

    override fun dispatchKeyEvent(original: KeyEvent): Boolean {
        // Botões trocados no menu de controle (o resto segue o padrão do PS4).
        // No Shield o Options do PS4 pode chegar como "Menu": vira o Start do jogo.
        val mapped = controlMap[original.keyCode]
            ?: if (original.keyCode == KeyEvent.KEYCODE_MENU) KeyEvent.KEYCODE_BUTTON_START else null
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
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_BUTTON_MODE -> {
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
        // Start/Select: o Shield às vezes manda "apertou e soltou" no mesmo instante (o Options chega como Menu).
        // O jogo de console lê o botão quadro a quadro e não vê um toque tão curto: segura pelo menos 150 ms.
        if (code == KeyEvent.KEYCODE_BUTTON_START || code == KeyEvent.KEYCODE_BUTTON_SELECT) {
            if (down) {
                if (event.repeatCount == 0) shortPressDown[code] = android.os.SystemClock.uptimeMillis()
            } else {
                val held = android.os.SystemClock.uptimeMillis() - (shortPressDown[code] ?: 0L)
                if (held < 150) {
                    val port = portFor(event)
                    window.decorView.postDelayed({ retroView?.sendKeyEvent(KeyEvent.ACTION_UP, retroKey(code), port) }, 150 - held)
                    return true
                }
            }
        }
        // Botões do jogo vão direto para o emulador, no jogador escolhido pela ordem em que cada controle
        // foi usado (o primeiro controle que apertar é o jogador 1). Antes o jogador vinha do número que o
        // Android dá ao controle: com o controle do Shield ligado junto, o do PS4 virava o jogador 2.
        if (KeyEvent.isGamepadButton(code) || code in DPAD_KEYS) {
            if (event.action == KeyEvent.ACTION_DOWN || event.action == KeyEvent.ACTION_UP) {
                if (event.repeatCount == 0) view.sendKeyEvent(event.action, retroKey(code), portFor(event))
            }
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    /** Foto da tela do jogo guardada junto do slot (aparece na aba Saves). Não mexe no jogo se falhar. */
    private fun snapshotSlot(view: GLRetroView, n: Int) {
        if (android.os.Build.VERSION.SDK_INT < 24) return
        runCatching {
            val w = view.width.coerceAtLeast(1); val h = view.height.coerceAtLeast(1)
            val bmp = android.graphics.Bitmap.createBitmap(w / 3, h / 3, android.graphics.Bitmap.Config.ARGB_8888)
            android.view.PixelCopy.request(view, bmp, { result ->
                if (result == android.view.PixelCopy.SUCCESS) Thread {
                    runCatching { saves.slotPicture(n).outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, it) } }
                }.start()
            }, android.os.Handler(android.os.Looper.getMainLooper()))
        }
    }

    private val DPAD_KEYS = setOf(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT)

    /** Tecla do Android -> tecla que o emulador entende (a mesma conversão que ele faz sozinho). */
    private fun retroKey(code: Int): Int = when (code) {
        // o emulador troca A<->B e X<->Y (o desenho do controle do Android é o contrário do RetroPad)
        KeyEvent.KEYCODE_BUTTON_A -> KeyEvent.KEYCODE_BUTTON_B
        KeyEvent.KEYCODE_BUTTON_B -> KeyEvent.KEYCODE_BUTTON_A
        KeyEvent.KEYCODE_BUTTON_X -> KeyEvent.KEYCODE_BUTTON_Y
        KeyEvent.KEYCODE_BUTTON_Y -> KeyEvent.KEYCODE_BUTTON_X
        else -> code
    }

    /** deviceId -> jogador (0 = jogador 1), na ordem em que cada controle foi usado. */
    private val ports = HashMap<Int, Int>()

    /** Consoles cujos jogos não usam analógico: o analógico do PS4 controla o direcional. */
    private val analogAsDpad: Boolean by lazy {
        val id = systemId.lowercase()
        val name = (Systems.byId(systemId)?.name ?: "").lowercase()
        listOf("atari", "lynx", "colecovision", "intellivision", "vectrex", "odyssey", "channel f").any { id.contains(it.replace(" ", "")) || name.contains(it) }
    }
    private var lastPort = 0
    private fun isPad(d: android.view.InputDevice?): Boolean =
        d != null && (d.sources and (android.view.InputDevice.SOURCE_GAMEPAD or android.view.InputDevice.SOURCE_JOYSTICK)) != 0

    private fun portFor(e: android.view.InputEvent): Int {
        // Botão que chega por um aparelho que não é controle (ex.: o Options do PS4 no Shield): vai para o último controle usado.
        if (!isPad(e.device)) return lastPort
        val p = ports.getOrPut(e.deviceId) { ports.size.coerceAtMost(3) }
        lastPort = p
        return p
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        val view = retroView ?: return true
        if (event.isFromSource(android.view.InputDevice.SOURCE_JOYSTICK) && event.action == MotionEvent.ACTION_MOVE) {
            val port = portFor(event)
            var hx = event.getAxisValue(MotionEvent.AXIS_HAT_X); var hy = event.getAxisValue(MotionEvent.AXIS_HAT_Y)
            // Atari (e outros sem analógico): o analógico esquerdo vira direcional
            if (analogAsDpad && hx == 0f && hy == 0f) {
                val ax = event.getAxisValue(MotionEvent.AXIS_X); val ay = event.getAxisValue(MotionEvent.AXIS_Y)
                hx = if (ax > 0.45f) 1f else if (ax < -0.45f) -1f else 0f
                hy = if (ay > 0.45f) 1f else if (ay < -0.45f) -1f else 0f
            }
            view.sendMotionEvent(GLRetroView.MOTION_SOURCE_DPAD, hx, hy, port)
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
        private const val EXTRA_SLOT = "slot"
        private const val EXTRA_COVER = "art_cover"
        private const val EXTRA_LOGO = "art_logo"
        private const val EXTRA_THEME = "art_theme"
        private const val EXTRA_YEAR = "art_year"
        private const val EXTRA_COMPANY = "art_company"
        private const val COINS_PER_INSERT = 20
        private const val EXTRA_CORE = "core"
        private const val EXTRA_BUILDBOT = "buildbot"

        fun start(
            context: Context, systemId: String, gamePath: String, originalPath: String, title: String, fresh: Boolean = false, slot: Int = 0,
            art: SideArtInfo? = null,
        ) {
            val sys = Systems.byId(systemId)
            context.startActivity(
                Intent(context, GameActivity::class.java)
                    .apply { if (context !is android.app.Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK) }
                    .putExtra(EXTRA_CORE, sys?.core)
                    .putExtra(EXTRA_BUILDBOT, sys?.buildbot == true)
                    .putExtra(EXTRA_FRESH, fresh)
                    .putExtra(EXTRA_SLOT, slot)
                    .putExtra(EXTRA_COVER, art?.cover?.absolutePath).putExtra(EXTRA_LOGO, art?.logo?.absolutePath)
                    .putExtra(EXTRA_THEME, art?.theme?.absolutePath).putExtra(EXTRA_YEAR, art?.year).putExtra(EXTRA_COMPANY, art?.company)
                    .putExtra(EXTRA_SYSTEM, systemId)
                    .putExtra(EXTRA_GAME_PATH, gamePath)
                    .putExtra(EXTRA_ORIGINAL_PATH, originalPath)
                    .putExtra(EXTRA_TITLE, title)
            )
        }
    }
}
