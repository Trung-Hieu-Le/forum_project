<template>
  <div class="search-container">
    <div class="search-header">
      <h1>{{ t('miscUi.search.title') }}</h1>
      <div class="search-box">
        <input
          v-model="searchQuery"
          type="text"
          :placeholder="t('miscUi.search.placeholder')"
          class="search-input"
          @keyup.enter="performSearch"
        />
        <button class="search-btn" @click="performSearch">{{ t('nav.search') }}</button>
      </div>
      <div class="filters">
        <label>
          <input v-model="searchType" type="radio" value="" @change="performSearch" />
          {{ t('miscUi.search.all') }}
        </label>
        <label>
          <input v-model="searchType" type="radio" value="THREAD" @change="performSearch" />
          {{ t('nav.threads') }}
        </label>
        <label>
          <input v-model="searchType" type="radio" value="COMMENT" @change="performSearch" />
          {{ t('miscUi.search.comments') }}
        </label>
      </div>
    </div>

    <div v-if="loading" class="loading">{{ t('common.loading') }}</div>
    <div v-else-if="error" class="error">{{ error }}</div>
    <div v-else-if="results.length === 0" class="empty">
      <p v-if="searchQuery">{{ t('miscUi.search.noResults', { query: searchQuery }) }}</p>
      <p v-else>{{ t('miscUi.search.enterQuery') }}</p>
    </div>
    <div v-else class="results-list">
      <div
        v-for="result in results"
        :key="`${result.type}-${result.threadId}-${result.commentId}`"
        class="result-item"
        @click="goToThread(result)"
      >
        <div class="result-type">{{ typeLabel(result.type) }}</div>
        <h3 v-if="result.title" class="result-title">{{ result.title }}</h3>
        <p class="result-body">{{ result.body }}</p>
        <div class="result-meta">
          <span class="author">{{ result.authorUsername }}</span>
          <span v-if="result.topicName" class="topic">{{ result.topicName }}</span>
          <span class="date">{{ formatDate(result.createdAt) }}</span>
        </div>
      </div>

      <div v-if="hasMore" class="pagination">
        <button :disabled="loading" @click="loadMore">{{ t('miscUi.search.loadMore') }}</button>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { useSearchStore } from '@/features/search/store.js'
import { useNotification } from '@/shared/composables/useNotification.js'
import { errorMessage } from '@/shared/api/errors.js'
import { formatDate } from '@/shared/utils/format.js'

const { t } = useI18n()
const route = useRoute()
const router = useRouter()
const toast = useNotification()
const searchStore = useSearchStore()

const searchQuery = ref(route.query.q || '')
const searchType = ref(route.query.type || '')
const results = computed(() => searchStore.items)
const loading = computed(() => searchStore.loading)
const error = computed(() => searchStore.error)
const hasMore = computed(() => searchStore.hasMore)

const typeLabel = (type) => {
  if (type === 'THREAD') return t('nav.threads')
  if (type === 'COMMENT') return t('miscUi.search.comments')
  return type
}

const performSearch = async () => {
  try {
    await searchStore.search(searchQuery.value, searchType.value)
    const query = { q: searchQuery.value.trim() }
    if (searchType.value) {
      query.type = searchType.value
    }
    if (query.q) router.push({ query })
  } catch (err) {
    toast.error(errorMessage(err, t('miscUi.search.failed')))
  }
}

const loadMore = async () => {
  try {
    await searchStore.loadMore()
  } catch (err) {
    toast.error(errorMessage(err, t('miscUi.search.loadMoreFailed')))
  }
}

const goToThread = (result) => {
  router.push(`/thread/${result.threadId}`)
}

onMounted(() => {
  if (searchQuery.value) {
    performSearch()
  }
})
</script>

<style scoped>
.search-container {
  max-width: 900px;
  margin: 0 auto;
  padding: 20px;
}

.search-header {
  margin-bottom: 30px;
}

.search-header h1 {
  font-size: 28px;
  margin-bottom: 20px;
  color: #333;
}

.search-box {
  display: flex;
  gap: 10px;
  margin-bottom: 15px;
}

.search-input {
  flex: 1;
  padding: 12px 16px;
  border: 1px solid #ddd;
  border-radius: 8px;
  font-size: 16px;
}

.search-input:focus {
  outline: none;
  border-color: #007bff;
}

.search-btn {
  padding: 12px 24px;
  background: #007bff;
  color: white;
  border: none;
  border-radius: 8px;
  font-size: 16px;
  cursor: pointer;
}

.search-btn:hover {
  background: #0056b3;
}

.filters {
  display: flex;
  gap: 20px;
}

.filters label {
  display: flex;
  align-items: center;
  gap: 5px;
  cursor: pointer;
}

.loading,
.error,
.empty {
  text-align: center;
  padding: 40px;
  color: #666;
}

.error {
  color: #dc3545;
}

.results-list {
  display: flex;
  flex-direction: column;
  gap: 15px;
}

.result-item {
  padding: 20px;
  background: white;
  border: 1px solid #e0e0e0;
  border-radius: 8px;
  cursor: pointer;
  transition: all 0.2s;
}

.result-item:hover {
  border-color: #007bff;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.1);
}

.result-type {
  display: inline-block;
  padding: 4px 12px;
  background: #e7f3ff;
  color: #007bff;
  border-radius: 4px;
  font-size: 12px;
  font-weight: 600;
  text-transform: uppercase;
  margin-bottom: 10px;
}

.result-title {
  font-size: 20px;
  color: #333;
  margin-bottom: 10px;
}

.result-body {
  color: #555;
  line-height: 1.6;
  margin-bottom: 12px;
}

.result-meta {
  display: flex;
  gap: 15px;
  font-size: 14px;
  color: #888;
}

.author {
  font-weight: 600;
  color: #007bff;
}

.pagination {
  text-align: center;
  margin-top: 20px;
}

.pagination button {
  padding: 10px 24px;
  background: #007bff;
  color: white;
  border: none;
  border-radius: 6px;
  cursor: pointer;
}

.pagination button:disabled {
  background: #ccc;
  cursor: not-allowed;
}
</style>
