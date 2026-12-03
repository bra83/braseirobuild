# Fechamento técnico da mesa Numenera

Baseline CI 47083962400: 182 testes unitários, oito suítes Chromium, javac Android 35 aprovados. A versão de entrega exige atlas REV2 e áudio privado REV1, não publicados no repositório. O pacote sonoro inicial contém oito gravações reais decodificadas; não equivale às 1195 referências do catálogo. Atlas: 8571 hexes e 81 POIs; biomas e horas seguem estimativas revisáveis, não dados oficiais homologados. Não declarar paridade integral nem versão 1.0 homologada.

## Empacotamento privado

Executar scripts/build-sdk.sh com ANDROID_HOME, ANDROID_DEBUG_KEYSTORE (chave original), NUMENERA_SIGNER_SHA256 (certificado da instalação), NUMENERA_ATLAS_PACK (REV2) e NUMENERA_AUDIO_PACK (REV1). Não usar QA_LITE para entrega. Validar CI deste commit e assinatura antes de instalar. Não publicar pacotes privados nem chaves no repositório público. Confirmar no Galaxy A57 atualização preservando campanhas, dados físicos, áudio, Gemini real, TTS Kokoro e restauração. Não há teste físico concluído.

## Evidências verificadas em 03/12/2026

CI 47130318815 (deb9ee2): 184 unitários, oito suítes navegador e Java aprovados. Arquivos privados lidos e verificados novamente: atlas REV2 (3.132.904 bytes, SHA-256 e04e8ab2cae42c2e77f93a83c84c02029a158012c78ff07eb575089436ab15dc), áudio REV1 (12.346.173 bytes, SHA-256 367e800430d26d8fe48301399fbb765909d8bb5d7ba90aacbf399e401b6384a8). Oito gravações, total decodificado do pacote 9.258.423 bytes de arquivos de áudio; decodificação ffmpeg passou. JPEG 3792x2427 íntegro.

Certificado público extraído via keytool do APK arquivado Braseiro_Numenera_0.9.0-rc1.apk: SHA-256 21660f4a67d38ecc8b311de08f1a2298aacee55ac0291e8c27d2ed4df2b84e5c. Não representa confirmação do certificado atualmente instalado no aparelho. Não permite reconstruir a chave privada. Nenhuma chave privada correspondente localizada.

Nova opção NUMENERA_PREVIOUS_APK: verifica assinatura, pacote e versionCode do APK anterior com ferramentas Android; obtém impressão do certificado diretamente. NUMENERA_KEY_ALIAS, NUMENERA_STORE_PASS, NUMENERA_KEY_PASS aceitam a configuração da chave sem gravar senhas no repositório. Executar primeiro bash scripts/build-sdk.sh --preflight; depois, apenas com os requisitos satisfeitos, bash scripts/build-sdk.sh. QA separado em build/sdk-qa e nome explícito NÃO DISTRIBUIR. A saída final só é publicada no diretório de APK após verificação.
