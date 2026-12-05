# Correção cumulativa da RC13 do Antigravity — Lampejo e Barreira

Aplicar sobre o APK RC13 original com SHA-256 de15debb9481a2fc48f66dbbfb4986976d5eafdc4273d485377500937a5541fb. Inclui as correções anteriores de Potencializar, Fúria, Mira Mortal, Luz Cortante e limites de Esforço. Não aplicar sobre a RC9 ou a antiga fonte RC13 anterior ao Antigravity. O pacote contém assets modificados e testes; não é uma versão instalável.

Referência: Numenera Corebook (2013), pp. 22, 37, 98. Lampejo aplica 2 pontos em raio imediato de 3 m, centro visível em alcance curto de 15 m; uma rolagem contra NPCs, defesas individuais dos PCs presentes na área; +2 por Esforço de dano e dano mínimo de 1 em caso de resistência quando houve Esforço para dano, descontada Armadura. Testes de defesa usam Velocidade, escolha da mesa para explosão. XP contabilizado somente ao confirmar toda a ação. Barreira: plano vertical de 3 × 3 m, nível 2 + Esforço, custo 3 de Intelecto + Esforço; dura aproximadamente 100 rodadas em combate e bloqueia trajetória e visão. Orientações X/Y na planta 2D, centro inteiro. Remoção por adjudicação registrada. Limitações: posicionamento fora de combate, efeitos em objetos sem ficha, barreiras horizontais/diagonais e destruição automática não implementados; demais capacidades e serviços reais Android/Gemini continuam pendentes. Não declarar homologação.

