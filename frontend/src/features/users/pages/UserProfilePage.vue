<template>
  <div class="profile-page">
    <div v-if="loading" class="state">{{ t('common.loading') }}</div>
    <div v-else-if="error" class="state error">{{ error }}</div>
    <template v-else-if="profile">
      <header class="profile-header">
        <img v-if="profile.avatar" :src="profile.avatar" alt="" class="avatar" />
        <div v-else class="avatar avatar-fallback">
          {{ profile.username?.charAt(0).toUpperCase() }}
        </div>
        <div class="who">
          <h1>{{ profile.fullname || profile.username }}</h1>
          <p class="username">@{{ profile.username }}</p>
          <p v-if="profile.role && profile.role !== 'USER'" class="role">
            {{ t(`miscUi.admin.roles.${profile.role}`) }}
          </p>
        </div>
      </header>

      <FollowButton
        v-if="profile.status === 'ACTIVE' && !isSelf"
        kind="user"
        :target-id="profile.id"
        :followed="profile.followedByMe"
        @changed="onFollowChanged"
      />

      <p v-if="profile.status === 'DELETED'" class="banner" role="status">
        {{ t('profile.deletedBanner') }}
      </p>
      <p v-else-if="profile.status === 'DISABLED'" class="banner" role="status">
        {{ t('profile.disabledBanner') }}
      </p>

      <template v-if="profile.threadCount !== undefined">
        <dl class="stats">
          <div v-if="profile.joinedAt">
            <dt>{{ t('profile.joined') }}</dt>
            <dd>{{ formatDate(profile.joinedAt, { dateStyle: 'medium' }) }}</dd>
          </div>
          <div>
            <dt>{{ t('profile.threads') }}</dt>
            <dd>{{ profile.threadCount }}</dd>
          </div>
          <div>
            <dt>{{ t('profile.comments') }}</dt>
            <dd>{{ profile.commentCount }}</dd>
          </div>
          <div>
            <dt>{{ t('profile.followers') }}</dt>
            <dd>{{ profile.followerCount }}</dd>
          </div>
          <div>
            <dt>{{ t('profile.following') }}</dt>
            <dd>{{ profile.followingCount }}</dd>
          </div>
        </dl>

        <nav class="tabs">
          <button :class="{ active: tab === 'threads' }" @click="selectTab('threads')">
            {{ t('profile.threads') }}
          </button>
          <button :class="{ active: tab === 'comments' }" @click="selectTab('comments')">
            {{ t('profile.comments') }}
          </button>
        </nav>

        <ul class="items">
          <li v-for="item in items" :key="item.id">
            <router-link :to="`/thread/${tab === 'threads' ? item.id : item.threadId}`">
              {{ tab === 'threads' ? item.title : item.threadTitle }}
            </router-link>
            <p v-if="tab === 'comments'" class="comment-body">{{ stripHtml(item.body) }}</p>
            <small>{{ formatDateTime(item.createdAt) }}</small>
          </li>
        </ul>
        <p v-if="!items.length" class="state">{{ t('profile.empty') }}</p>
        <BasePagination
          v-if="totalPages > 1"
          :page="page"
          :total-pages="totalPages"
          @prev="load(page - 1)"
          @next="load(page + 1)"
        />
      </template>
    </template>
  </div>
</template>

<script setup>
import { ref, computed, watch, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { userService } from '@/features/users/api.js'
import { threadService } from '@/features/threads/api.js'
import FollowButton from '@/features/follows/components/FollowButton.vue'
import { useAuthStore } from '@/features/auth/store.js'
import BasePagination from '@/shared/ui/BasePagination.vue'
import { stripHtml } from '@/shared/utils/html.js'
import { errorMessage } from '@/shared/api/errors.js'
import { formatDate, formatDateTime } from '@/shared/utils/format.js'

const { t } = useI18n()
const route = useRoute()
const authStore = useAuthStore()
const isSelf = computed(() => authStore.user?.id === profile.value?.id)

const profile = ref(null)
const loading = ref(false)
const error = ref('')
const tab = ref('threads')
const items = ref([])
const page = ref(0)
const totalPages = ref(0)

const load = async (nextPage = 0) => {
  page.value = nextPage
  try {
    const request =
      tab.value === 'threads'
        ? threadService.getUserThreads(route.params.id, nextPage)
        : userService.getComments(route.params.id, nextPage)
    const data = (await request).data.data
    items.value = data.content
    totalPages.value = data.totalPages
  } catch (e) {
    error.value = errorMessage(e, t('profile.loadFailed'))
  }
}

const onFollowChanged = (followed) => {
  profile.value = {
    ...profile.value,
    followedByMe: followed,
    followerCount: profile.value.followerCount + (followed ? 1 : -1),
  }
}

const selectTab = (name) => {
  tab.value = name
  items.value = []
  return load(0)
}

const loadProfile = async () => {
  loading.value = true
  error.value = ''
  profile.value = null
  tab.value = 'threads'
  try {
    profile.value = (await userService.getProfile(route.params.id)).data.data
    if (profile.value.threadCount !== undefined) await load(0)
  } catch (e) {
    error.value = errorMessage(e, t('profile.loadFailed'))
  } finally {
    loading.value = false
  }
}

onMounted(loadProfile)
watch(() => route.params.id, loadProfile)
</script>

<style scoped>
.profile-page {
  max-width: 800px;
  margin: 0 auto;
}

.profile-header {
  display: flex;
  align-items: center;
  gap: 20px;
}

.who {
  flex: 1;
}

.profile-header h1 {
  margin: 0;
}

.username,
.role {
  margin: 4px 0 0;
  color: #666;
}

.avatar {
  width: 88px;
  height: 88px;
  border-radius: 50%;
  object-fit: cover;
}

.avatar-fallback {
  display: flex;
  align-items: center;
  justify-content: center;
  background: #007bff;
  color: white;
  font-size: 36px;
}

.banner {
  margin: 20px 0;
  padding: 12px 16px;
  border-radius: 6px;
  background: #fff3cd;
  color: #664d03;
}

.stats {
  display: flex;
  gap: 32px;
  margin: 24px 0;
}

.stats dt {
  color: #666;
  font-size: 13px;
}

.stats dd {
  margin: 4px 0 0;
  font-size: 18px;
  font-weight: 600;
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
  padding: 14px 0;
  border-bottom: 1px solid #eee;
}

.comment-body {
  margin: 6px 0;
  color: #444;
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
