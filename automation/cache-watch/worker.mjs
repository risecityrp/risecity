import { DurableObject } from "cloudflare:workers";
import { checkCache } from "./check.mjs";

const CHECK_INTERVAL_MS = 15_000;

export default {
  async scheduled(_event, env) {
    const watcher = env.CACHE_WATCHER.getByName("cache-manifest");
    await watcher.ensureAlarm();
  },
  fetch() {
    return new Response(null, { status: 404 });
  },
};

export class CacheWatcher extends DurableObject {
  async ensureAlarm() {
    if (await this.ctx.storage.getAlarm() === null) {
      await this.ctx.storage.setAlarm(Date.now() + 1_000);
    }
  }

  async alarm() {
    const started = Date.now();
    try {
      await checkCache(this.env.RISECITY_GITHUB_ACTIONS_TOKEN, this.ctx.storage);
    } catch (error) {
      console.error(error.message);
    } finally {
      await this.ctx.storage.setAlarm(Math.max(Date.now() + 1_000, started + CHECK_INTERVAL_MS));
    }
  }
}
