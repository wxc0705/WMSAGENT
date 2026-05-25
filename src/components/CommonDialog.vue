<template>
  <el-dialog v-model="dialogVisible" :title="title" :width="width" :close-on-click-modal="closeOnClickModal"
    :destroy-on-close="destroyOnClose" :draggable="draggable" :before-close="handleBeforeClose" class="wms-base-dialog">
    <slot></slot>

    <template #footer>
      <span class="dialog-footer">
        <el-button @click="handleCancel">取消</el-button>
        <el-button type="primary" @click="handleSubmit" :loading="loading">
          确定
        </el-button>
      </span>
    </template>
  </el-dialog>
</template>

<script setup>
import { computed } from 'vue'

const props = defineProps({
  // 双向绑定的显示状态
  visible: {
    type: Boolean,
    default: false
  },
  title: {
    type: String,
    default: '提示'
  },
  width: {
    type: String,
    default: '500px'
  },
  loading: {
    type: Boolean,
    default: false
  },
  // WMS 场景默认禁止点击遮罩层关闭，防误触导致表单丢失
  closeOnClickModal: {
    type: Boolean,
    default: false
  },
  // WMS 场景默认关闭即销毁，防止下一次打开出现数据/校验残留
  destroyOnClose: {
    type: Boolean,
    default: true
  },
  // 允许拖拽，方便用户看背后的表格数据
  draggable: {
    type: Boolean,
    default: true
  }
})

const emit = defineEmits([
  'update:visible',
  'submit',
  'cancel',
  'beforeClose'
])

// Vue3 优雅透传 v-model 的标准写法（利用 computed 的 getter/setter）
const dialogVisible = computed({
  get: () => props.visible,
  set: (val) => {
    emit('update:visible', val)
  }
})

// 处理提交
const handleSubmit = () => {
  emit('submit')
}

// 处理取消
const handleCancel = () => {
  emit('cancel')
  // 触发 computed 的 set，自动抛出 update:visible
  dialogVisible.value = false
}

// 处理对话框右上角 X 号关闭前
const handleBeforeClose = (done) => {
  // 如果父组件传了 beforeClose，则触发父组件逻辑
  emit('beforeClose', done)
  // 否则直接关闭
  dialogVisible.value = false
  done()
}
</script>

<style scoped>
.dialog-footer {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  /* 使用 gap 代替 margin，间距控制更现代 */
}

/* 如果需要对弹窗整体进行微调，可以利用这个 class */
:deep(.el-dialog__header) {
  margin-right: 0;
  border-bottom: 1px solid #f0f0f0;
  padding-bottom: 15px;
}
</style>