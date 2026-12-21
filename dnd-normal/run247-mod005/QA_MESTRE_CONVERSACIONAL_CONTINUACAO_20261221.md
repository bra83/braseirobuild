# Mesa conversacional: continuidade de rolagens e bloqueio de persistência

Versão candidata 6.7.07. O run 50886351132 compilou fontes e iniciou testes, mas expirou na restauração do backup de bastião. Os dumps aos 10, 15 e 20 minutos do worker registraram o deadlock entre AuthorizedMechanicalEvidenceRegistry e CompiledContentMechanicsEngine; a thread principal mantinha evidência e esperava mecânica, enquanto braseiro-master-content mantinha mecânica e esperava evidência. Não se removeu nem enfraqueceu o gate de bastião.

- Ambos os registros compartilham o monitor reentrante do motor de mecânica. O bundle mantém esse monitor durante snapshot e restauração. As autoridades, fontes e validação de revisões permanecem inalteradas.
- Um pending_test vazio não pausa o fluxo. Cada pedido seguinte exige ator ativo e alvo concreto, conserva a declaração original, e acumula somente resultados de recibos confirmados. A identidade do novo teste é derivada no host; testes de mesmo ator/perícia/alvo já concluídos na declaração são recusados. O cartão de rolagem mostra quem rola, razão e testes anteriores.
- A rolagem anterior é consumida pelo commit existente, não quando o pedido é criado. O recibo fica reaproveitável se a resposta for recusada; não é preciso rolar novamente. O encadeamento usa o JSON de pending_test já persistido; sem migração de banco ou mudança no formato do backup.

## Verificação

- CompiledContentRegistryConcurrencyTest: verifica a ordem de aquisição sem induzir um deadlock permanente na suíte.
- DndSequentialRollContinuationTest: 7 casos de continuidade, identidade, histórico, rejeição e aceitação de testes distintos.
- A equivalência conversacional completa com Gemini não foi demonstrada; a interação ao vivo, o app no Android e os testes completos ainda precisam passar. Não é uma release homologada.
