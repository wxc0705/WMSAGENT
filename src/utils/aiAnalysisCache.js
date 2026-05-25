export const DEFAULT_AI_CACHE_TTL = 60 * 60 * 1000;

export const readAiAnalysisCache = (key, ttl = DEFAULT_AI_CACHE_TTL) => {
  if (!key) return null;
  try {
    const raw = sessionStorage.getItem(key);
    if (!raw) return null;

    const cache = JSON.parse(raw);
    const cachedAt = Number(cache?.cachedAt || 0);
    if (!cache?.data || !cachedAt || Date.now() - cachedAt > ttl) {
      sessionStorage.removeItem(key);
      return null;
    }

    return cache;
  } catch (error) {
    sessionStorage.removeItem(key);
    return null;
  }
};

export const writeAiAnalysisCache = (key, data) => {
  if (!key) return 0;
  const cachedAt = Date.now();
  sessionStorage.setItem(key, JSON.stringify({ cachedAt, data }));
  return cachedAt;
};

export const formatAiCacheTime = (timestamp) => {
  if (!timestamp) return "";
  return new Date(timestamp).toLocaleTimeString("zh-CN", {
    hour: "2-digit",
    minute: "2-digit",
  });
};
