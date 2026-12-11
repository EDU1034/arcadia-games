# Arcadia Games

Frontend de jogos retrô para **Android TV**, com cara de serviço de streaming e emuladores embutidos — não precisa instalar nada além do app.

- Tela inicial com destaque, prévia em vídeo e "Continuar jogando"
- Navegação por sistema (Nintendo, Sega, Sony, Arcade, Atari e outros) com L1/R1 para trocar de sistema
- Jogo em foco mostra vídeo, sinopse completa, ano, gênero e jogadores
- Emuladores libretro embutidos, baixados automaticamente na primeira vez que cada sistema é usado
- Progresso salvo automaticamente: o jogo volta exatamente de onde parou
- Menu de pausa no botão Voltar/Home do controle (ou Select + Start)

## Como usar

1. Instale o `ArcadiaGames.apk` (página **Releases** deste repositório).
2. Abra o app e permita o acesso aos arquivos.
3. Copie seus jogos para `Arcadia/roms/<sistema>` na memória do aparelho (a pasta é criada pelo app).
4. Aperte **Atualizar biblioteca**.

**Pen drive / HD externo:** crie no USB a pasta `Arcadia/roms/<sistema>` (ou `roms/<sistema>`,
o mesmo padrão do Batocera/ES-DE), copie os jogos e conecte na TV. O Arcadia lê direto do USB e
atualiza a biblioteca sozinho ao conectar ou remover. Capas e vídeos podem ficar no USB em
`Arcadia/media/<sistema>` (ou `media/<sistema>`). O progresso salvo fica sempre na memória interna.

Capas, vídeos e sinopses: coloque `gamelist.xml` (padrão EmulationStation, gerado pelo Skraper)
na pasta de roms de cada sistema, ou as mídias em `Arcadia/media/<sistema>/covers` e `videos`
com o mesmo nome do arquivo do jogo.

| Pasta | Sistema | Emulador |
|---|---|---|
| nes | Nintendo (NES) | FCEUmm |
| snes | Super Nintendo | Snes9x |
| n64 | Nintendo 64 | Mupen64Plus-Next |
| gb / gbc | Game Boy / Color | Gambatte |
| gba | Game Boy Advance | mGBA |
| nds | Nintendo DS | melonDS (precisa de BIOS) |
| 3ds | Nintendo 3DS | Citra (pesado) |
| mastersystem / megadrive / gamegear | Sega | Genesis Plus GX |
| segacd | Sega CD | Genesis Plus GX (precisa de BIOS) |
| psx | PlayStation | PCSX ReARMed |
| psp | PSP | PPSSPP |
| arcade / neogeo | Arcade / Neo Geo | FinalBurn Neo |
| mame | Arcade (MAME) | MAME 2003-Plus (romset 0.78) |
| atari2600 / atari7800 / lynx | Atari | Stella / ProSystem / Handy |
| pcengine / ngp / wonderswan | Outros | Mednafen |
| dos | PC (MS-DOS) | DOSBox Pure |

O Arcadia Games **não vem com jogos nem BIOS**. Use apenas jogos que você possui.

## Compilar

O GitHub Actions gera o APK a cada envio para a branch `main` (aba **Actions** e página **Releases**).
Localmente: Android Studio (JDK 17) → abrir a pasta do projeto → Run.

## Licença e créditos

Arcadia Games é software livre, licenciado sob a **GNU GPL v3** (arquivo `LICENSE`). É gratuito e
alguns emuladores usados (Snes9x, Genesis Plus GX, FinalBurn Neo, MAME 2003-Plus) têm licença **não comercial**:
o app não pode ser vendido.

- [LibretroDroid](https://github.com/Swordfish90/LibretroDroid) — frontend libretro para Android (GPL-3.0), de Filippo Scognamiglio
- [LemuroidCores](https://github.com/Swordfish90/LemuroidCores) — emuladores libretro compilados para Android
- Emuladores libretro: cada um mantém sua própria licença e autores (veja docs.libretro.com/development/licenses)
