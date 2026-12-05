# Numenera — fonte integrada atualizada, sem APK

Base: RC9, pacote e assinatura preserváveis. Runtime completo e fontes Smali dos DEX nativos recuperados. 265 testes unitários aprovados; QA real de DOM, navegação, presença, rolagens físicas 3D d20/d6/d100 e cancelamento, e transporte Gemini/TTS com pontes simuladas. Parte da biblioteca é de referência e capacidades contextuais exigem adjudicação. Cobertura de todos os suplementos ainda não é integral. Não houve teste no Android físico nem na API real. Nenhum APK foi gerado neste bloco.

Para executar testes: criar os links app/src/main/assets e tests/assets para assets, então ASSET_ROOT="$PWD/assets" node --test tests/*.test.cjs. Testes Python de DOM usam Chromium e, conforme o teste, armazenamento e pontes simulados.

RC13: retorno de região conserva missão, arte, NPCs, estado e configuração vocal; teste de navegador aprovado. Prévia e confirmação aplicam a mesma perícia.

## Fonte Android — ponte de paridade
A fonte Java versionada agora registra AndroidParity, normaliza compartilhamento por ClipData, persiste imagem antes de perder a permissão URI, rejeita sobrescrita de imagem pendente, evita reimportação em recriação da Activity, usa ID único de mídia e libera a ponte no encerramento. Manifest declara visibilidade do Gemini. Esta alteração é da fonte Java anterior; não modifica DEX do APK RC13 Antigravity. A persistência por ACK depende da interface parity-ui integrada; na UI antiga, o consumo legado não confirma o arquivo persistente. Necessário integrar e validar fonte/UI juntas em Android. Sem compilação ou teste de API real.

## Compatibilidade do recebimento com UI anterior
Leitura nativa agora não destrutiva, sem cópia volátil concorrente. UI legada recupera a imagem na abertura, foco e carregamento de campanha, não sobrepõe prévia já aberta e confirma ACK somente após persistir a cena (ou descarte explícito). Bloqueia confirmação assíncrona se campanha/prévia mudou. Sintaxe JS e cinco contratos estáticos verificados; ainda não testado em dispositivo, nem integrado ao DEX RC13. Sem APK.
