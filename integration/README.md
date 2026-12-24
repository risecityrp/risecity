# Adaptação do cliente nativo do sócio

A base encontrada no APK do sócio é um projeto Android Java/C++ com JNI, CMake, NDK 26.2.11394342 e SDK 36. A classe interna de jogo é `com.nexion.online.SAMP`. A lógica da atividade principal do projeto já estava configurada para o Rise City e seu IP quando foi inspecionada.

O adaptador não baixa bibliotecas, músicas ou arquivos de jogo. Use uma cópia local do projeto e dependências que vocês têm direito de usar e redistribuir. O resultado é uma cópia separada; não altera a árvore original.

## Entradas necessárias
- Checkout autorizado do projeto nativo do sócio (incluindo dependências de runtime autorizadas).
- URL HTTPS, SHA-256 e tamanho exato de um cache completo clássico compatível. O script recusa os dois ZIPs atuais do Rise City como base completa.
- Endpoints HTTPS autorizados de atualização do APK e controle de cliente. A verificação existente é preservada; não usar endpoints fictícios em builds reais.
- Configuração Firebase autorizada contendo o pacote com.risecity.mobile, se a base exige Google Services.

```
python3 integration/apply_overlay.py \
  --source /caminho/base-autorizada \
  --output /caminho/rise-city-native \
  --cache-url URL_HTTPS_AUTORIZADA \
  --cache-sha256 SHA256_DO_CACHE \
  --cache-bytes TAMANHO_EXATO \
  --update-url URL_HTTPS_DE_ATUALIZACAO \
  --client-lock-url URL_HTTPS_DE_CONTROLE \
  --google-services /caminho/google-services.json \
  --authorized-runtime
```

Confira o resultado, compile com o Gradle/NDK da base e teste em um dispositivo Android. Não publique a árvore resultante ou o APK sem verificar todas as licenças, dados, serviços remotos, assinatura e comportamento. A configuração existente de inicialização, verificação de cliente e validação de arquivos é mantida. O retorno da atividade SAMP usa o fluxo do launcher original.

## Alterações aplicadas
- Nova tela horizontal original baseada no fundo e nas logos fornecidos pelo Rise City. IDs e tipos de views exigidos pelo launcher existente são preservados.
- ApplicationId próprio sem renomear o namespace Java/JNI, nome e ícone próprios; atividade SAMP deixa de ser exportada.
- Ajuste de caminhos literais específicos do pacote em fontes Java/C++, sem alteração de mecanismos de autorização.
- Verificação SHA-256 e tamanho exato do cache antes da extração, ETA suavizada.
- Não copia diretórios de músicas e arquivos de música de carregamento conhecidos, nem configurações Firebase antigas, chaves ou builds anteriores.
- Não altera o controle dentro do jogo, os dados proprietários, bibliotecas binárias ou endpoints que não foram explicitamente fornecidos. Audite os demais endpoints da base e a compatibilidade do NDK, ABIs e arquivos antes do release. A personalização do HUD em gameplay fica para a etapa de integração.
