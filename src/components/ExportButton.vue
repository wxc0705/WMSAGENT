<template>
  <el-tooltip content="导出 Excel" placement="left" :show-after="300">
    <button
      class="floating-export-button"
      :class="{ dragging: isDragging, loading }"
      :style="buttonStyle"
      type="button"
      aria-label="导出 Excel"
      @pointerdown="handlePointerDown"
      @click="handleClick"
    >
      <el-icon v-if="!loading"><Download /></el-icon>
      <span v-else class="loading-dot"></span>
    </button>
  </el-tooltip>
</template>

<script setup>
import { computed, onBeforeUnmount, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Download } from '@element-plus/icons-vue'
import { exportExcel } from '../api/export.js'

const props = defineProps({
  type: { type: String, required: true },
  filename: { type: String, default: '' },
  getParams: { type: Function, default: () => ({}) }
})

const buttonSize = 54
const edgeGap = 20
const storageKey = 'wms:export-button-position'
const loading = ref(false)
const isDragging = ref(false)
const movedDuringPointer = ref(false)
const position = ref(loadSavedPosition())
let dragState = null

const buttonStyle = computed(() => ({
  left: `${position.value.x}px`,
  top: `${position.value.y}px`
}))

function handlePointerDown(event) {
  if (event.button !== 0 || loading.value) return
  movedDuringPointer.value = false
  dragState = {
    pointerId: event.pointerId,
    startX: event.clientX,
    startY: event.clientY,
    originX: position.value.x,
    originY: position.value.y
  }
  event.currentTarget.setPointerCapture?.(event.pointerId)
  window.addEventListener('pointermove', handlePointerMove)
  window.addEventListener('pointerup', handlePointerUp)
}

function handlePointerMove(event) {
  if (!dragState || event.pointerId !== dragState.pointerId) return
  const deltaX = event.clientX - dragState.startX
  const deltaY = event.clientY - dragState.startY
  if (Math.abs(deltaX) > 4 || Math.abs(deltaY) > 4) {
    isDragging.value = true
    movedDuringPointer.value = true
  }
  position.value = clampPosition({
    x: dragState.originX + deltaX,
    y: dragState.originY + deltaY
  })
}

function handlePointerUp(event) {
  if (dragState && event.pointerId === dragState.pointerId) {
    savePosition(position.value)
  }
  cleanupDrag()
}

function handleClick() {
  if (movedDuringPointer.value) {
    movedDuringPointer.value = false
    return
  }
  handleExport()
}

async function handleExport() {
  if (loading.value) return
  loading.value = true
  try {
    const response = await exportExcel(props.type, props.getParams())
    const filename = getFilenameFromHeader(response.headers?.['content-disposition'])
      || props.filename
      || `${props.type}.xls`
    downloadBlob(response.data, filename)
    ElMessage.success('导出成功')
  } catch (error) {
    if (!error?.__aborted && !error?.response) {
      ElMessage.error('导出失败')
    }
  } finally {
    loading.value = false
  }
}

function loadSavedPosition() {
  const fallback = defaultPosition()
  try {
    const saved = JSON.parse(localStorage.getItem(storageKey) || 'null')
    if (Number.isFinite(saved?.x) && Number.isFinite(saved?.y)) {
      return clampPosition(saved)
    }
  } catch {
    return fallback
  }
  return fallback
}

function defaultPosition() {
  return {
    x: window.innerWidth - buttonSize - 32,
    y: window.innerHeight - buttonSize - 96
  }
}

function clampPosition(nextPosition) {
  return {
    x: Math.min(Math.max(edgeGap, nextPosition.x), window.innerWidth - buttonSize - edgeGap),
    y: Math.min(Math.max(edgeGap, nextPosition.y), window.innerHeight - buttonSize - edgeGap)
  }
}

function savePosition(nextPosition) {
  localStorage.setItem(storageKey, JSON.stringify(clampPosition(nextPosition)))
}

function cleanupDrag() {
  dragState = null
  isDragging.value = false
  window.removeEventListener('pointermove', handlePointerMove)
  window.removeEventListener('pointerup', handlePointerUp)
}

function downloadBlob(blob, filename) {
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = filename
  link.style.display = 'none'
  document.body.appendChild(link)
  link.click()
  document.body.removeChild(link)
  URL.revokeObjectURL(url)
}

function getFilenameFromHeader(disposition) {
  if (!disposition) {
    return ''
  }

  const utf8Match = disposition.match(/filename\*=UTF-8''([^;]+)/i)
  if (utf8Match?.[1]) {
    return decodeHeaderValue(utf8Match[1])
  }

  const filenameMatch = disposition.match(/filename="?([^";]+)"?/i)
  return filenameMatch?.[1] ? decodeHeaderValue(filenameMatch[1]) : ''
}

function decodeHeaderValue(value) {
  try {
    return decodeURIComponent(value)
  } catch {
    return value
  }
}

onBeforeUnmount(cleanupDrag)
</script>

<style scoped>
.floating-export-button {
  all: unset;
  position: fixed;
  z-index: 3000;
  width: 54px;
  height: 54px;
  min-width: 54px;
  max-width: 54px;
  min-height: 54px;
  max-height: 54px;
  box-sizing: border-box;
  padding: 0;
  border: 0;
  border-radius: 50%;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  overflow: hidden;
  font-size: 0;
  line-height: 1;
  color: #fff;
  background: linear-gradient(135deg, #1677ff, #409eff);
  box-shadow: 0 10px 24px rgba(22, 119, 255, 0.28);
  cursor: grab;
  touch-action: none;
  transition: box-shadow 0.18s ease, transform 0.18s ease;
}

.floating-export-button:hover {
  transform: translateY(-1px);
  box-shadow: 0 14px 28px rgba(22, 119, 255, 0.34);
}

.floating-export-button.dragging {
  cursor: grabbing;
  transform: scale(1.04);
}

.floating-export-button.loading {
  cursor: wait;
}

.floating-export-button .el-icon {
  font-size: 24px;
  width: 24px;
  height: 24px;
}

.loading-dot {
  width: 22px;
  height: 22px;
  border: 3px solid rgba(255, 255, 255, 0.42);
  border-top-color: #fff;
  border-radius: 50%;
  animation: export-spin 0.8s linear infinite;
}

@keyframes export-spin {
  to {
    transform: rotate(360deg);
  }
}
</style>
