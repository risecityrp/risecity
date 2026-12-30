#!/usr/bin/env python3
"""Publica uma parte da cache e aciona a atualização do manifesto."""

import argparse
import hashlib
import json
import os
import shutil
import subprocess
import sys
import tempfile
import time
import uuid
import zipfile
from pathlib import Path, PurePosixPath
from urllib.parse import quote, unquote, urlsplit

REPO = "risecityrp/risecity"
WORKFLOW = "atualizar-manifesto.yml"


def gh(*args):
    return subprocess.check_output(["gh", *args], encoding="utf-8")


def manifest():
    data = json.loads(gh("release", "download", "cache-manifest", "--repo", REPO,
                         "--pattern", "manifest.json", "--output", "-"))
    parts = data["parts"]
    by_id = {part["id"]: part for part in parts}
    if data.get("complete") is not True or len(parts) != 21 or len(by_id) != 21:
        raise ValueError("O manifesto publicado precisa conter as 21 partes.")
    return by_id


def release_target(part):
    url = urlsplit(part["url"])
    prefix = f"/{REPO}/releases/download/"
    if url.scheme != "https" or url.netloc != "github.com" or not url.path.startswith(prefix):
        raise ValueError("A URL da parte está fora das releases do Rise City.")
    tag, name = (unquote(value) for value in url.path[len(prefix):].split("/", 1))
    if not tag.startswith("cache-") or tag == "cache-manifest" or any(
        not value or value in (".", "..") or "/" in value or "\\" in value or "#" in value
        for value in (tag, name)
    ):
        raise ValueError("Tag ou nome de arquivo inválido no manifesto.")
    return tag, name


def validate_file(path, part):
    if not path.is_file() or path.stat().st_size == 0:
        raise ValueError(f"Arquivo ausente ou vazio: {path}")
    if part["type"] == "zip":
        expected = {row["path"] for row in part["files"]}
        with zipfile.ZipFile(path) as archive:
            names = [entry.filename for entry in archive.infolist() if not entry.is_dir()]
            if len(names) != len(set(names)) or not expected.intersection(names):
                raise ValueError("O ZIP tem entradas duplicadas ou sua estrutura difere da parte publicada.")
            if any(name.startswith("/") or "\\" in name or ".." in PurePosixPath(name).parts
                   for name in names):
                raise ValueError("O ZIP contém um caminho inválido.")
            broken = archive.testzip()
            if broken is not None:
                raise ValueError(f"CRC inválido no ZIP: {broken}")
    elif part["type"] != "file" or len(part["files"]) != 1:
        raise ValueError("Tipo de parte inesperado no manifesto.")
    with path.open("rb") as stream:
        digest = hashlib.file_digest(stream, "sha256").hexdigest()
    return path.stat().st_size, digest


def assets(tag):
    release = json.loads(gh("api", f"repos/{REPO}/releases/tags/{quote(tag, safe='')}"))
    return {asset["name"]: asset for asset in release["assets"] if asset["state"] == "uploaded"}


def rename(id_, name):
    gh("api", "--method", "PATCH", f"repos/{REPO}/releases/assets/{id_}", "-f", f"name={name}")


def matches(asset, size, digest):
    return asset is not None and (asset["size"], asset.get("digest")) == (size, f"sha256:{digest}")


def manifest_matches(part, size, digest):
    if (part["size"], part["sha256"]) != (size, digest):
        return False
    if part["type"] == "file":
        row, = part["files"]
        return (row["size"], row["sha256"]) == (size, digest)
    return True


def promote(path, tag, name, old, size, digest):
    nonce = uuid.uuid4().hex
    staged = f"rc-pendente-{nonce}-{name}"
    backup = f"rc-anterior-{nonce}-{name}"
    with tempfile.TemporaryDirectory() as temp:
        upload = Path(temp) / staged
        try:
            os.link(path, upload)
        except OSError:
            shutil.copyfile(path, upload)
        gh("release", "upload", tag, str(upload), "--repo", REPO)

    available = assets(tag)
    candidate = available.get(staged)
    if not matches(candidate, size, digest):
        raise ValueError(f"O GitHub não confirmou a integridade do arquivo temporário {staged}.")
    if available.get(name, {}).get("id") != old["id"]:
        raise ValueError(f"Outra publicação alterou {name}. O arquivo temporário ficou em {staged}.")

    try:
        rename(old["id"], backup)
        rename(candidate["id"], name)
    except subprocess.CalledProcessError:
        available = assets(tag)
        active = available.get(name)
        if active is None and available.get(backup, {}).get("id") == old["id"]:
            rename(old["id"], name)
        if active is None or active["id"] != candidate["id"]:
            raise RuntimeError(f"Falha ao publicar {name}. Arquivo temporário: {staged}.")

    active = assets(tag).get(name)
    if not matches(active, size, digest) or active["id"] != candidate["id"]:
        raise RuntimeError(f"Não foi possível confirmar {name}. Cópia anterior: {backup}.")
    print(f"Publicado: {tag}/{name}. Cópia anterior: {backup}.", flush=True)
    return backup


def wait_for_manifest(part_id, size, digest):
    deadline = time.monotonic() + 300
    while time.monotonic() < deadline:
        try:
            part = manifest()[part_id]
        except subprocess.CalledProcessError:
            # Durante a troca, o manifesto pode ficar brevemente indisponível.
            pass
        else:
            if manifest_matches(part, size, digest):
                return
        time.sleep(5)
    raise RuntimeError("Manifesto ainda pendente. Confira a execução de Atualizar manifesto Rise City no GitHub Actions.")


def publish(part_id, path, dry_run):
    parts = manifest()
    if part_id not in parts:
        raise ValueError(f"Parte desconhecida: {part_id}. Opções: {', '.join(parts)}")
    part = parts[part_id]
    tag, name = release_target(part)
    size, digest = validate_file(path, part)
    old = assets(tag).get(name)
    if old is None:
        raise ValueError(f"Arquivo publicado ausente em {tag}/{name}.")
    already_uploaded = matches(old, size, digest)
    already_current = manifest_matches(part, size, digest)
    if dry_run:
        print(f"Validado: {tag}/{name}, {size} bytes, SHA-256 {digest}.")
        return
    if already_uploaded and already_current:
        print("O arquivo e o manifesto já estão em dia.")
        return

    backup = None if already_uploaded else promote(path, tag, name, old, size, digest)
    gh("workflow", "run", WORKFLOW, "--repo", REPO, "--ref", "main")
    print("Atualização do manifesto solicitada ao GitHub Actions.", flush=True)
    wait_for_manifest(part_id, size, digest)
    print(f"Manifesto confirmado para {part_id}.", flush=True)
    if backup is not None and assets(tag).get(backup, {}).get("id") == old["id"]:
        gh("api", "--method", "DELETE", f"repos/{REPO}/releases/assets/{old['id']}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("parte", help="ID da parte no manifesto, por exemplo anim-ped")
    parser.add_argument("arquivo", type=Path)
    parser.add_argument("--dry-run", action="store_true", help="Apenas valida o arquivo e seu destino")
    args = parser.parse_args()
    try:
        publish(args.parte, args.arquivo, args.dry_run)
    except (KeyError, OSError, RuntimeError, ValueError, zipfile.BadZipFile, subprocess.CalledProcessError) as error:
        print(error, file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
