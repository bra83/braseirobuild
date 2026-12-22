# 6.7.09 — Mesa conversacional e apresentação
- Regressão reproduzida pelo código: o botão de opiniões concatenava o prompt de agência/fichas à pergunta GM_HELP; todo o payload aparecia no histórico azul.
- O botão usa PLAYER_ACTION e consulta diegética congelada. Opiniões estruturadas são validadas por presença, modo de controle, ficha, firewall e ausência de teste pendente. A prosa da consulta de mesa não pode inventar interlocutores.
- O contrato de narração pede falas espontâneas específicas antes da decisão, sem custo ou execução implícita; o contexto da última resposta na cena permanece disponível para a autorização explícita seguinte. O host conserva a autoridade sobre resolução.
- Histórico azul mostra a última consulta primeiro; histórico completo e regras/fontes disponíveis sob demanda. Turnos antigos contaminados deixam de ser apresentados, sem limpeza destrutiva do banco. Perguntas genuínas preservadas.
- Companhia: Só nomes (padrão), Resumo e Detalhado; preferência por perfil, seleção local sem Gemini. Opções precedem fichas.
- Verificação local: análise sintática javac de 10 fontes Java sem erros. 13 testes puros executados com JSON-java 20240303 e adaptador mínimo de assertivas JUnit, incluindo seis testes anteriores de falas, três de fichas e quatro novos. Os dois casos adicionais de roteamento/congelamento dependem do projeto Android e seguem na suíte CI. Não equivale a teste de execução no A57 ou de qualidade de narração ao vivo do Gemini.

## Complemento de QA
- Schema de resposta explicita protocol_version=1 para que o host não descarte opiniões de envelopes incompatíveis. Propostas materiais zeradas quando a consulta é congelada.
- Acrescentados teste de protocolo e testes Robolectric dos cartões reais (nomes, menu nativo/persistência, histórico azul antigo). A análise sintática de 11 fontes Java passou; execução Android depende da CI desta revisão.
