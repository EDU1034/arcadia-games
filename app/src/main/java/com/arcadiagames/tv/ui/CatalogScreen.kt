package com.arcadiagames.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.arcadiagames.tv.data.Catalog
import com.arcadiagames.tv.data.CatalogGame
import com.arcadiagames.tv.data.Game
import com.arcadiagames.tv.data.Thumbnails
import kotlinx.coroutines.delay

/**
 * Catálogo: a lista completa dos jogos de cada plataforma, com capa.
 * Os que estão no HD aparecem marcados e abrem direto; os outros mostram só capa e nome.
 */
@Composable
fun CatalogScreen(state: AppState, startId: String? = null) {
    var platform by remember { mutableStateOf(Catalog.platforms.firstOrNull { it.id == startId } ?: Catalog.platforms.first()) }
    var onlyMine by remember { mutableStateOf(false) }
    val first = remember { FocusRequester() }
    var placed by remember { mutableStateOf(false) }
    LaunchedEffect(placed) { if (placed) { delay(80); runCatching { first.requestFocus() } } }

    // jogos do HD desta plataforma, pelo nome
    val mine: Map<String, Game> = remember(platform, state.library) {
        state.library.all.filter { Thumbnails.nameFor(it.system) == platform.libretro }
            .flatMap { g -> listOf(Catalog.key(g.file.nameWithoutExtension) to g, Catalog.key(g.title) to g) }
            .toMap()
    }
    val list by produceState<List<CatalogGame>?>(null, platform) { value = null; value = Catalog.load(platform) }
    val shown = list?.let { l -> if (onlyMine) l.filter { it.key in mine } else l }

    Row(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF0B0B16), Color(0xFF05050A))))) {
        // plataformas
        LazyColumn(
            Modifier.width(230.dp).fillMaxHeight().background(Color(0x22FFFFFF)),
            contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            item { Text("Catálogo", color = Color(0xFFFFD36B), fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(6.dp, 4.dp, 6.dp, 10.dp)) }
            items(Catalog.platforms, key = { it.id }) { p ->
                val sel = p == platform
                FocusBox(
                    (if (p == Catalog.platforms.first()) Modifier.onGloballyPositioned { placed = true }.focusRequester(first) else Modifier).fillMaxWidth().height(40.dp),
                    focusedScale = 1.03f, onFocused = { platform = p }, onClick = { platform = p },
                ) {
                    Box(Modifier.fillMaxSize().background(if (sel) Color(0x33FFFFFF) else Color.Transparent).padding(horizontal = 12.dp), contentAlignment = Alignment.CenterStart) {
                        Text(p.label, color = if (sel) Color.White else ArcadiaColors.TextSecondary, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        Column(Modifier.weight(1f).fillMaxHeight().padding(20.dp, 16.dp, 20.dp, 0.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(platform.label, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    val total = list?.size
                    Text(
                        if (total == null) "Baixando a lista de jogos…" else if (total == 0) "Não foi possível baixar a lista agora (sem internet?)"
                        else "$total jogos · ${list!!.count { it.key in mine }} no seu HD",
                        color = ArcadiaColors.TextSecondary, fontSize = 14.sp,
                    )
                }
                ActionButton(if (onlyMine) "Mostrar: só os meus" else "Mostrar: todos") { onlyMine = !onlyMine }
            }
            Spacer(Modifier.height(12.dp))
            if (shown != null) LazyVerticalGrid(
                GridCells.Adaptive(118.dp), Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp, top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(shown, key = { it.name }) { g ->
                    val have = mine[g.key]
                    CatalogCard(platform, g, have) {
                        if (have != null) state.play(have)
                        else state.showMessage("\"${g.title}\" não está no seu HD. Coloque o arquivo do jogo na pasta da plataforma e atualize a biblioteca.")
                    }
                }
            }
        }
    }
}

@Composable
private fun CatalogCard(p: Catalog.Platform, g: CatalogGame, have: Game?, onClick: () -> Unit) {
    Column(Modifier.width(118.dp)) {
        FocusBox(Modifier.width(118.dp).height(158.dp), onClick = onClick) {
            Box(Modifier.fillMaxSize().background(Color(0xFF181826))) {
                Text(g.title, color = Color(0x99FFFFFF), fontSize = 12.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.Center).padding(8.dp))
                val img by produceState<Any?>(have?.cover, g.name) { if (value == null) value = Catalog.cover(p, g) }
                if (img != null) AsyncImage(img, g.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                if (have != null) Box(
                    Modifier.align(Alignment.TopEnd).padding(5.dp).background(Color(0xE61DB954), RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
                ) { Text("NO HD", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold) }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(g.title, color = if (have != null) Color.White else ArcadiaColors.TextSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
