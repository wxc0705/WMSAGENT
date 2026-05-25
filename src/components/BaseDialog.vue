<template>
  <el-dialog v-model="dialogVisible" :title="title" :width="width" :close-on-click-modal="false"
    :destroy-on-close="true" draggable :before-close="handleBeforeClose">
    <slot></slot>
    <template #footer>
      <span class="dialog-footer">
        <el-button @click="handleCancel">取消</el-button>
        <el-button type="primary" @click="handleSubmit" :loading="loading">确定</el-button>
      </span>
    </template>
  </el-dialog>
</template>

<script setup>
import { computed } from 'vue'

const props = defineProps({
  visible: Boolean,
  title: String,
  width: { type: String, default: '500px' },
  loading: Boolean
})

const emit = defineEmits(['update:visible', 'submit', 'cancel', 'beforeClose'])

const dialogVisible = computed({
  get: () => props.visible,
  set: (val) => emit('update:visible', val)
})

const handleSubmit = () => emit('submit')
const handleCancel = () => {
  dialogVisible.value = false
  emit('cancel')
}
const handleBeforeClose = (done) => {
  emit('beforeClose', done)
  dialogVisible.value = false
  done()
}
</script>

<style scoped>
.dialog-footer {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
}
</style>