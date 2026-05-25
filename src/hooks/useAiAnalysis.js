import { computed, ref, unref } from "vue";
import {
  formatAiCacheTime,
  readAiAnalysisCache,
  writeAiAnalysisCache,
} from "../utils/aiAnalysisCache.js";

export function useAiAnalysis(cacheKey, request, fallbackError, options = {}) {
  const data = ref({});
  const loading = ref(false);
  const error = ref("");
  const cachedAt = ref(0);
  let requestSeq = 0;

  const cacheLabel = computed(() =>
    cachedAt.value ? `已缓存 ${formatAiCacheTime(cachedAt.value)}` : "",
  );
  const resolveCacheKey = () => unref(cacheKey);
  const resolveCacheTtl = () => Number(unref(options.ttl)) || undefined;

  async function load(force = false) {
    if (options.enabled && !options.enabled()) return;

    const key = resolveCacheKey();
    if (!force && key) {
      const cache = readAiAnalysisCache(key, resolveCacheTtl());
      if (cache) {
        data.value = cache.data;
        cachedAt.value = cache.cachedAt;
        error.value = "";
        return;
      }
    }

    const seq = ++requestSeq;
    cachedAt.value = 0;
    loading.value = true;
    error.value = "";
    try {
      const result = await request();
      if (seq !== requestSeq) return;
      if (options.acceptResult && !options.acceptResult(result)) return;
      data.value = result || {};
      cachedAt.value = key ? writeAiAnalysisCache(key, data.value) : 0;
    } catch (err) {
      if (seq !== requestSeq) return;
      error.value = err?.message || fallbackError || "AI 分析失败";
    } finally {
      if (seq === requestSeq) loading.value = false;
    }
  }

  return {
    data,
    loading,
    error,
    cachedAt,
    cacheLabel,
    load,
    refresh: () => load(true),
  };
}
