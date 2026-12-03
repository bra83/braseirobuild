# ECO — fechamento da entrega técnica RC1 e limites de homologação
Data: 03/12/2026. Escopo congelado. Uso pessoal e estudo; não é autorização para atuação clínica nem certificação de eficácia.
## Versão aprovada
- Versão 0.26.0-arm64-rc1, versionCode 31.
- Código aprovado: 3f3d50b19c4f1e293a07e29bda1cdca05b00fd01.
- CI integral 477: https://github.com/bra83/braseirobuild/actions/runs/47054258343 — sucesso.
- APK atualizável, pacote ZIP: https://github.com/bra83/braseirobuild/actions/runs/47054258343/artifacts/15695159476
- Digest do artefato ZIP: sha256:9a347444316291375ca9dee19e08c674cdc66073f69fbebf995d92e653743f22. Expiração: 2027-01-02T07:27:25Z.
- Certificado permanente confirmado na execução: SHA-256 f19d75c8f03a32566527d19a3c6258d6b7973240a38d750c2002a68dc602eddb. Verificar compatibilidade com a instalação atual antes de atualizar. Não desinstalar.
- Qwen 2.5 1.5B Instruct Q4_K_M: mesmo modelo, SHA-256 6a1a2eb6d15622bf3c96857206351ba97e1af16c30d7a74ee38970e434e9407e; não reimportar se instalado. Pacote opcional: https://github.com/bra83/braseirobuild/actions/runs/47054258343/artifacts/15695178523.
- Biblioteca privada v3: 76 fontes únicas, 16.365 páginas indexadas, banco inalterado; não reimportar se instalado. Não exigir novos livros.
## Resultados comprovados
Lógica e interface Chromium aprovadas; testes de importação TXT, PDF, transcrição, hipóteses longitudinais, isolamento de casos, genograma e diário pessoal; restauração Robolectric acima de 50 MiB, rejeição de destino não vazio, adulteração e conflitos; compilação e assinatura aprovadas.
- Recuperação teórica e reranker: benchmark interno, não precisão clínica.
- Qwen avançado: 21/22 casos ordinários aceitos pelo gate (17 primeira passagem + 4 recuperados), 3/3 adversariais recusados, 0 erro de runtime. Ferenczi recusado por introdução de violência não relatada. Qwen leve: 10/22; 3/3 adversariais recusados. Saídas aceitas ainda podem conter interpretações inadequadas.
- Autoanálise: 10/10 fixtures aceitas, duas perguntas por caso; não mede pertinência clínica.
- Separação de duas vozes sintéticas: ganho SI-SDR 8,55–11,25 dB; atribuição e ASR em aparelho não validados.
- Notas bibliográficas integradas ao RAG, perspectivas e autoanálise; 44 perspectivas com registros documentais (16 por página/hash, 18 privadas por seção, 11 públicas, uma sobreposição). Fonte complementar e resumo não equivalem à obra primária. Não foi verificada integralmente toda a bibliografia.
## Evidências para avaliação externa
- Saídas e métricas dos autores: https://github.com/bra83/braseirobuild/actions/runs/47054258343/artifacts/15695935097
- Recuperação teórica/NLI: https://github.com/bra83/braseirobuild/actions/runs/47054258343/artifacts/15694286675
- Segurança: https://github.com/bra83/braseirobuild/actions/runs/47054258343/artifacts/15695980413
- Interface: https://github.com/bra83/braseirobuild/actions/runs/47054258343/artifacts/15693762210
## Matriz original — decisão de fechamento
19/42 critérios encerrados (45,24%); 23 abertos. Ver ECO_CIENTIFICA_CRITERIOS_20261129.json, reconciliada com a execução 477. Não mudar o denominador nem reabrir critérios sem regressão demonstrável. Não confundir o percentual de homologação com o de desenvolvimento.
- Conteúdo/documentação residual: A01–A05, B01, B02, B05, E02. Rever material já previsto, sem ampliar catálogo; registrar limitações se a fonte primária não puder ser conferida.
- Validação de respostas/pertinência independente: C05–C08, D02, E03, G04, H02; B01/B05 também dependem desse parecer. A aceitação automatizada não substitui o parecer.
- Teste físico: C08, D05, F04, F05, G01, G02.
- Auditoria de segurança independente: H03. Evidências técnicas publicadas não equivalem a pentest.
## Roteiro de aceite físico — uma única rodada, dados fictícios
1. Conferir certificado e fazer backup protegido antes de qualquer atualização. Instalar por cima somente se compatível; se assinatura/versão divergente, interromper. Nunca desinstalar, limpar dados ou restaurar sobre a base original.
2. Abrir ECO, conferir registros existentes sem expor seu conteúdo; confirmar biblioteca v3 e Qwen instalado. Criar caso fictício, importar TXT com três falas, consultar perspectivas, RAG integrado, fonte ausente, hipótese com evidência contrária e exportação. Fechar e reabrir.
3. Autoanálise: criar nove registros fictícios e dois sonhos; trabalhar, salvar e retomar. Genograma em retrato com vínculos fictícios, conferir visualização e persistência.
4. Áudio de dois falantes consentidos, sem dados reais: conferir tempo, falantes, separação, texto, erros, estabilidade; não inferir identidade automaticamente.
5. Restauração: somente em instalação/ambiente limpo separado, com backup de dados fictícios. Comparar sessões, vínculos, sonhos, anexos e registros; testar arquivo inválido e preservação atômica. Não substituir o cofre principal.
6. Registrar modelo do aparelho, versão Android, versão ECO, duração, resultado esperado/obtido e falha reproduzível de cada item; não incluir dados identificáveis.
## Pareceres
Avaliação científica por pessoa qualificada, com casos fictícios, fontes, respostas e rubrica: fidelidade teórica, pertinência, incerteza, ausência de fatos inventados, alternativas, contraindicações. Registrar identidade profissional, data e conflitos de interesse. Auditoria independente de privacidade, armazenamento, recuperação, permissões, exportações e riscos de uso; não enviar dados clínicos. Nenhum desses pareceres foi realizado nesta entrega.
## Decisão
RC1 aprovada como entrega técnica automatizada do escopo atual. Não compilar novamente por mudanças apenas documentais. Somente corrigir defeito reproduzível, lacuna de critério original ou achado independente. Não declarar versão cientificamente homologada 1.0 até evidências faltantes. A base, a chave permanente e os arquivos de modelos não foram modificados neste fechamento.