QA: copiar os testes sobre a árvore de QA da fonte anterior, apontando assets ao APK original com este overlay aplicado; manter scripts de atlas/áudio. ASSET_ROOT="$PWD/assets" node --test tests/*.test.cjs. 277 aprovados. python tests/area_barrier_browser.py: Chromium real com armazenamento e resultado dos dados simulados. Nenhum APK gerado.

## Correção de rota tática
Obstáculo remoto não força desvio pela grade quando o segmento direto está livre. Verificados isoladamente quatro cenários com o código de rota: caminho livre, mesma célula, obstáculo na trajetória e barreira. Adicionado teste de regressão Node. A suíte integral de 277 testes anterior não foi reexecutada nesta revisão; não gerar APK ainda.

## Efeito especial: empurrar
Deslocamento forçado não pode atravessar barreira ativa, obstáculo ou outro combatente vivo. Bloqueio mantém efeito pendente para escolha alternativa. Seis verificações isoladas do validador geométrico aprovadas; teste de integração Node adicionado, ainda não executado. Nenhum APK gerado.

## Capacidade marcial Pressionar
Validação compartilhada com efeito especial de empurrão. Ataque mantém dano/custo mesmo quando o deslocamento é bloqueado; evento registra resultado e motivo. Caso de posições coincidentes recebe direção determinística; limite do mapa não invalida o ataque. Oito verificações isoladas aprovadas; teste integrado requer catálogo do APK RC13 e permanece sem execução. Nenhum APK gerado.

## Integridade de turnos e modificadores
Ataques e defesas rejeitam recursos manuais fora de 0–2 antes do limite de bônus; defesa exige participação no combate; personagem morto não pode agir pelo turno. Três testes executados com motor integral e catálogo da árvore versionada anterior (não o catálogo extraído do APK RC13). Suíte RC13 completa ainda pendente. Nenhum APK gerado.

## Alcance, coordenadas e visibilidade
Validação do alcance também no combate abstrato; saves não podem misturar coordenadas 1D/2D; capacidades manuais e de debuff respeitam linha de visão no campo tático. Seis testes de entrada/turno executados com o motor e o catálogo versionado anterior (não extraído do APK RC13). Nenhum APK gerado.

## Reexecução da suíte sobre RC13 original — 05/12/2026
APK do Drive SHA-256 confirmado conforme manifesto. Overlay de quatro assets; engine reconstruído dos commits e SHA-256 idêntico ao GitHub (0db5c7e5cbe13ac496f8c7a7a6680a4c7065efcbfab360c513801b4a318e94b8). Scripts de atlas e áudio e testes recuperados do handoff. Node 22.16.0: 286 aprovados, 0 falhas, 0 ignorados, após corrigir a fixture de Pressionar para grau 5. Chromium: Lampejo/Barreira, Potencializar/Rejuvenescedor e ponte TTS simulada aprovados. Teste legado de mídia/áudio usa file:// bloqueado neste ambiente; não validado. Pressionar ainda não implementa movimento conjunto completo de atacante/alvo conforme descrição do catálogo; teste valida apenas colisão do empurrão atualmente automatizado. Não confundir suíte aprovada com homologação integral. DEX, API Gemini real e aparelho não verificados; nenhuma compilação.

## Pressionar: deslocamento conjunto
Atacante e alvo avançam pelo mesmo vetor curto de até 15 m escolhido na interface, mantendo distância relativa. Obstáculo/barreira/terceiro combatente em qualquer percurso impede o deslocamento de ambos, preservando dano e custo de ataque confirmado. Campo 2D usa segmento direto; 1D usa posição linear; chamadas antigas sem vetor mantêm padrão de 3 m. Referência: resumo do catálogo RC13, Character Options (2014), p. 9; não conferido contra texto integral nesta rodada. 288/288 Node aprovados e percurso Chromium com ponte de armazenamento e rolagem simuladas aprovado. Nenhum APK gerado.

## Retorno de imagens na interface RC13
Recuperação da fila no foco e ao voltar à visibilidade; confirmação protegida por ID e destino atual; troca de imagem bloqueada durante confirmação; fila vazia gravada explicitamente; adversários vivos disponíveis para reatribuição manual. Teste Chromium com imagem PNG real, ponte de compartilhamento, storage e MediaStore simulados: retorno, deduplicação, cena, descarte e adversário aprovados. 288/288 Node reexecutados. Não valida compartilhamento nativo nem API real. Nenhum APK gerado.

## Cancelamento e ciclo de vida TTS
Cancelamento tolera falha da ponte, aborta fetch de fallback e isola o callback de playback por sessão. Pausa da Activity encerra narração e restaura volume; retomada manual só informa sucesso após play confirmado. Chromium valida respostas atrasadas, substituição de narração, exceções nativas e pausa com áudio e ponte simulados. DEX classes2 original contém nomes dos métodos AndroidParity de TTS, ducking e mídia; inspeção de strings não comprova execução. 288/288 Node aprovados. Sem APK.

## Verificação reproduzível da RC13
Execute `python verify_rc13.py APK_ORIGINAL.apk HANDOFF_NUMENERA_RC13_COMPLETO.zip . pasta_nova --browser` a partir deste diretório, em Linux com Node 22, Python, Playwright e Chromium. O script valida hashes do APK, handoff, quatro assets originais e todos os arquivos modificados, extrai assets do APK para uma pasta nova e incorpora somente testes/scripts de QA do handoff. Não modifica nem gera APK. Reconstrução limpa: 288 testes Node aprovados e dez percursos Chromium selecionados aprovados (os seis primeiros no script e os quatro restantes executados individualmente após interrupção do comando externo). Navegador com storage e pontes simuladas, conforme cada teste; não valida Android físico, Gemini real, assinatura, reprodução nativa ou todos os percursos históricos. A fonte Java legada não é aplicada ao DEX RC13 por este procedimento.

## Ampliação da homologação web
Cinco percursos adicionais executados sobre a reconstrução limpa RC13: dados físicos originais (d20, d6, d100 e cancelamento, sem stub de resultado), capacidades marciais/cifras/recuperação, consequências de cifras, smoke de combate e mestre SSE simulado, e aceite de ficha Glint/Charon/retratos/cena/NPC/campo tático. Todos passaram. Verificador atualizado para 15 percursos, variável NUMENERA_ASSETS e contagem exata de testes, incluindo zero cancelados. O script atualizado foi reexecutado em pasta nova no modo Node (288/288); os 15 percursos foram verificados em execução anterior e cinco adicionais individuais sobre a mesma reconstrução, não em uma única chamada do script atualizado. A reprodução nativa Android, compartilhamento real Gemini, áudio nativo, API, assinatura e teste de mídia file:// continuam fora da validação. Nenhum asset funcional alterado ou APK gerado neste bloco.
