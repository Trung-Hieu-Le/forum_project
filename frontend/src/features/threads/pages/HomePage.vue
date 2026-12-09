<template>
  <div class="page">
    <ThreadFeed :title="t('nav.home')" :create-label="t('threadsUi.feed.createPost')" />
  </div>
</template>

<script setup>
import { useI18n } from 'vue-i18n'
import ThreadFeed from '@/features/threads/components/ThreadFeed.vue'

const { t } = useI18n()
</script>

<style scoped>
.page {
  padding: 24px;
}
</style>
