# RETOMADA — Braseiro Numenera / paridade D&D
Data 2026-12-02. Branch numenera/mesa-0.2; módulo numenera-vtt. Base existente 0.2.0, HEAD inicial 87b50e6a2cba524cfcefe3e3e374aa41455e09a5. Matriz D&D: dnd-normal/run247-mod005, commit d635da5330831a1aec2c8623d7efc7942b71ae43, 6.7.05-integral-stabilization-qa. Preservar applicationId br.com.braseiro.cypher, chave de storage, formato de backup e assinatura quando disponível. Não alterar D&D. Não copiar livros privados ao repositório público.
 
## Matriz inicial (P = parcial; N = não comprovado; C = comprovado por teste existente, não homologação)
| Frente D&D | Numenera atual | Entrega para paridade |
|---|---|---|
| Aventura / campanha | P: ponte original, próxima missão | múltiplas aventuras, sandbox, importação, retomada |
| Mestre IA / MasterOrchestrator / NarrativeTurnKernel | P: ações locais e Gemini | Mestre Humano Imersivo, memória e adjudicação, respostas separadas, fontes, propostas e timeout |
| Heróis / CharacterSheetGenerator | P: ficha fixa e companheiros | criação por tipo, descritor, foco, habilidades, perícias, progressão, importação JSON |
| Companhia / PartyDirector | P: controle por ficha e opiniões | autonomia, curadoria, ações validadas, personalidade, presença |
| Combate / CombatStateMachine | N | turnos, iniciativa, ataque e defesa, armadura, dano, trilha, efeitos, distância |
| Dados / DndRulesEngine | P: d20 determinístico no motor | recuperação, d6, XP, intrusões, testes manuais, exceções, regras por edição |
| Mundo Vivo / LivingWorldEngine | P: relógio | calendário Nono Mundo, clima, NPCs, economia, comércio, trabalho, coleta, acampamento |
| Guildas / relações | N | facções, reputação, relações, contratos |
| Mapa / viagem | P: 19 hex de cenário original, 25 mi | atlas real licenciado/importado, calibração, zoom, névoa, rotas, POIs, mapas locais |
| Missões | P: aventura de homologação | objetivos, secundárias, recompensas, continuidade |
| Diário | P: ramificação 18 registros | busca, crônica, TXT e PDFs, restauração consistente |
| Manuais / RAG | P: roteiro local | indexação de PDFs, citações página, PT-BR, leitor/importação, regras por edição |
| Tokens | P: retratos locais | importar/gerar retratos, compartilhamento Android, NPCs, criaturas e cenas |
| Áudio | P: TTS Android/browser, ambiente | Kokoro, Gemini TTS, vozes, canais, streaming textual sem JSON intermediário, volume/stop |
| Oficina / caldeirão / bastiões | N | fabricação, reparo, coleta, despensa, assentamentos conforme edição |
| Config / auditoria / mesa local / Mythic | P: configuração Gemini e backup | segurança, auditoria, oráculo, mesa local, backup e assinatura persistente |
 
## Alterações nesta sessão
- 13c214661270bc42e74999e74d4e421f1fc72bfc: API de recuperação (1 ação, 10min, 1h, 10h; d6+grau, alocação limitada, transação idempotente), intrusão oferecida (aceite +1 XP para ator e outro herói, recusa -1 XP). Campo opcional recoveryUsed preserva saves antigos.
- 2872faf645ea968d1fd57b7fc15c4846bede992c: testes de recuperação, intrusão, rejeições e duplicidade.
- 36 testes do arquivo executados com adaptador JS de node:test/assert em V8, 0 falhas; NÃO equivale a executar node --test real, browser, Android ou CI. Dois smoke tests adicionais passaram. 
- Referência de recuperação: https://cyphersrd.quest/03-rules/01-rules-of-the-game/ ; confirmar termos e exceções no livro clássico PT-BR privado.
- APIs ainda não estão ligadas à UI. Tempo de recuperação é pré-condição fornecida pelo chamador, não validado pelo relógio canônico nesta etapa. Trilha de dano, recuperação por condição, intrusão natural 1, avanço de grau e rerolls ainda requerem implementação/validação. Não apresentar como completo.
 
