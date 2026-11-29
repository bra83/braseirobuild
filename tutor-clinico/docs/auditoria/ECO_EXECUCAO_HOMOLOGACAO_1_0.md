# ECO — procedimento de assinatura e homologação do candidato aprovado

Candidato congelado: e2a7ae600b76eff4f4cd5416d27b91e57f040131, CI 46193270439. O procedimento não modifica o APK atual nem o cofre.

## 1. Assinatura permanente
A chave deve permanecer com o titular. O conector não possui operação de escrita de secrets nem acesso ao certificado da instalação física. NÃO colocar chave ou senha no Git, Drive compartilhado ou chat. A chave de depuração antiga não é recuperada pelo certificado público.

No computador Windows ou Linux, instalar Python 3, JDK 17 e GitHub CLI; autenticar com `gh auth login` na conta autorizada. Baixar o script `eco_signing_setup.py` para uma pasta local. Obter o SHA-256 do certificado em Ajustes do ECO (ou do APK atualmente instalado com apksigner). Usar apenas certificado de instalação confirmado, não o de um ZIP diferente.

Chave anterior disponível e alias eco:
```
python eco_signing_setup.py --keystore "C:/ECO-privado/eco.p12" --installed-cert SHA256_REAL --configure --dispatch
```
Sem chave anterior, criar nova apenas com confirmação explícita:
```
python eco_signing_setup.py --keystore "C:/ECO-privado/eco.p12" --new-key --installed-cert SHA256_REAL --configure --dispatch
```
A opção --installed-cert NONE serve exclusivamente para instalação realmente nova. Sem --configure o script apenas inspeciona/cria chave local, sem alterar GitHub. O script nunca desinstala, nunca escreve senha em arquivo e não envia dados clínicos. A configuração exige confirmação. O CI existente monta APK release e verifica assinatura, pin e depurabilidade. A publicação depende de execução verde.

## 2. Proteção do cofre e prova física (sem dados reais)
- Exportar backup integral cifrado, marcar inclusão de diário e autoanálise, conservar duas cópias em destinos seguros, guardar senha separadamente; usar Importar backup > Só verificar.
- Em dispositivo ARM64 separado, ou perfil/ambiente de teste isolado, criar casos, sonhos, genograma, vínculos, transcrição e resultado de IA fictícios. Fazer backup, verificar, restaurar e conferir integralmente a igualdade de registros. Repetir com interrupção, senha errada e arquivo truncado; os dados já presentes devem permanecer intactos.
- Testar atualização de APK com certificado permanente idêntico, sem desinstalar. Se o certificado atual for diferente, a migração exige restauração comprovada antes de qualquer remoção. NÃO executar sobre o único cofre real.
- Testar gravação autorizada fictícia de 50 min, pausa/retomada, bloqueio, encerramento, voz sobreposta, transcrição TXT e PDF, modelos avançado/leve, cancelamento, armazenamento insuficiente, teclado e rotação. Registrar modelo, Android, memória, latência, WER/CER/DER e eventuais falhas; repetir em segundo tamanho de tela.

## 3. Revisão independente
Fornecer ao avaliador independente somente código, APK candidato, hash, inventário de dependências, resultados do CI e fixtures fictícias. Revisar OWASP MASVS/MASTG (armazenamento, criptografia, autenticação, plataforma, código, privacidade), permissões e manifesto mesclado, chaves, exportação, logs, WebView/bridge, backup malicioso, GGUF, dependências e prompt injection. Registrar achado, severidade, reprodução, evidência, correção e reteste. Revisão interna não substitui auditor externo.

Para a revisão clínica/bibliográfica: para cada uma das 42 fichas, conferir edição, capítulo/página, correspondência da síntese com o texto primário e licença de eventuais trechos; registrar responsável, data, divergência e correção. Avaliar respostas Qwen de forma cega com casos fictícios representativos, relevância e segurança, abstenções e falsas atribuições. Os 20/21 aprovados do Qwen avançado são teste de contrato, não validação clínica.

## 4. Gate 1.0
Não liberar como homologado sem certificado permanente, restauração física demonstrada, revisão bibliográfica e clínica, auditoria independente concluída e CI verde do APK release. O candidato de software permanece congelado. O procedimento não afirma que algum desses testes externos já foi executado.
