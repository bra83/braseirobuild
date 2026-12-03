# Braseiro Numenera 0.9.0-rc2

Aplicativo Android (WebView + Java) e versão web local para jogar **Numenera clássico (2013)** em português brasileiro. Importe backups `braseiro.cypher.save.v1` ou fichas `braseiro-hero-v1` normalmente; a assinatura atual é de desenvolvimento/RC (`ANDROID_DEBUG_KEYSTORE`).

## Campanhas e Aventuras
Na abertura, selecione a campanha ou aventura desejada:
- **A ponte que se lembra** (cenário demonstrativo Vale dos Ecos, 19 hexes).
- **A Nave Semeadora** (Cap. 26 do livro básico BR, com dois percursos reais: *Resgate e Destruição* e *Furtivo / Ordem da Verdade*).
- **Sandbox: Estradas do Baluarte** (exploração livre a partir de Qi).
O gerenciador multi-campanha permite criar, abrir, arquivar e exportar backups JSON sem perda de fichas.

## Motor clássico, Fichas, Equipamentos e Combate
- **Motor independente offline (`rules-catalog.js` + `engine.js`):** 29 Focos clássicos (Graus 1–6), capacidades dos 3 Tipos (Glaive, Nano, Jack), 12 Descritores automatizados, 38 criaturas/PNJs (Cap. 15–16), 31 armas, 11 armaduras, escudos (+1 defesa de Velocidade), 5 pacotes de munição, cifras (com teste de sobrecarga), artefatos (com teste de esgotamento), esquisitices, repetição de d20 por 1 XP e transferência de itens entre heróis.
- **Combate tático 2D:** editor multiadversário com seleção do Bestiário Clássico, mapa SVG em metros (imediata ~3 m, curta ~15 m, longa ~30 m), efeitos especiais (atordoar, empurrar, desarmar), negociação e fuga.

## Mestre, Streaming SSE e Áudio (Kokoro Debug / Android TTS)
- **Mestre Humano Imersivo (`master-kernel.js`):** sugestões contextuais validadas, separação entre consulta de regra (`CONSULTA_REGRA`) e ação em cena, modos de companheiros (`jogador`, `mestre`, `curadoria`).
- **Gemini 3.8 Low com streaming SSE:** suporte a `streamGenerateContent?alt=sse` e `thinkingConfig: { thinkingLevel: "LOW" }` quando o modelo 3.8 é selecionado (a chave fica apenas em memória e nunca integra backups).
- **Kokoro Debug e TTS:** detecção prioritária de `com.k2fsa.sherpa.onnx.tts.engine.debug` e `.tts.engine`, fila incremental (`QUEUE_ADD`), seleção de voz Android/navegador e áudio ambiental por terreno/clima.

## Atlas Privado (25 milhas/hex), Mundo Vivo e Mídia
- **Atlas (`atlas-core.js`):** importe JSON `braseiro-atlas-v1` (até 6 MB) e imagem cartográfica local PNG/JPEG/WebP (até 6 MB), calibre com 2 centros + 3º ponto opcional de verificação (`calibrateAndVerify`), alterne Névoa de Guerra e consulte o Gazetteer do Nono Mundo. Para extrair mapas do acervo privado local, utilize `scripts/build-private-atlas.py`.
- **Mundo Vivo (`living-world.js`):** 6 facções canônicas (Cap. 14), calendário do Nono Mundo, encontros determinísticos por bioma, comércio em *shins*, coleta finita de componentes e oficina (desmontagem e fabricação).
- **Mídia (`media-store.js`):** geração via API Gemini Image (quando há chave), importação via galeria Android (`ACTION_OPEN_DOCUMENT`) e recebimento por compartilhamento (`ACTION_SEND`) para cenas e retratos.

## Desenvolvimento e Testes
Na pasta `numenera-vtt/`:
- Testes unitários e de isolamento offline: `node --test tests/engine.test.cjs` (134 testes)
- Testes E2E no Chromium: `CHROMIUM="$(which google-chrome)" /tmp/numenera-venv/bin/python tests/browser_test.py`
- Build e assinatura do APK: `bash scripts/build-sdk.sh` (gera `build/sdk/apk/Braseiro_Numenera_0.9.0-rc2.apk`, verificado com `apksigner`)
- Documentação de aceite e acervo: [MATRIZ_ACEITE_G01_G10.md](docs/MATRIZ_ACEITE_G01_G10.md) e manifesto privado do acervo.


## Auditoria RC2
Leia `docs/AUDITORIA_RC2.md` antes de considerar esta versão pronta. Ela corrige falhas críticas do RC1, mas permanece candidata não homologada. O pacote cartográfico privado revisado é separado do código. Os efeitos sem automação confirmada são apresentados como adjudicação manual. A geração do APK requer SDK 35; o APK RC1 não foi modificado.