## Próximo bloco grande
1. Ler HEAD e ui.js, integrar recuperação ao relógio e ficha com seleção de distribuição após d6, intrusão oferecida com aprovação explícita e XP, sem alterar durante consulta; persistir e testar UI. Tratar relógio sem dupla contagem.
2. Implementar combate e trilha de dano; confirmar regras clássicas nos PDFs. Progredir catálogo por edição, sem inventar traduções oficiais.
3. Reexecutar toda suíte, verificar GitHub Actions e empacotamento Android. A versão permanece 0.2.0 até atualização consistente de scripts, Gradle e assinatura; debug key gerada em CI não é assinatura estável.
4. Expandir matriz por função/classe e manter status com evidência. Atualizar este arquivo a cada bloco e não repetir os blocos.
 
Acervo privado: [acervo privado, não publicado] . Escala de atlas: 25 milhas centro a centro de hex adjacente, regra de produto, não regra universal de Numenera. UI toda PT-BR. Meta: APK completo, homologação por suíte e aparelho real, paridade funcional com D&D, sem promessa de 100% sem evidência.

## Bloco 02 — integração de decisões na mesa
- f69f3f4: validação do contexto de recuperação e intrusão persistidas no save.
- 190bcce: ficha com recuperação d6 + grau, distribuição limitada às Reservas; avanço do relógio nos descansos; oferta manual de intrusão na aba Mestre, escolha do destinatário e aceite/recusa; bloqueio de ações enquanto a decisão está pendente. Não é ainda intrusão autônoma do narrador.
- 32ddaeb: quatro regressões adicionais para decisões persistentes, adulteração, simultaneidade e XP.
- 4066d24: roteiro Playwright de recuperação e intrusão após reload.
- 5a3a7fd: bloqueio de oferta manual sem outro personagem para distribuição de XP.
- 40 testes passaram por adaptador JS de node:test/assert em V8; sintaxe da UI verificada. Playwright, Android, CI e APK não executados nesta sessão. Ainda falta validar visualmente as telas, implementar trilha de dano e interrupção de descanso por eventos.
- Drive: listagem da pasta confirmou 43 PDFs, incluindo Maps of the Ninth World 1/2, Corebook, básico numenera.pdf, Player's Guide, Character Options 1/2, Bestiary 1/2, Guidebook, Technology Compendium, Jade Colossus, suplementos e aventuras. Conteúdo integral, paginação, edição e terminologia ainda não verificados; não publicar PDFs privados no GitHub.
- Próximo bloco: combate e trilha de dano com regras clássicas conferidas, integração à cena, testes de ataque/defesa/armadura, consulta à biblioteca. Depois criação/evolução de fichas e atlas canônico. Não repetir o bloco 02.

## Bloco 03 — combate clássico e marcador de dano
- Livro básico brasileiro numenera.pdf consultado via Drive: cap. 8, pp. 90–94, e resumo de armas/armadura pp. 16–17. Terminologia oficial: Potência, Velocidade, Intelecto, Margem, marcador de dano (sadio, enfraquecido, debilitado, morto).
- 2e169e5: combate por rodadas, iniciativa básica por grupos, ataques físicos, armas leves/médias/pesadas, defesa do jogador, dano/armadura, transbordamento entre Reservas, marcador de dano, recuperação e penalidades de Esforço.
- c9fcb06: aba Combate com encontro manual e inimigo de exemplo, seleção de arma, treino, recursos, Esforço, defesa e passagem de turno; persistência e diário.
- 0e18765 e 3762519: regressões e validação de integridade. Total 58 testes executados em adaptador JS V8, 0 falhas. Roteiro de navegador ampliado; NÃO executado aqui. CI/APK não confirmados.
- Limitações: iniciativa sem modificadores (empate adotado após adversário); UI admite um adversário cadastrado manualmente (motor aceita múltiplos); sem alcance, movimento, ações especiais, escolha entre dano e efeito especial, armaduras equipáveis e catálogo de criaturas; defesa debilitada simplificada, recuperação durante combate e de dano especial pendentes. Não é combate completo homologado. Próxima frente: ficha/criação e progressão, equipamento/armadura, combate integrado ao Mestre e catálogo de criaturas; validar contra livro e avançar para atlas real. Preservar aplicação e versão.

