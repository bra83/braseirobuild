# Atlas privado — 03/12/2026

O repositório bra83/braseirobuild é público. Os JPEGs fornecidos pelo usuário não são versionados aqui. Pacote preliminar criado e salvo na pasta privada do Drive.

- Resolução original: 3792 × 2427; 8640 hexágonos; 10 POIs preliminares.
- Grade existente na imagem: ajuste local de aproximadamente 34,64 px por hex; régua de 400 milhas mede aproximadamente 548 px (diferença de cerca de 1,15%). A escala do jogo é 25 milhas/hex. A calibração não é homologação global.
- As três imagens fornecidas têm a mesma extensão cartográfica, com anotações diferentes. Este pacote usa uma das variantes originais. A máscara água/terra é classificação aproximada; nomes, trajetos, terreno e POIs precisam de revisão.
- O pacote antigo de dez hexágonos não é atlas integral e não deve ser usado em produção.
- Montagem local: `NUMENERA_ATLAS_PACK=/caminho/privado/pacote.json ANDROID_DEBUG_KEYSTORE=/caminho/chave-original scripts/build-sdk.sh`. Não publique os mapas ou o APK privado como artefato público. O modo NUMENERA_QA_LITE=1 serve exclusivamente para QA sem acervo.
- A entrega definitiva deve exigir revisão da cartografia e teste em Android. Não houve compilação nesta etapa.
