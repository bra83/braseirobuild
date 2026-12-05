# Integração pós-RC9 (não publicar APK)

Base: APK RC9, SHA-256 em manifest.json. Os scripts aplicam mudanças sobre os assets exatos da RC9, não sobre RC5. Pacote privado validado no Drive: Numenera_integracao_RC9_consequencias_biblioteca.zip. Nenhum livro, mapa, áudio, chave ou APK foi incluído no GitHub.

Ordem dos scripts: rc10-consequences.py, rc10-fixes.py, rc10-type-review.py, rc10-bestiary.py (recebe texto local extraído do PDF privado Bestiary 1 e caminho assets/supplemental-bestiary.js), rc10-finalize.py. Atualizar o teste anterior de sinal de risco para manual=false e referência de XP para p.110.

Resultado local: 232 testes unitários aprovados, Chromium risco/perdas e doença/explosão aprovado. A integração completa, incluindo arquivos resultantes, testes e hashes, está no pacote privado. Não constitui uma homologação nativa; ainda faltam fontes Java RC8/9, automação de habilidades e suplementos restantes.