## Bloco 04/05 — criação e progressão
- b8c7f86: motor de bases de tipo e progressão por XP. 745af08: características iniciais verificadas no básico BR cap. 4, shins, limite de cifras, perícia de tipo, itens básicos e penalidades de armas para fichas novas, validação e importação.
- 89ad1a55: criação de herói e companheiros na UI, distribuição de seis pontos, seleção de Margem do Jack, campos de descritor/foco/habilidades manuais, progressão com confirmação de 4 XP e exportação/importação de fichas individuais. Compatibilidade com demonstração e backups anteriores.
- 47c230d: nove regressões novas, 67/67 passaram em adaptador JS V8; sintaxe JS verificada. Roteiro de navegador ampliado, não executado nesta sessão.
- Pendências: descritores e focos com efeitos automáticos, habilidades por grau, escolhas integrais de equipamento/cifras, perícia flexível, armadura clássica e UI de inventário, integração de perícias com todas as ações, CI/APK e assinatura. Limites de cifras exibidos, ainda sem adjudicação de sobrecarga. Dados de demonstração legados não migrados automaticamente.
- PRIORIDADE EXPLÍCITA DO USUÁRIO: APK equivalente ao D&D; atlas real dos dois PDFs Maps of the Ninth World, hex de 25 milhas centro a centro, coordenadas, terreno e POIs, mundo vivo, Mestre, áudio. O atlas de 19 hex é exclusivamente cenário de testes. Próximo bloco: infraestrutura do atlas real (importação privada, calibração por escala e coordenadas, dados por hex, POIs e integração ao relógio e viagens; não inventar cartografia). Não alterar escala sem base cartográfica; não publicar imagens privadas no repositório público. Depois continuar lacunas das fichas e combate.

## Blocos 06/07 — motor e integração cartográfica
- 001eea2: motor atlas-core.js independente, coordenadas axiais, 25 milhas, rotas ponderadas, POI com fonte e conversão de coordenadas para pixels.
- fa24f5b: entrada de expedição, validação de estado e descoberta por hex.
- 6f40e83 e b7c5f75: carregamento do motor no APK/web, importação JSON privada, seleção de destino, grade regional, viagem adjacente por rota, diário, POIs, contexto cartográfico no Mestre e isolamento dos NPCs e ações da demonstração.
- b263d5b: consulta e narração local sem referências da ponte em atlas importado; snapshots limitados por tamanho (até 18, orçamento aproximado de 1,8M caracteres).
- 643c4f0: oito regressões novas, total 75/75 aprovados em executor V8 adaptado; sintaxe JS verificada. Roteiro Playwright ampliado, não executado.
- Limitações: sem imagem oficial calibrada, sem catálogo canônico por hex, sem POIs oficiais mapeados, sem edição gráfica nem névoa completa; limite de importação 500 KB; POI visível antes de registro, descoberta manual. Não confundir a fixture QA com geografia oficial. Verificar CI/APK.
- Próximo bloco: obter os mapas privados em imagem ou PDF renderizável, calibrar a escala em pontos verificáveis e mapear POIs com fonte e página. Se as imagens continuarem indisponíveis, implementar importação de imagem local/calibração na UI e Mundo Vivo por hex sem inventar geografia; não ficar repetindo auditoria sem commits. 

## Bloco 08 — calibração visual e primeiro estado regional
- 2f81c8b: calibração por dois centros axiais, escala e rotação, projeção e polígonos; condições regionais determinísticas por terreno e janela de seis horas; visibilidade de POIs.
- 47fb831: importação local de imagem privada com fonte/página, sobreposição SVG calibrada, grade centralizada no grupo, clima regional, POIs privados ocultos em hex distante, contexto do Mestre sem POIs privados remotos.
- d1c1f5c: corrigido acesso ao atlas de demonstração pelo áudio ao retomar aplicativo em outro hex importado.
- a15fddc: cinco regressões novas, total 80/80 aprovados em executor V8 adaptado. Sintaxe JS verificada; renderização da página importada exercitada com DOM simulado e fixture sintética, sem segredo remoto. Cenário Playwright ampliado para calibração, reload e descoberta; não executado nesta sessão.
- Limites: imagem/calibração ficam no armazenamento local, fora do backup, máximo 700 KB; sem acesso visual aos PDFs oficiais nesta execução, sem afirmar coordenadas canônicas. Clima procedural é convenção da mesa, não regra oficial consultada nesta sessão. Não há Mundo Vivo completo, calendário de eventos, facções, comércio, criaturas nem mapa oficial já traçado. CI/APK/assinatura não confirmados.
- Próximo bloco: estado persistente de Mundo Vivo (eventos, NPCs/POIs dinâmicos, relógio, descanso/viagem), controles de Mestre e regras; melhorar armazenamento privado (IndexedDB e backup opcional) e cartografia oficial quando houver imagens verificáveis. Não reativar automação pausada pelo usuário.

