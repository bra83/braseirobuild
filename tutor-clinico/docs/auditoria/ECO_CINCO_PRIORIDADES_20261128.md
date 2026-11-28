# ECO — prioridades pré-1.0 (28/11/2026)
Base aprovada 3e8fd78 / CI 46163956028. Novo CI integral necessário.
- Qwen: retry com palavras literais de fala e foco, sem relaxar o validador. Benchmark mede primeira tentativa, recuperação, abstenções e runtime. Baseline 2/21 leve, 16/21 avançado; não declarar melhora antes da execução.
- Genograma pessoal SVG de cinco gerações, ascendentes explicitamente cadastrados, nós editáveis, escala ajustável e lista completa. Não inventa filiação do nó Eu. Ainda faltam uniões/separações, eventos e convenções clínicas completas.
- Responsividade: nove tamanhos previstos no teste Chromium, incluindo tablets. Removida referência fixa A57 nos ajustes. Sem teste físico adicional.
- Reconferência bibliográfica de metadados: PubMed 14750464 (Benjamin), 20141265 (Shedler), 32023093 e 38262188 (Luyten), Guilford ISBN 9781462543694 e 9781572304628 (McWilliams). Localizadores do catálogo já existentes. Não certifica texto integral/páginas/licenças.
- Ajustes mostram SHA-256 do certificado e depurabilidade. Workflow exige chave permanente e certificado autorizado; não criar ou armazenar segredo em Git. Titular precisa provisionar a chave e provar migração segura. Não desinstalar.
- Auditoria externa: escopo cofre/chaves/backup, importação maliciosa, WebView e bridge, permissões, logs, temporários, modelos, dependências/SBOM, exportação e prompt injection; usar fixtures fictícias, documentar achados e retestes. Não alegar independência da revisão interna.
- 1.0 bloqueada: assinatura, avaliação independente clínica/segurança, acesso a obras primárias, testes físicos e CI final. Sem alteração de esquema ou applicationId.
