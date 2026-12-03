# Paridade D&D — bloco de dados físicos
Base Numenera: 95b3ad4da01d725869e48b98ec74f23292db54ea. Origem D&D: d635da5330831a1aec2c8623d7efc7942b71ae43.
O Work anterior produziu ZIP local não acessível nesta sessão. Esta branch preserva a RC2 e incorpora diretamente o renderer e o núcleo físico do D&D, sem alegar integração daquele ZIP.
- Dados: d20, d6, d100 (dois d10), física de colisão e repouso, áudio de impacto do renderer. O valor vindo do repouso alimenta o motor Cypher, sem um segundo sorteio.
- As chamadas de teste de cena, iniciativa, ataque, defesa, capacidades, repetição XP, movimento, negociação, recuperação e rolagem manual agora aguardam a mesa física. Cancelamento não confirma a ação.
- A suíte antiga usa um substituto de teste explicitamente para preservar fixtures mecânicas; a nova suíte browser usa o renderer real e a nova suíte Node usa o núcleo original.
- Não há APK neste bloco. A CI de paridade executa testes sem compilar.
- Ainda necessário: auditar rolagens dispensáveis (dificuldade zero/movimento/capacidade), configuração de temas e volume, voz, áudio ambiental, interface completa e migração nativa, atlas privado e calibração, persistência, testes Android e assinatura. Não incorporar regras D&D ao Cypher.
- D&D possui assets audio/dice/dice3d/maps/themes/tokens, classes nativas AudioController, NarrativeTurnKernel, ScenePresencePolicy, MapBoardView, LivingWorldEngine, NpcTokenAutoBinder, PortableBackupManager, SecureSecretStore, AndroidTtsBackend, etc. Numenera atual usa WebView/Java e motores JS; paridade estrutural integral ainda não atingida.

## Refinamento do bloco
- Pré-validação pelo motor puro, sem persistência: ações inválidas e ações automáticas não abrem a mesa; apenas testes necessários recebem o dado físico. Esgotamento de artefatos passou a usar a mesa física. Opções de cor/material do renderer D&D e som persistidas por campanha. A suíte browser real inclui cancelamento e confirmação de teste de cena. Testes ainda dependem da CI, não homologados neste ambiente.