## Bloco 09 — Mundo Vivo persistente
- 03a30dd: núcleo living-world.js com relógio, NPCs, facções, agenda, histórico, ocorrências e contexto local.
- 23dc4c2 e 82b2a4f: integração ao APK/web, aba Mundo Vivo, controles de Mestre, NPCs presentes por hex, eventos, espera, diário, backup/checkpoints e contexto restrito da IA.
- 118cc5e e 7928c72: movimentos adjacentes, desfechos de encontros persistidos, espera e descanso interrompidos antes do gasto de recuperação.
- cfcd046: dez regressões novas (90/90 no executor V8 adaptado, sem falhas); sintaxe JS e renderização da aba com DOM simulado verificadas. Roteiro Playwright ampliado para cadastro, agenda, reload, desfecho e mudança de presença; execução desta versão ainda não confirmada.
- CI anterior confirmado: commit 1496f97, workflow Numenera VTT Android 46969645668, job apk 143780358597, Node, build SDK, upload APK e etapa Python/Playwright aprovados; artefato 15653803057 não expirado no momento da consulta. Não confundir com o APK do bloco 09, ainda sem CI confirmado.
- Limites: agenda manual, sem dados canônicos oficiais, comércio, catálogo de criaturas ou eventos gerados autonomamente; viagens avaliam encontros na chegada (sem trajetória intermediária), não há editor completo de NPC/facção nem autorização multiusuário. Não houve nova consulta aos PDFs nesta sessão; sistema é convenção da mesa. Não houve alteração de applicationId, assinatura, Gradle ou módulo D&D.
- Próximo bloco: fichas e equipamentos completos (armadura, capacidades, especializações, alcance e ações de combate), com consulta direta ao básico brasileiro; depois biblioteca, eventos/encontros e mestre narrativo/TTS streaming. Corrigir regressões de CI antes de liberar APK definitivo. Automação permanece pausada.

## Bloco 10 — armadura clássica e combate tático
- Fonte conferida nesta sessão: livro básico BR numenera.pdf (Drive privado), cap. 4 (Prática em Armadura, Perícia Flexível e prática de armas), cap. 7 (equipamentos, tabela de armadura), cap. 8 (distâncias e movimento, pp. 99–100). Não republicar livro nem dados de licença pessoal.
- 8f5125f: catálogo 11 armaduras, compra/recebimento, vestir/remover, proteção acumulada, custos clássicos, treino de armadura, perícia flexível diária e correção de validação de inaptidão.
- 72d1efc: posições táticas opcionais em uma dimensão, alcance 3/15/30 m, passo imediato, movimento curto, teste de movimento longo, deslocamento inimigo, escolha de efeito especial em 19/20.
- 235fd73: interface de ficha/equipamento/combate, cobrança de desgaste quando relógio avança, perícia flexível no reconhecimento de terreno. Mantido modo de combate legado.
- 70e5aef: 14 regressões adicionais, 104/104 passaram em V8 adaptado, sem falhas. Sintaxe JS verificada. Roteiro Playwright ampliado, ainda não executado neste bloco.
- CI comprovado bloco 09: commit 86e08c3, workflow 46973367773, job 143793975879, Node/build/artefato/etapa Python aprovados; artefato 15655746757 disponível quando consultado. Não confundir com bloco 10.
- Limitações: 11 armaduras, não catálogo completo de equipamentos; prática em armadura identificada em habilidade registrada, não catálogo de manobras. Fadiga é cobrada no fim do avanço do relógio, frações reiniciam ao trocar armadura, insuficiência exige adjudicação. Alcance e classe de arma escolhidos manualmente; posições 1D, sem munições, sem movimentação parcial em falha, sem multi-inimigos na interface. Descritores, focos e habilidades ainda pendentes. Sem alteração de applicationId, assinatura ou D&D.
- Próxima frente: biblioteca de regras referenciada, catálogo de armas, descritores/focos e habilidades por grau em português, integração a testes/Mestre. Verificar CI e regressões, seguir com TTS textual streaming e atlas canônico. Automação permanece pausada.

