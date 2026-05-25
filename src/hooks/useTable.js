import { ref, reactive, shallowRef } from "vue";

export function useTable(fetchData) {
  const loading = ref(false);
  const data = shallowRef([]);
  let lastParams = {};

  const pagination = reactive({
    currentPage: 1,
    pageSize: 10,
    total: 0,
  });

  const loadData = async (params) => {
    if (params !== undefined) {
      lastParams = { ...params };
    }
    loading.value = true;
    try {
      const queryParams = {
        page: pagination.currentPage,
        pageSize: pagination.pageSize,
        ...lastParams,
      };
      const result = await fetchData(queryParams);
      const payload = normalizeTableResult(result);

      const tableData = Array.isArray(payload)
        ? payload
        : Array.isArray(payload?.data)
          ? payload.data
        : Array.isArray(payload?.records)
          ? payload.records
          : Array.isArray(payload?.list)
            ? payload.list
            : Array.isArray(payload?.items)
              ? payload.items
            : [];

      data.value = tableData;
      pagination.total =
        typeof payload?.total === "number"
          ? payload.total
          : typeof result?.total === "number"
            ? result.total
            : tableData.length;
    } catch (err) {
      console.error("加载数据失败:", err);
      data.value = [];
      pagination.total = 0;
    } finally {
      loading.value = false;
    }
  };

  const handleSizeChange = (size) => {
    pagination.pageSize = size;
    loadData();
  };

  const handleCurrentChange = (current) => {
    pagination.currentPage = current;
    loadData();
  };

  return {
    loading,
    data,
    pagination,
    loadData,
    handleSizeChange,
    handleCurrentChange,
  };
}

function normalizeTableResult(result) {
  if (isBackendResult(result)) {
    return result.data ?? result;
  }

  if (isBackendResult(result?.data)) {
    return result.data.data ?? result;
  }

  return result;
}

function isBackendResult(value) {
  return Boolean(
    value && typeof value === "object" && typeof value.code === "number" && "data" in value,
  );
}
