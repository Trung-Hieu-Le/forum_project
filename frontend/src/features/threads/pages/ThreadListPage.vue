<template>
  <div class="thread-list-container">
    <ThreadFeed :title="t('threadsUi.list.title')" />
  </div>
</template>

<script setup>
import { useI18n } from 'vue-i18n'
import ThreadFeed from '@/features/threads/components/ThreadFeed.vue'

const { t } = useI18n()
</script>

<style scoped>
.thread-list-container {
  padding: 24px;
}
</style>
