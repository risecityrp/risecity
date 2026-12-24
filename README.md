# Rise City Mobile

Cliente Android em desenvolvimento · servidor SA-MP `52.67.13.236:7777` · pacote final `com.risecity.mobile`.

## Estado atual

- `android/`: launcher original da Rise City, versão de desenvolvimento 1.0.0 (102), com logo e cenário próprios; consulta SA-MP, nome persistente, instalador com integridade SHA-256, retomada e estimativa de transferência testada. O build de prévia não contém motor nem redireciona para outro app. O download está desativado enquanto o formato da data não for confirmado.
- `integration/`: adaptador de código para aplicar a interface Rise City ao projeto Android nativo autorizado do sócio. Preserva os checks e o fluxo de inicialização do projeto, o namespace Java/JNI `com.nexion.online` e sua atividade interna SAMP; troca apenas o applicationId final, identidade visual, caminhos literais de armazenamento específicos do pacote, URL e integridade do cache e endpoints explicitamente fornecidos. Não inclui bibliotecas executáveis do GTA ou do SA-MP nem arquivos de jogo. Não copia música de carregamento.
- `client-releases.json`: inventário das releases verificadas via GitHub. Nenhuma release existente foi modificada.

## Releases e compatibilidade

| Arquivo | Bytes | Formato |
|---|---:|---|
| data_risecity.zip | 458858414 | Base ReSA (contêineres .bin) |
| cache_risecity.zip | 2077400788 | Mod clássico (overlay de pastas loose, scripts legados) |
| SAMP-legacy-cache.zip (referência do sócio) | 625029521 | Cache completo usado pelo cliente clássico do sócio |

O último ZIP é apenas uma referência de metadados; não é baixado nem distribuído por este projeto. Os dois ZIPs publicados pelo Rise City não são, por si só, um cache completo comprovadamente compatível com o motor clássico. **Não misturar nem substituir as releases existentes sem validar em um aparelho.** Os scripts de mod não são executados pela prévia.

## Prévia Android e CI

Pré-requisitos: JDK 21, Android SDK Platform 35 e Build Tools 35.0.0, Python 3.

```sh
bash android/test.sh
python3 -m unittest discover -s integration -p 'test_*.py'
bash android/build.sh
```

O APK de prévia é `android/build/artifacts/Rise_City_v1.0.0.apk`. A chave gerada localmente é somente para desenvolvimento. O GitHub Actions produz artefato de prévia, não release pública; a chave efêmera do CI não permite atualizar APKs instalados com outra assinatura. Use as variáveis RISE_KEYSTORE, RISE_KEY_ALIAS, RISE_STORE_PASS e RISE_KEY_PASS para assinar com uma chave de desenvolvimento já existente. Nunca publique chaves ou credenciais.

## Integração nativa: próximo build

Consultar [integration/README.md](integration/README.md). O adaptador foi testado com fixtures sintéticas e os arquivos de código relevantes da base do sócio. Ele não compila ou testa o motor sem a cópia completa autorizada, o cache clássico compatível, os endpoints de atualização/controle autorizados e a configuração Firebase da Rise City.

Ainda não há APK independente jogável verificado. A conexão UDP/entrada no servidor, a integração completa, HUD em gameplay e compatibilidade dos mods precisam ser testados em aparelho Android real.
