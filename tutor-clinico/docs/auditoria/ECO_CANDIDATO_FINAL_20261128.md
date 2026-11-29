# ECO — congelamento do candidato, 28/11/2026

Candidato técnico: e2a7ae600b76eff4f4cd5416d27b91e57f040131.
CI: https://github.com/bra83/braseirobuild/actions/runs/46193270439 (sucesso integral).
Versão do APK: 0.24.0-arm64-beta, build 29. Não rotular como 1.0 homologado.

## Evidências encerradas
- 864 verificações de tela/rota/tema no Chromium, nove dimensões. Não equivalem a nove aparelhos físicos.
- Genograma pessoal com cinco gerações, uniões, separações, divórcio, simbologia e falecimento. Persistência do perfil pessoal e resultados de IA no cofre, com backup integral opt-in; teste Robolectric aprovado.
- Migrações 0.17–0.21, preservação de colunas e FK, 7 cenários; backup 50+ MiB e rejeição de adulteração, truncamento e senha errada.
- Inferência real dos modelos locais e integridade ARM64: PASS.
- Qwen 0.5B: 2/21 na primeira tentativa, 10/21 após retry (47,62%); 8 recuperações. Qwen 1.5B: 16/21 inicialmente, 20/21 após retry (95,24%); 4 recuperações. 3/3 abstenções adversariais e zero erros de runtime em ambos. O caso Ferenczi foi corretamente bloqueado pelo filtro por introduzir violência não relatada; não afrouxar o gate para alcançar 100%. P50/P95 host: leve 14707/15785 ms, avançado 11211/22089 ms. Esses números não medem validade clínica.
- Segurança automatizada: ausência de INTERNET, exclusão de transferência/backup Android, regras de exportação e regressões de WebView/backup; não constitui pentest ou auditoria independente.

## Artefatos do mesmo SHA
- APK debug: https://github.com/bra83/braseirobuild/actions/runs/46193270439/artifacts/15283256187
- Qwen avançado: https://github.com/bra83/braseirobuild/actions/runs/46193270439/artifacts/15283560111
- Benchmark: https://github.com/bra83/braseirobuild/actions/runs/46193270439/artifacts/15283325585
- Evidências de segurança: https://github.com/bra83/braseirobuild/actions/runs/46193270439/artifacts/15282793649
- APK SHA256: 13c9a7f33f0b927e3a730365d5e24bbf5b10e7076853fa75c1ffc2c69f354b94
- Certificado debug SHA256: 4684fdf0c72f98a077eccff427c267246e9819bcb3c051e50fb630e5d142b72e. Diferente do certificado da execução anterior; não garante atualização sobre instalação existente.

## Gates externos, não encerrados
1. Assinatura: configurar uma chave sob custódia do titular (alias eco), secrets ECO_KEYSTORE_B64, ECO_KEYSTORE_PASSWORD, ECO_KEY_PASSWORD e variável ECO_CERT_SHA256. Nunca enviar chave/PIN/senha no chat ou no Git. Se a chave original da instalação não existir, a atualização direta com chave diferente é impossível. Exportar backup integral incluindo diário privado, verificar e provar restauração em instalação separada antes de qualquer remoção. Não desinstalar a versão atual.
2. Homologação física: testar candidato assinado em ARM64, incluindo atualização, backup, recuperação, gravação autorizada fictícia, desempenho e importação/exportação. Testar aparelho adicional de tamanho diferente.
3. Bibliografia: 42 sínteses autorais de 21 autores, 14 localizadores reconferidos. A conferência primária página a página, edição e direitos de uso ainda requerem acesso legítimo às obras e revisão humana.
4. Avaliação independente de segurança/privacidade e clínica: revisar artefatos, cofre, dependências, permissões, ameaças, falsos positivos e fundamentação. A checagem de permissões do APK não substitui análise de todos os componentes do manifesto mesclado nem SBOM/pentest. Usar dados fictícios.
5. Promoção: somente depois dos gates externos, com CI verde do APK release assinado e mesma identidade de aplicativo, promover à 1.0. Este congelamento é documental; não modifica código, schema, identificador ou APK.

Decisão: parar alterações especulativas no candidato verde; preservar SHA e evidências. Aprovação técnica automatizada confirmada, homologação de produção não concedida.
