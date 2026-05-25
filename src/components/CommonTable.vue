<template>
  <div class="wms-common-table">
    <div class="table-toolbar" v-if="showHeader">
      <div class="left-tools">
        <slot name="title"></slot>
        <el-input v-if="showSearch" v-model="internalSearchText" :placeholder="searchPlaceholder"
          class="toolbar-search-input" clearable @input="onSearch">
          <template #prefix>
            <el-icon>
              <Search />
            </el-icon>
          </template>
        </el-input>
        <slot name="left-actions"></slot>
      </div>

      <div class="right-tools">
        <slot name="actions"></slot>
      </div>
    </div>

    <el-table v-loading="loading" :data="data" style="width: 100%" border stripe v-bind="tableProps">
      <slot></slot>

      <template #empty>
        <el-empty :description="emptyText" :image-size="100" />
      </template>
    </el-table>

    <div class="pagination-container" v-if="showPagination && pagination.total > 0">
      <el-pagination v-model:current-page="pagination.currentPage" v-model:page-size="pagination.pageSize"
        :page-sizes="[10, 20, 50, 100]" layout="total, sizes, prev, pager, next, jumper" :total="pagination.total"
        background @size-change="(val) => $emit('sizeChange', val)"
        @current-change="(val) => $emit('currentChange', val)" />
    </div>
  </div>
</template>

<script setup>
import { onBeforeUnmount, ref } from 'vue'
import { Search } from '@element-plus/icons-vue'

const props = defineProps({
  loading: Boolean,
  data: { type: Array, default: () => [] },
  pagination: { type: Object, default: () => ({ currentPage: 1, pageSize: 10, total: 0 }) },
  showHeader: { type: Boolean, default: true },
  showSearch: { type: Boolean, default: true },
  searchPlaceholder: { type: String, default: '请输入关键词搜索' },
  showPagination: { type: Boolean, default: true },
  emptyText: { type: String, default: '暂无数据' },
  tableProps: { type: Object, default: () => ({}) }
})

const emit = defineEmits(['search', 'sizeChange', 'currentChange'])

const internalSearchText = ref('')
let timer = null

const onSearch = () => {
  clearTimeout(timer)
  timer = setTimeout(() => {
    emit('search', internalSearchText.value)
  }, 300)
}

onBeforeUnmount(() => {
  clearTimeout(timer)
})
</script>

<style scoped>
.table-toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 16px;
}

.left-tools {
  display: flex;
  align-items: center;
  gap: 12px;
}

.toolbar-search-input {
  width: 240px;
}

.pagination-container {
  margin-top: 20px;
  display: flex;
  justify-content: flex-end;
}
</style>
