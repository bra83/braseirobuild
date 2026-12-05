# ECO — plano de fechamento por blocos, 05/12/2026

## Regra de execução
Escopo congelado nos 42 critérios originais. Baseline documentada: 30/42 (71,43%). Não acrescentar módulos, modelos, livros ou critérios como condição arbitrária. Nenhum fechamento parcial conta. Não reabrir critério aprovado sem alteração relevante, regressão reproduzível ou erro material. Preservar assinatura, package ID, banco, backups, compatibilidade, idioma PT-BR e processamento local.

## Bloco 1 — encerramento técnico
- Reutilizar resultados já aprovados: regressão lógica/Chromium 47516592920; revisão de transcrição 47496764906; persistência SQLite/Robolectric 47516934429 (inclui reviewedTurnsSurviveNativeReopenWithoutChangingRawSpeech e 10 mil sessões).
- Comparativo ASR 47491920933: manter TAGARELA padrão. Nemotron experimental; não exigir download adicional. Benchmark sintético não é validação com falantes humanos.
- Corrigir somente falhas reproduzíveis e verificar o caminho alterado. QA rápido, persistência nativa e revisão de transcrição são workflows independentes, sem geração de APK. Alterações relevantes acionam suas suítes automaticamente; runs obsoletos da mesma suíte são substituídos.
- Gerar APK uma única vez no candidato final, com todos os gates da pipeline existente, incluindo assinatura permanente, verificação de certificado e inventário. A branch ativa só permite o job pesado por workflow_dispatch ou mensagem de commit [eco-release] (para acionar por push, atualizar o arquivo ECO_RELEASE_GATE.json junto ao commit de liberação). A aprovação automatizada do SHA candidato é obrigatória; não reutilizar APK anterior como se fosse o novo.
- Não desinstalar, limpar dados ou trocar a assinatura. Validar instalação por cima no A57 antes de afirmar compatibilidade física.

## Bloco 2 — A03, bibliografia
- Revisar apenas as atribuições do catálogo atual: 61 verbetes, 44 perspectivas, 14 capítulos/70 blocos. Usar a matriz documental existente, não refazer entradas com evidência suficiente.
- Priorizar os seis verbetes com classificação parcial: Amplificação, Outro, Real, Gozo, Preocupação materna primária e Atenção à incerteza. Para cada um, confrontar o conceito realmente exibido com trecho da obra citada; distinguir fonte complementar e edição alternativa. Verificar os registros privados já disponíveis e as lacunas de perspectivas/capítulos no mesmo lote.
- Registrar obra, edição/locador, evidência e limite; se acesso autorizado não disponível, explicitar lacuna, sem fingir leitura ou exigir coleção ilimitada. O status A03 só muda mediante cumprimento do critério original.

## Bloco 3 — validação física em uma rodada
Agrupar F04, F05, D05 e a parcela física de C08. Usar exclusivamente dados fictícios, áudio consentido de duas vozes, teste de GGUF e autoanálise/sonhos; comparar texto e falantes, duração, estabilidade, reabrir e verificar persistência. Usar os cinco fixtures de ECO_CIENTIFICA_CRITERIOS_20261129.json. Backup de teste deve ser restaurado em ambiente separado, nunca sobre o banco principal. Não afirmar resultados do A57 sem execução e evidência.

## Bloco 4 — parecer externo único
Agrupar B01, C06, C08 (pertinência), D02, E03, G04, H02 e H03 em um dossiê de revisão, reutilizando casos contrastantes dos 22 autores, benchmark de perguntas/sonhos, fontes e logs de segurança existentes. O benchmark 42/44 mede aceitação técnica, não fidelidade clínica. Revisor qualificado registra parecer, data e justificativas. Segurança requer revisão independente adequada, não mero checklist de IA. Não fabricar parecer. Rodadas podem ocorrer em paralelo à validação física.

## Fechamento
A entrega de software e a homologação científica são marcos distintos. Publicar candidato assinado e evidência dos testes técnicos, deixando os bloqueios externos transparentes; só declarar 42/42 após comprovação de todos os requisitos. Priorizar conclusão de A03 e release técnico, não novas funcionalidades. Percentual oficial continua no ledger original.
