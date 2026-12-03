# Fechamento técnico da mesa Numenera

Baseline CI 47083962400: 182 testes unitários, oito suítes Chromium, javac Android 35 aprovados. A versão de entrega exige atlas REV2 e áudio privado REV1, não publicados no repositório. O pacote sonoro inicial contém oito gravações reais decodificadas; não equivale às 1195 referências do catálogo. Atlas: 8571 hexes e 81 POIs; biomas e horas seguem estimativas revisáveis, não dados oficiais homologados. Não declarar paridade integral nem versão 1.0 homologada.

## Empacotamento privado

Executar scripts/build-sdk.sh com ANDROID_HOME, ANDROID_DEBUG_KEYSTORE (chave original), NUMENERA_SIGNER_SHA256 (certificado da instalação), NUMENERA_ATLAS_PACK (REV2) e NUMENERA_AUDIO_PACK (REV1). Não usar QA_LITE para entrega. Validar CI deste commit e assinatura antes de instalar. Não publicar pacotes privados nem chaves no repositório público. Confirmar no Galaxy A57 atualização preservando campanhas, dados físicos, áudio, Gemini real, TTS Kokoro e restauração. Não há teste físico concluído.