## Bloco 11 — biblioteca, armas e descritores
- Fonte: livro básico BR privado, cap. 5 (descritores 47–51), cap. 7 (tabela armas p. 80), cap. 4 e cap. 8; conferido sumário para referências. Resumos autorais, nenhum PDF ou identificação de licença republicados.
- b050773: 31 armas e 5 pacotes de munição, aquisição, arma equipada, recarga em combate/fora, alcance e categoria automáticos, consumo e arremesso.
- c1885ac: 12 descritores clássicos selecionáveis na criação, bônus de Reserva/armadura/recuperação/shins, perícias/inaptidões, escolhas de conhecimento, treinamento de iniciativa. Fichas anteriores não migradas automaticamente; benefícios narrativos/itens extras manuais.
- 3814f16, 9f18346, 8a966c5: 20 verbetes locais em PT-BR, busca, aba Manuais, recuperação de referências para Mestre remoto e chat local, UI de armas/descritores.
- b3d051f: 13 novos testes, 117/117 aprovados no executor V8 adaptado, sem falhas; sintaxe JS verificada. Cenário Playwright ampliado, ainda não executado nesta sessão.
- CI bloco 10 confirmado no workflow 47002934604, conclusão success. Artefato: 15670698524 Braseiro-Numenera-0.2.0-APK. Não é APK do bloco 11.
- Limites: catálogo não contém escudos, equipamento geral, efeitos especiais integrais, recuperação de munição ou arremesso opcional; descritores têm benefícios parcialmente automatizados, categorias de perícia dependem de seleção/adjudicação; foco e habilidades por grau pendentes. Biblioteca é índice de resumos, não RAG integral dos 43 livros. Não modificar D&D, applicationId, assinatura ou automação.
- Próximo bloco: focos e capacidades por grau, catálogo de criaturas, aplicação de perícias por tarefa explícita, reforço do Mestre (contrato de turnos, streaming de texto/TTS sem narrar JSON), seguir atlas oficial e APK.

## Blocos 12 a 19 — Takeover integral para 0.9.0-rc1
- **Bloco 12 (`2f9f21dd6`):** `rules-catalog.js` (29 Focos Graus 1–6, capacidades de Glaive/Nano/Jack, 38 criaturas Cap. 15–16, escudos, bens gerais, cifras, artefatos, esquisitices, 9 regras tipadas); `engine.js` (`resolveRule`, `quoteAction`, `validateAction`, `commitAction`, `equipShield`, `useArtifact`, `cypherOverloadCheck`, `transferItem`, `rerollWithXp`, `useAbility`, combate tático 2D, efeitos especiais e negociação).
- **Bloco 13 (`c796960c5`):** `master-kernel.js` (`NarrativeGuardService`, `IntentClassifier`, `ActionSuggester` com 100% do corpus de aceite validado, `TurnDirector`, `PartyDirector`), ligado a `ui.js` com Gemini 3.8 Low (`thinkingConfig: { thinkingLevel: "LOW" }`) e streaming SSE (`streamGenerateContent?alt=sse`).
- **Bloco 14 (`807225394`):** `AndroidManifest.xml` (`<queries>` para Kokoro Debug/Release e `ACTION_SEND` `image/*`), `MainActivity.java` (TTS Kokoro Debug prioritário, `QUEUE_ADD`, `UtteranceProgressListener`, seleção de voz Android e `AndroidMedia` com `ACTION_OPEN_DOCUMENT`/`ACTION_SEND`), `sound.js` (`sanitizeForSpeech`, `speakStreamChunk`, ambiência por clima/terreno).
- **Bloco 15 (`3b9772629`, `e341db23a`):** `atlas-core.js` (`calibrateAndVerify` com 3º ponto independente, `fogVisible`, `NINTH_WORLD_GAZETTEER`) e `scripts/build-private-atlas.py` validado em `maps-1.pdf`; `living-world.js` (6 facções canônicas Cap. 14, calendário, encontros por bioma, comércio, coleta finita, oficina).
- **Bloco 16 (`7fd97c626`):** `media-store.js` (IndexedDB + `AndroidMedia` + Gemini Image API) e `adventures.js` (*A ponte que se lembra*, *A Nave Semeadora* Cap. 26 com 2 percursos, *Sandbox: Estradas do Baluarte*).
- **Blocos 17–19 (`aa91c05fd`, `2fb479da7` e atual):** manifesto privado do acervo (46 itens do Drive), `docs/MATRIZ_ACEITE_G01_G10.md`, CI corrigido para publicar APK somente após Playwright, bump para `0.9.0-rc1` (`versionCode 3`), ligação integral na UI (`ui.js`: multi-campanha, `nav-*`, comércio/coleta/oficina, facções/bioma, névoa/3º ponto, dados manuais, streaming TTS, importação de retrato Android e exportação TXT/MD), 134/134 testes Node e suíte E2E Chromium/Playwright aprovada.
- **Dependências externas para homologação 1.0 (G04, G06, G08, G09, G10):** push para `origin/numenera/mesa-0.2` (token da VM com 403), keystore permanente de release, chave Gemini real para 3.8 Low / geração de imagem e sessão física via ADB no Galaxy A57 com Kokoro Debug instalado.

