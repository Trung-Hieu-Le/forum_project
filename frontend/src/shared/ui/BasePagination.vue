<template>
  <div class="pagination">
    <button :disabled="page <= 0" @click="$emit('prev')">{{ t('admin.prev') }}</button>
    <span>{{ page + 1 }} / {{ Math.max(totalPages, 1) }}</span>
    <button :disabled="page + 1 >= totalPages" @click="$emit('next')">{{ t('admin.next') }}</button>
  </div>
</template>

<script setup>
import { useI18n } from 'vue-i18n'

defineProps({
  page: { type: Number, required: true },
  totalPages: { type: Number, required: true },
})
defineEmits(['prev', 'next'])

const { t } = useI18n()
</script>

<style scoped>
.pagination {
  display: flex;
  gap: 12px;
  align-items: center;
  margin-top: 16px;
}
</style>
