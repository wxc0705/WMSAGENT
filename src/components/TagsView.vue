<template>
  <div class="tags-view-container">
    <button class="scroll-btn left" :disabled="!canScrollLeft" @click="scrollByDistance(-240)">
      <el-icon>
        <ArrowLeft />
      </el-icon>
    </button>

    <div ref="scrollPaneRef" class="tags-scroll-pane" @scroll="updateScrollState">
      <div class="tags-inner">
        <router-link v-for="(tag, index) in visitedViews" :key="tag.path" :ref="el => setTagRef(el, tag.path)"
          :to="tag.path" class="tags-view-item" :class="{ active: isActive(tag) }">
          <span v-if="isActive(tag)" class="active-dot"></span>
          <span class="tag-title">{{ tag.title }}</span>
          <el-icon class="close-icon" :class="{ placeholder: visitedViews.length <= 1 }"
            @click.prevent.stop="closeSelectedTag(index, tag)">
            <Close />
          </el-icon>
        </router-link>
      </div>
    </div>

    <button class="scroll-btn right" :disabled="!canScrollRight" @click="scrollByDistance(240)">
      <el-icon>
        <ArrowRight />
      </el-icon>
    </button>
  </div>
</template>

<script setup>
import { nextTick, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ArrowLeft, ArrowRight, Close } from '@element-plus/icons-vue'

const route = useRoute()
const router = useRouter()
const visitedViews = ref([])
const scrollPaneRef = ref(null)
const tagRefs = new Map()
const canScrollLeft = ref(false)
const canScrollRight = ref(false)

const isActive = (tag) => tag.path === route.path

const addView = () => {
  const { name, path, meta } = route
  if (!name || name === 'Login' || visitedViews.value.some(v => v.path === path)) return

  visitedViews.value.push({
    name,
    path,
    title: meta.title || '未命名'
  })
}

const setTagRef = (el, path) => {
  if (!el) {
    tagRefs.delete(path)
    return
  }
  tagRefs.set(path, el.$el || el)
}

const updateScrollState = () => {
  const pane = scrollPaneRef.value
  if (!pane) return
  canScrollLeft.value = pane.scrollLeft > 0
  canScrollRight.value = pane.scrollLeft + pane.clientWidth < pane.scrollWidth - 1
}

const scrollByDistance = (distance) => {
  scrollPaneRef.value?.scrollBy({ left: distance, behavior: 'smooth' })
}

const moveActiveTagIntoView = async () => {
  await nextTick()
  const pane = scrollPaneRef.value
  const activeEl = tagRefs.get(route.path)
  if (!pane || !activeEl) {
    updateScrollState()
    return
  }

  const paneLeft = pane.scrollLeft
  const paneRight = paneLeft + pane.clientWidth
  const tagLeft = activeEl.offsetLeft
  const tagRight = tagLeft + activeEl.offsetWidth

  if (tagLeft < paneLeft) {
    pane.scrollTo({ left: tagLeft - 12, behavior: 'smooth' })
  } else if (tagRight > paneRight) {
    pane.scrollTo({ left: tagRight - pane.clientWidth + 12, behavior: 'smooth' })
  }

  requestAnimationFrame(updateScrollState)
}

const closeSelectedTag = (index, tag) => {
  visitedViews.value.splice(index, 1)
  tagRefs.delete(tag.path)

  if (!isActive(tag)) {
    nextTick(updateScrollState)
    return
  }

  const nextTag = visitedViews.value[index] || visitedViews.value[index - 1]
  router.push(nextTag ? nextTag.path : '/')
}

watch(() => route.path, async () => {
  addView()
  await moveActiveTagIntoView()
})

onMounted(async () => {
  addView()
  await moveActiveTagIntoView()
  window.addEventListener('resize', updateScrollState)
})

onUnmounted(() => {
  window.removeEventListener('resize', updateScrollState)
})
</script>

<style scoped>
.tags-view-container {
  height: 34px;
  width: 100%;
  display: flex;
  align-items: center;
  background: #fff;
  border-bottom: 1px solid #d8dce5;
  box-shadow: 0 1px 3px rgba(0, 21, 41, .08);
  overflow: hidden;
}

.scroll-btn {
  width: 28px;
  height: 34px;
  flex: 0 0 28px;
  border: 0;
  border-right: 1px solid #d8dce5;
  background: #fff;
  color: #909399;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  font-size: 13px;
}

.scroll-btn.right {
  border-right: 0;
  border-left: 1px solid #d8dce5;
}

.scroll-btn:hover:not(:disabled) {
  color: #409eff;
  background: #f5f7fa;
}

.scroll-btn:disabled {
  color: #c0c4cc;
  cursor: default;
}

.tags-scroll-pane {
  flex: 1;
  height: 34px;
  overflow-x: auto;
  overflow-y: hidden;
  scrollbar-width: none;
}

.tags-scroll-pane::-webkit-scrollbar {
  display: none;
}

.tags-inner {
  display: inline-flex;
  align-items: center;
  height: 34px;
  padding: 0 10px;
  white-space: nowrap;
}

.tags-view-item {
  height: 26px;
  min-width: 116px;
  max-width: 150px;
  margin-right: 10px;
  padding: 0 9px 0 11px;
  border: 1px solid transparent;
  border-radius: 3px;
  background: #f3f3f3;
  color: #606266;
  display: inline-flex;
  align-items: center;
  justify-content: flex-start;
  gap: 6px;
  text-decoration: none;
  font-size: 13px;
  line-height: 26px;
  vertical-align: middle;
  transition: none;
}

.tags-view-item.active {
  background: #e8f4ff;
  border-color: #91caff;
  color: #1890ff;
}

.active-dot {
  width: 7px;
  height: 7px;
  flex: 0 0 7px;
  border-radius: 50%;
  background: #1890ff;
}

.tag-title {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  text-align: center;
  white-space: nowrap;
}

.close-icon {
  width: 14px;
  height: 14px;
  flex: 0 0 14px;
  border-radius: 50%;
  font-size: 12px;
  color: #909399;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.close-icon:hover {
  background: #b4bccc;
  color: #fff;
}

.close-icon.placeholder {
  visibility: hidden;
  pointer-events: none;
}
</style>
