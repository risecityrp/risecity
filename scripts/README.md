# Publicação de arquivos da cache

Use Python 3.11 ou superior e o GitHub CLI autenticado com acesso de escrita ao repositório. Informe o ID da parte em `manifest.json` e o caminho do novo arquivo. O destino vem do manifesto, então o nome local pode ser diferente do nome publicado.

```sh
python3 scripts/publicar_cache.py anim-ped caminho/ped.ifp --dry-run
python3 scripts/publicar_cache.py anim-ped caminho/ped.ifp
```

`--dry-run` valida o arquivo e o destino. Na publicação, o comando mantém o arquivo anterior disponível até confirmar o novo no GitHub, dispara **Atualizar manifesto Rise City** e aguarda o novo tamanho e SHA-256 no manifesto. Se a atualização demorar mais de cinco minutos, a cópia anterior fica na release. Repetir o comando com o mesmo arquivo dispara o workflow novamente se o manifesto ainda estiver pendente.

Publicar ou editar uma release `cache-*` também solicita a atualização quando o GitHub emite esse evento. Para trocar um asset de uma release existente, use o comando acima para disparar o workflow logo após o upload. O agendamento periódico continua como conferência.
