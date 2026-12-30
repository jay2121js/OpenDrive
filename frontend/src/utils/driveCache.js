// Owned by one mounted workspace. Nothing is persisted across accounts or reloads.
export function createCache(ttl, maxEntries, now = Date.now) {
  const entries = new Map();
  return {
    clear: () => entries.clear(),
    read(key, fetchData) {
      const old = entries.get(key);
      if (old?.pending) return old;
      if (old && now() - old.time < ttl) return old;
      // Replacing the entry detaches old requests after clear() or eviction.
      const entry = { value: old && now() - old.time < 2 * ttl ? old.value : undefined };
      entries.delete(key);
      entries.set(key, entry);
      if (entries.size > maxEntries) entries.delete(entries.keys().next().value);
      entry.pending = Promise.resolve().then(fetchData).then(
        (value) => {
          entry.value = value;
          entry.time = now();
          delete entry.pending;
          return value;
        },
        (error) => {
          if (entries.get(key) === entry) entries.delete(key);
          throw error;
        },
      );
      return entry;
    },
  };
}

export function createWorkspaceCache() {
  return {
    pages: createCache(15000, 16),
    usage: createCache(60000, 1),
  };
}
