# Integração Vida V2.2 — 07/12/2026

Origem: Google Drive 1EhBGkzw4rfHV8kgUb1bFB7aFAOjow5Ds, arquivo BRASEIRO_MOTOR_VIDA_V22_FONTE_ORIGINAL.zip, 658137 bytes, SHA256 acf833a3e0d9c35842132b5e3875c60316b8fd9d468516c86a8c93ac833a86f8.
O ZIP original está preservado em vendor/. As cinco dependências portáveis do núcleo original foram extraídas com validação CRC ZIP, sem alterar seu conteúdo. As duas matrizes Star Wars foram serializadas em scripts de dados offline, com 500 linhas por eixo e 5 eixos por perfil.
 
A integração utiliza o estado canônico da campanha, transações verificadas pelo host e o relógio nativo (4 ticks/dia). A configuração explícita preserva campanhas antigas; MIXED exige escolha de perfil, sem alternância automática. Ferimentos reais do personagem ativo são a primeira causa mapeada. Não classificar narração, sucesso genérico de perícia ou mudança de NPC como causa fictícia. Oportunidades são escolhas, não efeitos mecânicos. O contexto reservado é anexado apenas à requisição remota e removido antes do retorno da proposta. O painel público usa a projeção de jogador do núcleo.
 
Identidade compartilhada opcional em locations/npcs: persistentId; mesma chave dentro de worldId/timelineId reaproveita entidade sem sobrescrever seus atributos. IDs locais continuam isolados por aventura, e saves com IDs antigos conservam a referência existente.
 
Evidência desta execução: 134/134 testes Node do núcleo original; 2/2 testes Node do adaptador com fixtures de estado; inicialização real do bundle de 160 módulos e 13 assertions no fluxo de duas aventuras com restauração de backup em ambiente JS simulado. Nenhum Gradle/APK executado. O bundle recebeu módulos novos e alterações correspondentes aos .mjs; ainda exige reconstrução pelo gerador TypeScript oficial e regressão completa.
 
Pendências: mapeamento das demais causas com provas do host, ligação dos efeitos a comércio/planejador/pistas/serviços, transmissão de fatos e testemunhas, legado da aventura via API V2, migração completa de registros antigos, auditoria dos mecanismos das regras oficiais, streaming/TTS, validação de DOM/WebView e Android físico. Não considerar integração Vida V2.2 integral nem release homologada. A barreira de publicação permanece fechada.
