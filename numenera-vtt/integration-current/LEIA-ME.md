# Numenera — fonte integrada atualizada, sem APK

Base: RC9, pacote e assinatura preserváveis. Runtime completo e fontes Smali dos DEX nativos recuperados. 265 testes unitários aprovados; QA real de DOM, navegação, presença, rolagens físicas 3D d20/d6/d100 e cancelamento, e transporte Gemini/TTS com pontes simuladas. Parte da biblioteca é de referência e capacidades contextuais exigem adjudicação. Cobertura de todos os suplementos ainda não é integral. Não houve teste no Android físico nem na API real. Nenhum APK foi gerado neste bloco.

Para executar testes: criar os links app/src/main/assets e tests/assets para assets, então ASSET_ROOT="$PWD/assets" node --test tests/*.test.cjs. Testes Python de DOM usam Chromium e, conforme o teste, armazenamento e pontes simulados.

RC13: retorno de região conserva missão, arte, NPCs, estado e configuração vocal; teste de navegador aprovado. Prévia e confirmação aplicam a mesma perícia.
