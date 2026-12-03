# ECO — correção do bloqueio de entrega RC1
Execução 47029394026: lógica, Chromium, modelos e benchmark real dos novos perfis passaram. Testes Android: 38/39; falha em EcoPrivateLibraryTest.privateCitationRequiresLiteralOrderedFragmentsAndIdentity (linha 48).
Causa identificada: colunas de tabela virtual FTS4 sem afinidade de tipo; SQLite rawQuery fornece argumentos como strings, enquanto pagina pode estar armazenada como inteiro. Comparação explícita de inteiro em ambos os lados corrige a incompatibilidade sem remover filtro de SHA, arquivo, página, título, autoria ou conferência literal.
Teste original preservado; adicionada cobertura de pagina como texto e rejeição de SHA divergente.
Sem alteração de assinatura, dados, modelos ou pacote privado. Reexecução integral necessária para confirmar.
