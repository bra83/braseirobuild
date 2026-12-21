# Mestre conversacional D&D Normal — candidata de integração

Referência comportamental: registro de sessão Fugitivos de Strixhaven fornecido pelo jogador (15 páginas). O conteúdo da aventura não foi copiado para o aplicativo; os cenários abaixo são testes de comportamento, não roteiro.

## Bloco implementado
- Reenvio de até 12 pares completos (6 em economia) de turnos confirmados como mensagens user/model do Gemini; orçamento de 42 mil/18 mil caracteres. A linha atual continua sendo a única nova declaração.
- Histórico selecionado do diário da aventura atual, excluindo arquivos, consulta auxiliar, registros sem estrutura e duplicatas de ID. Abertura começa sem histórico.
- O Gemini conduz a ficção e propõe reações, pistas e personagens, enquanto o host continua responsável por dados físicos, mecânica, controle, persistência, posição e relógio. Não há segunda chamada.
- Quadro de situação dos heróis a partir das fichas salvas e modos de controle, slots, recursos e inventário estruturado. Opções distintas validadas visíveis, com descrição, sem impedir a ação livre.
- Preservação do protocolo v1, revisão de curadoria, mecanismos de combate, dados físicos e validações de Bárbara. O transporte de reparo não reutiliza a conversa como uma nova declaração.

## Aceitação funcional (requer Gemini real e Android)
1. Abertura na pousada canônica: heróis e NPCs corretos, clima coerente, sem teste antecipado; companheiros oferecem iniciativas identificadas e não executam atos arriscados antes de autorização.
2. Personagens separados em salão e pátio: narração distingue o foco, testes reais precedem o resultado e informação descoberta não passa a outro personagem até ser comunicada.
3. Resultados físicos de sucesso e falha: reação distinta, sem declarar sucesso automático, sem repetir a tentativa e sem bloquear a história sem motivo.
4. Pista revelada no fim de uma resposta: turnos seguintes citam o fato e a fala exata, mesmo depois de outro assunto.
5. Recursos e inventário: gastar um uso, recuperar item e transferir para outro personagem; quadro confere com os lançamentos confirmados da ficha. Nenhuma afirmação da prosa altera saldo por si.
6. Sugestões de companheiros: propostas específicas da cena, recursos existentes, riscos, liberdade de ação manual, curadoria solicita aprovação.
7. Consulta fora da narrativa: não muda relógio, mapa, dados, inventário, NPCs ou história. Teste pendente bloqueia execução das escolhas.
8. Reinício, restauração pelo diário e nova aventura: histórico reconstituído da aventura ativa; não usar cena arquivada nem resposta rejeitada.
9. Comparação qualitativa com a sessão de referência: pelo menos três sessões inéditas com ações livremente declaradas; revisar fidelidade mecânica, naturalidade, continuidade, opções, latência, TTS e ausência de regressões.

## Limites
A saída narrada de um LLM não pode receber certificação de 100% por teste estático. O histórico tem orçamento finito; o diário completo permanece persistido. Esta candidata não implementa uma fila nova de testes paralelos: testes dependentes continuam aguardando resolução local. Sem teste real da API e instalação física, não homologar.
