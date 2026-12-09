<template>
  <div class="following-page">
    <h1>{{ t('follow.title') }}</h1>
    <nav class="tabs">
      <button :class="{ active: tab === 'threads' }" @click="select('threads')">
        {{ t('profile.threads') }}
      </button>
      <button :class="{ active: tab === 'users' }" @click="select('users')">
        {{ t('follow.users') }}
      </button>
    </nav>

    <p v-if="error" class="state error">{{ error }}</p>
    <ul class="items">
      <li v-for="item in items" :key="item.id">
        <template v-if="tab === 'threads'">
          <router-link :to="`/thread/${item.id}`">{{ item.title }}</router-link>
          <small>
            <UserLink :user="item.createdBy" />
            · {{ formatDateTime(item.createdAt) }}
          </small>
        </template>
        <UserLink v-else :user="item" avatar />
      </li>
    </ul>
    <p v-if="!loading && !items.length && !error" class="state">{{ t('follow.empty') }}</p>
    <BasePagination
      v-if="totalPages > 1"
      :page="page"
      :total-pages="totalPages"
      @prev="load(page - 1)"
      @next="load(page + 1)"
    />
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { useI18n } from 'vue-i18n'
import { followService } from '@/features/follows/api.js'
import BasePagination from '@/shared/ui/BasePagination.vue'
import UserLink from '@/shared/ui/UserLink.vue'
import { errorMessage } from '@/shared/api/errors.js'
import { formatDateTime } from '@/shared/utils/format.js'

const { t } = useI18n()
const tab = ref('threads')
const items = ref([])
const page = ref(0)
const totalPages = ref(0)
const loading = ref(false)
const error = ref('')

const load = async (nextPage = 0) => {
  loading.value = true
  error.value = ''
  page.value = nextPage
  try {
    const request =
      tab.value === 'threads'
        ? followService.followedThreads(nextPage)
        : followService.followedUsers(nextPage)
    const data = (await request).data.data
    items.value = data.content
    totalPages.value = data.totalPages
  } catch (e) {
    error.value = errorMessage(e, t('follow.failed'))
  } finally {
    loading.value = false
  }
}

const select = (name) => {
  tab.value = name
  items.value = []
  return load(0)
}

onMounted(() => load(0))
</script>

<style scoped>
.following-page {
  max-width: 800px;
  margin: 0 auto;
}

.tabs {
  display: flex;
  gap: 8px;
  border-bottom: 1px solid #e0e0e0;
}

.tabs button {
  padding: 10px 16px;
  border: none;
  border-bottom: 2px solid transparent;
  background: none;
  cursor: pointer;
}

.tabs button.active {
  border-bottom-color: #007bff;
  color: #007bff;
  font-weight: 500;
}

.items {
  margin: 0;
  padding: 0;
  list-style: none;
}

.items li {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 14px 0;
  border-bottom: 1px solid #eee;
}

.items small {
  color: #666;
}

.state {
  padding: 24px;
  text-align: center;
  color: #666;
}

.error {
  color: #dc3545;
}
</style>
