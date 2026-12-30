const REPO = "risecityrp/risecity";
const API = `https://api.github.com/repos/${REPO}`;
const RELEASES = `https://github.com/${REPO}/releases/download/`;
const WORKFLOW = `${API}/actions/workflows/atualizar-manifesto.yml`;
const COOLDOWN_MS = 60_000;
const SHA256 = /^sha256:[a-f0-9]{64}$/;

function github(token, fetcher) {
  return async (url, init = {}) => {
    const response = await fetcher(url, {
      ...init,
      cache: "no-store",
      redirect: "manual",
      headers: {
        "Accept": "application/vnd.github+json",
        "Authorization": `Bearer ${token}`,
        "Content-Type": "application/json",
        "User-Agent": "RiseCityCacheWatch",
      },
    });
    if (!response.ok) {
      const details = await response.json().catch(() => null);
      const message = typeof details?.message === "string"
        ? ` (${details.message.replaceAll(token, "[redigido]").slice(0, 240)})`
        : "";
      throw new Error(`GitHub respondeu HTTP ${response.status} em ${new URL(url).pathname}${message}`);
    }
    return response;
  };
}

async function getReleases(api) {
  const byTag = new Map();
  for (let page = 1; ; page++) {
    const releases = await (await api(`${API}/releases?per_page=100&page=${page}`)).json();
    for (const release of releases) {
      if (!release.draft) byTag.set(release.tag_name, release.assets);
    }
    if (releases.length < 100) return byTag;
  }
}

function findAsset(releases, tag, name) {
  const asset = releases.get(tag)?.find(a => a.name === name && a.state === "uploaded");
  if (!asset || !SHA256.test(asset.digest) || !Number.isSafeInteger(asset.size) || asset.size <= 0) {
    throw new Error(`Asset indisponível ou sem metadados válidos: ${tag}/${name}`);
  }
  return asset;
}

async function manifestParts(releases, fetcher) {
  const expected = findAsset(releases, "cache-manifest", "manifest.json");
  const response = await fetcher(`${RELEASES}cache-manifest/manifest.json?asset=${expected.id}`, {
    cache: "no-store",
  });
  if (!response.ok) throw new Error(`Manifesto indisponível: HTTP ${response.status}`);
  const body = await response.arrayBuffer();
  const hash = await crypto.subtle.digest("SHA-256", body);
  const digest = `sha256:${Array.from(new Uint8Array(hash), byte => byte.toString(16).padStart(2, "0")).join("")}`;
  if (body.byteLength !== expected.size || digest !== expected.digest) {
    throw new Error("O manifesto servido pela CDN ainda difere do asset publicado.");
  }
  const manifest = JSON.parse(new TextDecoder().decode(body));
  if (manifest.complete !== true || !Array.isArray(manifest.parts) || manifest.parts.length !== 21 ||
      new Set(manifest.parts.map(p => p.id)).size !== 21) {
    throw new Error("O manifesto precisa conter 21 partes distintas e estar completo.");
  }
  return manifest.parts;
}

function changedAssets(releases, parts) {
  const changed = [];
  for (const part of parts) {
    const target = part.url.startsWith(RELEASES) ? part.url.slice(RELEASES.length).split("/") : [];
    if (target.length !== 2) throw new Error(`URL de parte inesperada: ${part.id}`);
    const [tag, name] = target.map(decodeURIComponent);
    const asset = findAsset(releases, tag, name);
    if (asset.digest !== `sha256:${part.sha256}` || asset.size !== part.size) {
      changed.push([part.id, asset.digest]);
    }
  }
  return changed;
}

export async function checkCache(token, storage, fetcher = fetch, now = Date.now) {
  if (!token) throw new Error("O segredo RISECITY_GITHUB_ACTIONS_TOKEN precisa estar configurado.");
  const api = github(token, fetcher);
  const releases = await getReleases(api);
  const changed = changedAssets(releases, await manifestParts(releases, fetcher));
  if (changed.length === 0) {
    await storage.delete("dispatch");
    return "unchanged";
  }

  const fingerprint = JSON.stringify(changed);
  const previous = await storage.get("dispatch");
  if (previous?.fingerprint === fingerprint && now() - previous.at < COOLDOWN_MS) {
    return "dispatch-cooldown";
  }

  const runs = await (await api(`${WORKFLOW}/runs?per_page=10`)).json();
  if (runs.workflow_runs.some(run => run.status !== "completed")) return "workflow-pending";

  await storage.put("dispatch", { fingerprint, at: now() });
  await api(`${WORKFLOW}/dispatches`, { method: "POST", body: JSON.stringify({ ref: "main" }) });
  console.log("Manifesto solicitado para", changed.map(([id]) => id).join(", "));
  return "dispatched";
}
