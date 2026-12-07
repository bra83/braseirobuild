# CONSOLIDAÇÃO — 07/12/2026

Baseline operacional: Android 1.0.244 (10244), branch `fix/star-wars-consolidacao-20261207`. Não recriar a aplicação nem usar checkpoints antigos como fonte de substituição.

- Regressão do commit `cc6b7830a89653bf6858c5abcfa57eb58b65d108`: **3629/3629**; regressão e Vida aprovadas. Evidência: https://github.com/bra83/braseirobuild/actions/runs/47869120731. Novo bloco: integridade dos recibos do lustre e identidade do destinatário do cofre, fonte oficial e IDs de retirada; testes novos ainda não executados.

- Regressão confirmada do commit `62c031e8e3378aff552e307e7755afad3ef9b859`: **3626/3626**, 411 arquivos, zero falhas e skips, seis suítes de stress; job Vida também aprovado. Evidência: https://github.com/bra83/braseirobuild/actions/runs/47864753036. A rota Android dedicada foi adicionada, ainda não executada. Não confundir os três workflows históricos sem jobs com a regressão atual.

- Commit `89501d7b54ac32e305f7d9cb984056ecbe66a6c0`: regressão real 3610/3610, 407 arquivos (401 regulares e 6 stress), zero falhas/skip; Vida V2.2/importador/bundle também aprovados. Evidência: https://github.com/bra83/braseirobuild/actions/runs/47760094708.
- Correções subsequentes: renderização por textContent de razão do Mestre/perícia e legenda/retrato de personagem, sem interpolar esses campos em HTML; novos testes de contrato. Regressão do novo commit ainda a executar.
- Referência Drive P244 de 16/10/2026: a equivalência integral com ZIP histórico e a certificação editorial página a página continuam não demonstradas. Prioridades: SWE02 atos 2/3, iniciativa e assédios, combustível/carga e Krayt Fang, quatro outras aventuras e posições AoR com prova individual.
- Não houve Gradle/APK nesta consolidação; assinatura e upgrade sobre versão instalada, execução em aparelho e Kokoro real ainda não certificados.

---

# ATUALIZAÇÃO CANÔNICA — STAR WARS EDGE R54 P215 (14/10/2026)

**Autoridade de retomada: `HANDOFF_STAR_WARS_EDGE_R54_P215_2026-10-14.md` + ZIP P215.** Continuação real P214, 14/16 efeitos Holo-Park, 3.070/3.070 testes por arquivo, 6/6 stress, Java/Kokoro preservados, Android 1.0.215. **Sem APK/CI/homologação física ou certificação integral dos PDFs.** Histórico abaixo apenas para referência.

---

# ATUALIZAÇÃO CANÔNICA — STAR WARS EDGE R54 P149 (12/10/2026)

**Autoridade de retomada: `HANDOFF_STAR_WARS_EDGE_R54_P149_2026-10-12.md` + ZIP completo P149.** Versão 1.0.149, **1.775/1.775 testes regulares + 6/6 stress PASS**, Kokoro/TTS **27/27 PASS** (código). Cinco aventuras com preflight semântico, journal causal e três reaberturas. AoR **229/360 posições mecânicas**, 131 pendentes. Novas ações reais de defesa social e Desorientar com UI Android. **Sem APK/homologação em aparelho ou certificação integral dos PDFs.** Histórico abaixo apenas para referência.

---

# ATUALIZAÇÃO CANÔNICA — STAR WARS EDGE R54 P142 (11/10/2026)

**Autoridade de retomada: `HANDOFF_STAR_WARS_EDGE_R54_P142_2026-10-11.md` + ZIP completo P142.** Versão 1.0.142, regressão **1586/1586** + stress **6/6 PASS**, Kokoro/TTS **27/27 PASS** (código). Cinco aventuras com teste de integridade causal, relógios, objetivos, consequências, transição e três reaberturas. AoR **215/360 posições mecânicas**, 145 pendentes. **Sem APK/homologação Android ou certificação integral dos PDFs.** Histórico P141/P107 abaixo apenas para referência.

---

# ATUALIZAÇÃO CANÔNICA — STAR WARS EDGE R54 P141 (11/10/2026)

**Autoridade de retomada: `HANDOFF_STAR_WARS_EDGE_R54_P141_2026-10-11.md` + ZIP completo P141.** Versão 1.0.141, regressão 1554/1554 + stress 6/6 PASS, Kokoro/TTS 27/27 PASS (código), cinco grafos estruturalmente auditados, AoR 215/360 posições mecânicas. **Sem APK/homologação Android ou certificação integral dos PDFs.** O histórico abaixo permanece apenas para referência; não retomar P107.

---

# RETOMADA ATUAL — STAR WARS EDGE R54 P107

Baseline canônica: **P107**, derivada diretamente do checkpoint P106 validado do Google Drive.

## Regras de retomada
- Não recriar projeto.
- Não voltar para P106 ou anteriores como baseline operacional.
- Não usar GitHub como base de correção.
- Preservar EOTE / AOR / MIXED, Obligation, Duty/Contribution, Mundo Vivo, Sob um Sol Negro e Além da Orla.
- Regras determinísticas ficam no engine local; RAG não substitui mecânica.
- Android/Gradle/APK apenas no fechamento final explícito.

## Estado mecânico
- Matriz canônica: `MATRIZ_COBERTURA_MECANICA_REAL_STAR_WARS_P107.md`.
- 31/55 famílias JOGÁVEIS (56,4%).
- 34/55 famílias com engine determinístico real sem RAG (61,8%).
- P107 aprofunda talentos de combate EotE Core sem inflar a contagem de famílias.

## Evidência P107
- 1179/1179 testes regulares PASS.
- 6/6 stresses PASS.
- Total 1185/1185 PASS, 0 FAIL.
- Focal P107: 9/9 PASS.
- Sob um Sol Negro: 106/106 PASS.
- Além da Orla: 57/57 PASS.
- Bundle: 64 módulos; builders raiz/tools idênticos.
- Android/Gradle: NÃO EXECUTADO.
