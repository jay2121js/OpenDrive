import test from "node:test";
import assert from "node:assert/strict";
import { createCache, createWorkspaceCache } from "../src/utils/driveCache.js";

test("shares concurrent requests, serves recent data and revalidates stale data", async () => {
  let time = 0;
  let calls = 0;
  const cache = createCache(15, 2, () => time);
  const read = () => cache.read("folder", () => ++calls);
  const first = read();
  assert.equal(read().pending, first.pending);
  await first.pending;
  assert.equal(read().value, 1);
  assert.equal(read().pending, undefined);
  time = 16;
  const stale = read();
  assert.equal(stale.value, 1);
  assert.equal(await stale.pending, 2);
  time = 47;
  const expired = read();
  assert.equal(expired.value, undefined);
  assert.equal(await expired.pending, 3);
});

test("late responses cannot repopulate cleared data or cross workspaces", async () => {
  const { pages, usage } = createWorkspaceCache();
  const old = pages.read("root", () => "old");
  await usage.read("usage", () => 20).pending;
  pages.clear();
  const fresh = pages.read("root", () => "new");
  await Promise.all([old.pending, fresh.pending]);
  assert.equal(pages.read("root").value, "new");
  assert.equal(usage.read("usage").value, 20);
  const other = createWorkspaceCache();
  assert.equal(await other.pages.read("root", () => "other").pending, "other");
  assert.equal(await other.usage.read("usage", () => 0).pending, 0);
});

test("errors are retried and the cache is bounded", async () => {
  const cache = createCache(10000, 1);
  await assert.rejects(cache.read("a", () => Promise.reject(Error("failed"))).pending);
  assert.equal(await cache.read("a", () => 1).pending, 1);
  await cache.read("b", () => 2).pending;
  assert.equal(await cache.read("a", () => 3).pending, 3);
});
