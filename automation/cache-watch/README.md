# Verificador da cache no Cloudflare

Este Worker detecta substituições feitas na página **Releases** do GitHub. Ele confere a release do manifesto e o catálogo dos 21 arquivos a cada 15 segundos e solicita a execução de **Atualizar manifesto Rise City** quando encontra um SHA-256 ou tamanho novo. O cron de um minuto do Worker recupera o alarme se ele estiver ausente. O tempo até o manifesto aparecer também inclui a fila do GitHub Actions e a validação dos arquivos alterados.

O Worker usa um Durable Object SQLite separado do site. Ele usa apenas o catálogo de releases e o manifesto na checagem. O GitHub Actions baixa e valida as partes alteradas e publica o manifesto.

## Configurar

- Autorize o Wrangler na conta Cloudflare com permissão para implantar Workers.
- Crie um token de acesso refinado só para `risecityrp/risecity`, com **Actions: Read and write** e **Contents: Read**. Guarde-o como segredo `RISECITY_GITHUB_ACTIONS_TOKEN` no Worker.
- Implante usando `wrangler.jsonc` desta pasta. Para validar o pacote sem ativar, use `wrangler deploy --dry-run --config automation/cache-watch/wrangler.jsonc`.

```sh
node --test automation/cache-watch/check.test.mjs
```
