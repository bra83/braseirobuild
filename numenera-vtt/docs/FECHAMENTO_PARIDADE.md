# Fechamento técnico da mesa Numenera

Baseline CI 47083962400: 182 testes unitários, oito suítes Chromium, javac Android 35 aprovados. A versão de entrega exige atlas REV2 e áudio privado REV1, não publicados no repositório. O pacote sonoro inicial contém oito gravações reais decodificadas; não equivale às 1195 referências do catálogo. Atlas: 8571 hexes e 81 POIs; biomas e horas seguem estimativas revisáveis, não dados oficiais homologados. Não declarar paridade integral nem versão 1.0 homologada.

## Empacotamento privado

Executar scripts/build-sdk.sh com ANDROID_HOME, ANDROID_DEBUG_KEYSTORE (chave original), NUMENERA_SIGNER_SHA256 (certificado da instalação), NUMENERA_ATLAS_PACK (REV2) e NUMENERA_AUDIO_PACK (REV1). Não usar QA_LITE para entrega. Validar CI deste commit e assinatura antes de instalar. Não publicar pacotes privados nem chaves no repositório público. Confirmar no Galaxy A57 atualização preservando campanhas, dados físicos, áudio, Gemini real, TTS Kokoro e restauração. Não há teste físico concluído.

## Evidências verificadas em 03/12/2026

CI 47130318815 (deb9ee2): 184 unitários, oito suítes navegador e Java aprovados. Arquivos privados lidos e verificados novamente: atlas REV2 (3.132.904 bytes, SHA-256 e04e8ab2cae42c2e77f93a83c84c02029a158012c78ff07eb575089436ab15dc), áudio REV1 (12.346.173 bytes, SHA-256 367e800430d26d8fe48301399fbb765909d8bb5d7ba90aacbf399e401b6384a8). Oito gravações, total decodificado do pacote 9.258.423 bytes de arquivos de áudio; decodificação ffmpeg passou. JPEG 3792x2427 íntegro.

Certificado público extraído via keytool do APK arquivado Braseiro_Numenera_0.9.0-rc1.apk: SHA-256 21660f4a67d38ecc8b311de08f1a2298aacee55ac0291e8c27d2ed4df2b84e5c. Não representa confirmação do certificado atualmente instalado no aparelho. Não permite reconstruir a chave privada. Nenhuma chave privada correspondente localizada.

Nova opção NUMENERA_PREVIOUS_APK: verifica assinatura, pacote e versionCode do APK anterior com ferramentas Android; obtém impressão do certificado diretamente. NUMENERA_KEY_ALIAS, NUMENERA_STORE_PASS, NUMENERA_KEY_PASS aceitam a configuração da chave sem gravar senhas no repositório. Executar primeiro bash scripts/build-sdk.sh --preflight; depois, apenas com os requisitos satisfeitos, bash scripts/build-sdk.sh. QA separado em build/sdk-qa e nome explícito NÃO DISTRIBUIR. A saída final só é publicada no diretório de APK após verificação.

## Assinatura definitiva para uso pessoal (03/12/2026)

RC1 arquivada e RC2 de CI possuíam certificados diferentes (21660f4a… e 9d5d367e…). O usuário rejeitou assinatura manual por versão. Adotado o certificado estável do Braseiro, já usado no OSE: SHA-256 6aa87a24a2eb4762c3f493c9d5fddbf10b60cc8659a90423aed7cde8ae582bd3. A primeira migração exige backup e reinstalação se o certificado instalado diferir. Não criar chaves novas por versão. Não solicitar assinatura pelo Termux.

A chave preexistente é de desenvolvimento, disponível no repositório, inadequada para distribuição pública ou proteção contra terceiros. Não publicar material privado em artifacts públicos. O script scripts/sign-private.sh automatiza a assinatura após montagem privada do APK, com verificação do certificado e dos assets. Usar NUMENERA_APKSIGNER_JAR se necessário. Para futuras entregas, executar a compilação pública, montagem privada e assinatura estável, sem intervenção do usuário. Não se trata de workflow de publicação automática já provisionado.

APK RC1 efetivamente assinado a partir da base do commit dc97dcb: 11.259.343 bytes, SHA-256 2b8bc0c51ffd0b9ee5db77cf7e9933915211ea2857d850cb3e89946a34b27452. apksigner verificou v2/v3. ZIP CRC e alinhamento de entradas armazenadas a 4 bytes verificados por Python. 8 faixas, 8571 hexes. A CI 47213771973 e build 47213772450 passaram. Homologação física permanece pendente.

## Fechamento de escopo — áudio REV2
CI 47224706130 aprovada (persistência regional). Pacote privado REV2: 20 gravações, SHA-256 58a09d1830b2a45918bfa58533ac0fa45b2fbcfeb9f53435ff4941cf5f39c9aa. Cobre os 11 perfis de ambiente; efeitos manuais separados do canal ambiental. Não equivale a todo o catálogo D&D. Manter gravações e mapas privados fora do repositório público. A cartografia usa a imagem original e grade calibrada; biomas e tempos são convenções editáveis, não homologação oficial. Não expandir o escopo além dos gates originais.

## Fechamento de regressões — 03/12/2026
CI 47225993268 aprovada no commit fbeefb8. Os 20 áudios REV2 foram novamente decodificados integralmente com ffmpeg; hashes individuais e do pacote conferidos. Atlas REV2: 8571 hexes, 81 POIs, JPEG 3792×2427, grade original com calibração aproximada. As três variantes privadas têm a mesma extensão cartográfica; uma está incorporada. A classificação 6784 terra, 1708 água, 79 hexes com POI e 8h por hex é provisória, não levantamento oficial de biomas ou rotas. Não declarar atlas integralmente homologado. A próxima entrega cumulativa é 0.10.0-rc2, versionCode 8, assinada pelo certificado estável já adotado, sem Termux. Gates funcionais exercitados em CI; Gemini real, Kokoro, importação Android, teste físico, validação cartográfica detalhada e paridade integral de catálogo continuam não homologados. Nenhuma nova funcionalidade fora do escopo.
