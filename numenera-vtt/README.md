# Braseiro Numenera 0.2.0

Abra o HTML autônomo ou sirva app/src/main/assets. Importe um backup da versão 0.1 na abertura para levar a ficha para a nova mesa. Exporte sua campanha antes de trocar de arquivo ou navegador.

## A ponte que se lembra

Converse com Iria, examine o emissor e escolha quanto Esforço gastar. O atlas do Vale dos Ecos tem 19 hexágonos originais. Cada deslocamento entre centros adjacentes percorre 25 milhas e consome 8 horas nesta aventura. A estação fica um hex a leste da ponte. Retorne a Iria para encerrar o resgate. As duas margens da ponte pertencem ao mesmo hex. A aba Diário permite ramificar a história em um dos últimos 18 registros com estado salvo.

## Mestre e som

As ações da aventura funcionam localmente. Em Mestre, informe sua chave da API do Gemini e o nome de um modelo disponível à sua conta para interpretação de outras ações e dúvidas abertas. A mesa envia contexto do turno ao provedor quando usa essa opção. A chave fica em memória e não integra o backup. A proposta de teste passa pelo motor antes de gastar recursos. A aba Mestre também permite alterar o ritmo de leitura, perfil e volume do ambiente. O navegador fornece as vozes disponíveis. No aplicativo Android a leitura usa o motor padrão do aparelho em português. O ditado depende do navegador ou do teclado do sistema.

## Desenvolvimento

Na raiz deste projeto, execute node --test tests/engine.test.cjs. O teste de interface usa Python, Playwright e Chromium (variável CHROMIUM opcional). Para compilar o Android use JDK 17, Gradle 8.9 e SDK 35, com gradle assembleDebug. O arquivo resultante usa assinatura de desenvolvimento.

## Cobertura

A mesa inclui fichas simplificadas, mochila, cifras, companheiros com controle por ficha, retratos locais, teste de Esforço, relógio, atlas, diário e backup. O atlas e a aventura são originais. A consulta local usa o roteiro do projeto. A aba Combate oferece encontros manuais, iniciativa, ataque/defesa, armadura e marcador de dano. A ficha clássica permite distribuir seis pontos, selecionar tipo, registrar perícias, habilidades, descritor e foco, exportar/importar ficha JSON e comprar benefícios de evolução por 4 XP. A ficha de demonstração continua disponível. Descritores, focos, habilidades e parte do equipamento exigem adjudicação manual. O catálogo integral de livros, atlas real e homologação Android permanecem pendentes.

## Atlas privado
Na aba Atlas, importe um JSON `braseiro-atlas-v1` (até 500 KB por região nesta etapa). Campos: id, name, format, hexMiles=25, start (coordenada axial q,r), hexes. Cada hex requer q, r, name, terrain, passable, hours e pois (lista de id, name, kind, source). A importação cria nova expedição preservando fichas e histórico, com grade esquemática e rotas por tempo. Cada avanço percorre um hex, 25 milhas, e registra tempo e diário. Descobertas de POIs são manuais no hex presente. Não é o atlas oficial já mapeado; o cenário Vale dos Ecos segue separado.

### Calibração visual e clima
Após importar os dados da região, selecione uma imagem local PNG/JPEG/WebP de até 700 KB. Informe dois hexágonos existentes e as coordenadas X/Y de seus centros na imagem original, além da fonte e página. A sobreposição aplica escala e rotação; a distância entre centros vizinhos é 25 milhas. As coordenadas precisam ser conferidas na cartografia de origem. A imagem e a calibração são guardadas separadamente no armazenamento local do dispositivo, não no backup de campanha. O clima regional é calculado por terreno e períodos de seis horas, com estabilidade após recarregar; POIs privados remotos permanecem ocultos até exploração/descoberta, exceto os explicitamente públicos (`public: true`).

## Mundo Vivo
A aba Mundo Vivo aparece em toda campanha; os recursos regionais estão disponíveis após importar um atlas. O Mestre pode cadastrar NPCs (nome, papel, descrição, hex e facção opcional), facções (objetivo e influência de −10 a 10) e acontecimentos futuros, públicos ou reservados. Tipos: boato, reunião, deslocamento adjacente de NPC, alteração de influência, encontro e acontecimento. Espera, viagem e recuperação avançam o relógio da campanha e processam a agenda em ordem cronológica. A espera e o descanso param no primeiro encontro local programado; o descanso interrompido não gasta a recuperação. Encontros na chegada ao hex são registrados, exigem desfecho explícito e bloqueiam novos deslocamentos/descansos enquanto pendentes. NPCs aparecem nos tokens somente no hex atual. Estado regional integra o backup e os checkpoints. A agenda é criada pelo Mestre; não há gerador automático de acontecimentos canônicos nem simulação de trajetos intermediários. Acontecimentos em regiões distantes não são narrados na cena. Convenção de mesa, não regra oficial.

## Equipamentos e combate tático clássico
Na ficha, abra Equipamentos: catálogo de 11 armaduras do livro básico brasileiro, compra em shins ou recebimento autorizado, uma armadura física equipada por vez. A proteção de fontes não físicas é preservada. Armaduras comuns leve/média/pesada dão 1/2/3 de proteção, com desgaste de Potência por hora e redução de Reserva de Velocidade; armaduras especiais oferecem proteção maior. Prática em Armadura reduz os dois custos em 2. O relógio cobra horas completas de uso, com frações acumuladas enquanto equipada; custo excedente da Reserva exige adjudicação. A retirada devolve máximo e pontos retidos sem apagar outros danos. Perícia flexível do Jack vale até a troca do dia e não permite especialização automática. A perícia é aplicada no reconhecimento de terreno; outras tarefas ainda precisam de seleção/adjudicação.
Na aba Combate, a opção posições táticas registra posições em uma linha em metros, sem substituir o modo anterior. Alcance imediato/curto/longo: 3/15/30 m; passo imediato uma vez por turno, movimento curto usa a ação, longo exige teste de Velocidade dificuldade 4. Falha de movimento longo não avança na implementação atual. O Mestre escolhe alcance e adjudica efeito especial de 19/20 em vez do dano extra. O sistema ainda não tem mapa tático bidimensional, armas equipáveis com alcance automático, munições, catálogo de criaturas, manobras/esoterismos completos ou descritores/focos automatizados.
