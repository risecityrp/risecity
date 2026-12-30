import assert from "node:assert/strict";
import { createHash } from "node:crypto";
import test from "node:test";
import { checkCache } from "./check.mjs";

const OLD = "a".repeat(64);
const NEW = "b".repeat(64);
const ROOT = "https://github.com/risecityrp/risecity/releases/download/";

function fake({ changed = [], missing = false, busy = false, staleManifest = false, dispatchStatus = 204 } = {}) {
  const parts = Array.from({ length: 21 }, (_, i) => ({
    id: `part-${i}`,
    url: `${ROOT}cache-part-${i}/asset-${i}.zip`,
    sha256: OLD,
    size: 1000,
  }));
  let manifest = JSON.stringify({ complete: true, parts });
  const releaseAssets = parts.map((part, i) => ({
    tag_name: `cache-part-${i}`,
    assets: missing && i === 0 ? [] : [{
      name: `asset-${i}.zip`,
      state: "uploaded",
      digest: `sha256:${changed.includes(i) ? NEW : OLD}`,
      size: part.size,
    }],
  }));
  const releases = [{
    tag_name: "cache-manifest",
    assets: [{
      id: 980,
      name: "manifest.json",
      state: "uploaded",
      size: Buffer.byteLength(manifest),
      digest: `sha256:${createHash("sha256").update(manifest).digest("hex")}`,
    }],
  }, ...releaseAssets];
  const calls = [];
  const state = new Map();
  const storage = {
    delete: async key => state.delete(key),
    get: async key => state.get(key),
    put: async (key, value) => state.set(key, value),
  };
  const fetcher = async (url, init) => {
    calls.push([url, init]);
    if (url.startsWith(ROOT)) {
      assert.equal(init.headers?.Authorization, undefined);
      return new Response(staleManifest ? "{}" : manifest);
    }
    assert.equal(new URL(url).hostname, "api.github.com");
    assert.equal(init.headers.Authorization, "Bearer test-credential");
    if (url.includes("/releases?")) return Response.json(releases);
    if (url.includes("/runs?")) {
      return Response.json({ workflow_runs: busy ? [{ status: "in_progress" }] : [] });
    }
    assert.ok(url.endsWith("/atualizar-manifesto.yml/dispatches"));
    assert.equal(init.method, "POST");
    assert.deepEqual(JSON.parse(init.body), { ref: "main" });
    if (dispatchStatus === 403) {
      return Response.json({ message: "Resource not accessible by personal access token" }, { status: 403 });
    }
    return new Response(null, { status: dispatchStatus });
  };
  return {
    calls,
    dispatches: () => calls.filter(([, init]) => init.method === "POST"),
    check: (now = 100_000) => checkCache("test-credential", storage, fetcher, () => now),
    replaceAsset(index, sha256) {
      releaseAssets[index].assets[0].digest = `sha256:${sha256}`;
    },
    publishManifest(index, sha256) {
      parts[index].sha256 = sha256;
      manifest = JSON.stringify({ complete: true, parts });
      const asset = releases[0].assets[0];
      asset.id += 1;
      asset.size = Buffer.byteLength(manifest);
      asset.digest = `sha256:${createHash("sha256").update(manifest).digest("hex")}`;
    },
  };
}

test("cache em dia consulta o catálogo e o manifesto sem disparar Actions", async () => {
  const server = fake();
  assert.equal(await server.check(), "unchanged");
  assert.equal(server.calls.length, 2);
  assert.equal(server.dispatches().length, 0);
});

test("troca de assets detectada por SHA, mesmo com o mesmo tamanho, dispara uma vez", async () => {
  const server = fake({ changed: [0, 20] });
  assert.equal(await server.check(), "dispatched");
  assert.equal(await server.check(115_000), "dispatch-cooldown");
  assert.equal(server.dispatches().length, 1);
});

test("trocar para a versão nova, voltar para a antiga e reenviar a nova dispara a cada mudança", async () => {
  const server = fake();
  assert.equal(await server.check(100_000), "unchanged");
  for (const [index, version] of [NEW, OLD, NEW].entries()) {
    const now = 110_000 + index * 10_000;
    server.replaceAsset(0, version);
    assert.equal(await server.check(now), "dispatched");
    server.publishManifest(0, version);
    assert.equal(await server.check(now + 1_000), "unchanged");
  }
  assert.equal(server.dispatches().length, 3);
});

test("disparo recusado registra a causa e aguarda antes de tentar de novo", async () => {
  const server = fake({ changed: [0], dispatchStatus: 403 });
  await assert.rejects(server.check(), /HTTP 403.*Resource not accessible/);
  assert.equal(await server.check(115_000), "dispatch-cooldown");
  assert.equal(server.dispatches().length, 1);
  await assert.rejects(server.check(160_000), /HTTP 403/);
  assert.equal(server.dispatches().length, 2);
});

test("upload ainda incompleto preserva o manifesto atual", async () => {
  const server = fake({ changed: [1], missing: true });
  await assert.rejects(server.check(), /Asset indisponível/);
  assert.equal(server.dispatches().length, 0);
});

test("manifesto antigo na CDN não dispara uma execução duplicada", async () => {
  const server = fake({ changed: [0], staleManifest: true });
  await assert.rejects(server.check(), /ainda difere/);
  assert.equal(server.dispatches().length, 0);
});

test("espera a execução em andamento e mantém o cron como recuperação", async () => {
  const server = fake({ changed: [0], busy: true });
  assert.equal(await server.check(), "workflow-pending");
  assert.equal(server.dispatches().length, 0);
});
