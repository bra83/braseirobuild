# ECO — bloco integrado de bibliografia e Qwen, 29/11/2026

- Corrigido fluxo de perspectivas pessoais: anteriormente apenas o relato era enviado ao modelo, embora a tela mostrasse teoria. Agora o payload inclui relato e referências integrais selecionadas, limitadas a 1800 caracteres por fonte e 4200 no conjunto; retorno deve declarar contagem correta e clinicalValidation=false.
- RAG pessoal agora recupera toda a coleção elegível em lotes, valida índices locais, converte para índices globais e reordena os 20 melhores candidatos. Sem busca simulada; cache exclusivo da biblioteca.
- A fundamentação distingue conferência conceitual por entrada, síntese editorial e referência pessoal declarada. Matriz de 168 registros preservada; 13 entradas têm registro de conferência conceitual, não certificação clínica.
- Quatro testes de regressão adicionados à suíte existente. Sem alterações de schema, backup, assinatura, package ID, dados do usuário ou modelos. Sem promoção a 1.0. CI e execução física pendentes até evidência.
- As demais entradas continuam disponíveis conforme política anterior; as 42 técnicas/roteiros de estudo não são reintroduzidas indiscriminadamente no RAG.
