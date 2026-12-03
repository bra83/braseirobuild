# ECO — revisão integrada do RAG, Qwen e NLI
- Corrigida validação de fontes privadas no arquivamento: referência precisa coincidir com PDF, página, SHA-256, autoria e título do catálogo; fragmentos literais do excerto devem existir na página, na ordem correta. Sem acesso ao pacote a fonte exige revisão. Nenhum registro é removido.
- Geração integrada ganha perfil próprio com separação de relato, nota e teoria, e uma tentativa adicional quando faltarem referências ou grupos de fontes. Não arquiva automaticamente nem transforma hipóteses em fatos.
- NLI PT-BR não pontua PDF estrangeiro sem tradução avaliada; registra omissão explícita no plano de verificação e mantém o original.
- Limites de precisão neural não foram relaxados. Novos testes de regressão adicionados, ainda não executados. Nenhuma compilação intermediária solicitada. Sem mudança de assinatura, schema do cofre ou pacote v3.
- A qualidade real das novas saídas exige benchmark e testes físicos. Não equivale a homologação clínica ou revisão independente.
