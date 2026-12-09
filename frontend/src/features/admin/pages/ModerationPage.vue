<template>
  <h2>{{ t('admin.moderationTitle') }}</h2>

  <div class="tabs">
    <button :class="{ active: tab === 'threads' }" @click="switchTab('threads')">
      {{ t('admin.hiddenThreads') }}
    </button>
    <button :class="{ active: tab === 'comments' }" @click="switchTab('comments')">
      {{ t('admin.hiddenComments') }}
    </button>
    <button :class="{ active: tab === 'logs' }" @click="switchTab('logs')">
      {{ t('admin.logs') }}
    </button>
  </div>

  <div v-if="tab === 'threads'" class="filters">
    <select v-model="threadStatus" class="filter-select" @change="loadThreads(0)">
      <option value="">{{ t('admin.allStatuses') }}</option>
      <option value="ACTIVE">{{ label('status', 'ACTIVE') }}</option>
      <option value="LOCKED">{{ label('status', 'LOCKED') }}</option>
      <option value="ARCHIVED">{{ label('status', 'ARCHIVED') }}</option>
      <option value="DELETED">{{ label('status', 'DELETED') }}</option>
    </select>
    <select v-model="threadVisibility" class="filter-select" @change="loadThreads(0)">
      <option value="">{{ t('admin.allVisibility') }}</option>
      <option value="PUBLIC">{{ label('visibility', 'PUBLIC') }}</option>
      <option value="PRIVATE">{{ label('visibility', 'PRIVATE') }}</option>
    </select>
  </div>

  <div v-if="adminStore.loading" class="loading">{{ t('common.loading') }}</div>
  <div v-else-if="adminStore.error" class="error">{{ adminStore.error }}</div>

  <div v-else-if="tab === 'threads'" class="list">
    <div v-for="thread in adminStore.moderationThreads" :key="thread.id" class="item-card">
      <div class="item-header">
        <router-link :to="`/thread/${thread.id}`" class="item-title">{{
          thread.title
        }}</router-link>
        <span class="badge">{{ label('status', thread.status) }}</span>
        <span class="badge">{{ label('visibility', thread.visibility) }}</span>
      </div>
      <div v-if="canManage(thread.createdBy)" class="item-actions">
        <button class="btn btn-small" @click="toggleThreadVisibility(thread.id)">
          {{ t('admin.toggleVisibility') }}
        </button>
        <button v-if="isPinnable(thread)" class="btn btn-small" @click="togglePin(thread)">
          {{ thread.pinned ? t('pin.unpin') : t('pin.pin') }}
        </button>
        <button class="btn btn-small" @click="lockThread(thread.id)">
          {{ t('miscUi.admin.lock') }}
        </button>
        <button class="btn btn-small btn-danger" @click="deleteThread(thread.id)">
          {{ t('admin.delete') }}
        </button>
      </div>
    </div>
    <BasePagination
      :page="threadsPage"
      :total-pages="threadsTotalPages"
      @prev="loadThreads(threadsPage - 1)"
      @next="loadThreads(threadsPage + 1)"
    />
  </div>

  <div v-else-if="tab === 'comments'" class="list">
    <div v-for="comment in adminStore.hiddenComments" :key="comment.id" class="item-card">
      <p class="comment-body">{{ comment.body }}</p>
      <div class="item-meta">{{ comment.createdBy?.username }}</div>
      <div v-if="canManage(comment.createdBy)" class="item-actions">
        <button class="btn btn-small" @click="showComment(comment.id)">
          {{ t('admin.show') }}
        </button>
        <button class="btn btn-small btn-danger" @click="deleteComment(comment.id)">
          {{ t('admin.delete') }}
        </button>
      </div>
    </div>
    <BasePagination
      :page="commentsPage"
      :total-pages="commentsTotalPages"
      @prev="loadComments(commentsPage - 1)"
      @next="loadComments(commentsPage + 1)"
    />
  </div>

  <div v-else class="list">
    <div v-for="log in adminStore.moderationLogs" :key="log.id" class="item-card">
      <div class="item-header">
        <strong>{{ log.action }}</strong>
        <span class="badge">{{ log.targetType }}</span>
        <span>#{{ log.targetId }}</span>
      </div>
      <div class="item-meta">{{ log.actor?.username }} · {{ formatDate(log.createdAt) }}</div>
      <p v-if="log.reason" class="log-reason">{{ log.reason }}</p>
    </div>
    <BasePagination
      :page="logsPage"
      :total-pages="logsTotalPages"
      @prev="loadLogs(logsPage - 1)"
      @next="loadLogs(logsPage + 1)"
    />
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { useI18n } from 'vue-i18n'
import BasePagination from '@/shared/ui/BasePagination.vue'
import { useAdminStore } from '@/features/admin/store.js'
import { useNotification } from '@/shared/composables/useNotification.js'
import { errorMessage } from '@/shared/api/errors.js'
import { formatDateTime as formatDate } from '@/shared/utils/format.js'
import { useAuthStore } from '@/features/auth/store.js'
import { canManageContent } from '@/shared/utils/moderation.js'

const { t, te } = useI18n()

// Enum values (status, visibility) are data; only their labels are translated.
const label = (group, value) => {
  const key = `miscUi.admin.${group}.${value}`
  return te(key) ? t(key) : value
}
const adminStore = useAdminStore()
const authStore = useAuthStore()

// A moderator gets no action buttons on content written by an admin (the server answers 403 anyway).
const canManage = (owner) =>
  canManageContent({ actor: authStore.currentUser, ownerId: owner?.id, ownerRole: owner?.role })
const toast = useNotification()

const tab = ref('threads')
const threadStatus = ref('')
const threadVisibility = ref('PRIVATE')
const threadsPage = ref(0)
const threadsTotalPages = ref(0)
const commentsPage = ref(0)
const commentsTotalPages = ref(0)
const logsPage = ref(0)
const logsTotalPages = ref(0)

const loadThreads = async (page = 0) => {
  threadsPage.value = page
  await adminStore.fetchModerationThreads(
    page,
    threadStatus.value || null,
    threadVisibility.value || null
  )
  threadsTotalPages.value = adminStore.moderationThreadsPage.totalPages
}

const loadComments = async (page = 0) => {
  commentsPage.value = page
  await adminStore.fetchHiddenComments(page)
  commentsTotalPages.value = adminStore.hiddenCommentsPage.totalPages
}

const loadLogs = async (page = 0) => {
  logsPage.value = page
  await adminStore.fetchModerationLogs(page)
  logsTotalPages.value = adminStore.moderationLogsPage.totalPages
}

const switchTab = async (nextTab) => {
  tab.value = nextTab
  if (nextTab === 'threads') await loadThreads(0)
  if (nextTab === 'comments') await loadComments(0)
  if (nextTab === 'logs') await loadLogs(0)
}

const runAction = async (action, successKey) => {
  try {
    await action()
    toast.success(t(successKey))
    if (tab.value === 'threads') await loadThreads(threadsPage.value)
    if (tab.value === 'comments') await loadComments(commentsPage.value)
    if (tab.value === 'logs') await loadLogs(logsPage.value)
  } catch (error) {
    toast.error(errorMessage(error, t('admin.actionFailed')))
  }
}

const toggleThreadVisibility = (id) =>
  runAction(() => adminStore.toggleThreadVisibility(id), 'admin.visibilityUpdated')

const isPinnable = (thread) =>
  thread.visibility === 'PUBLIC' && (thread.status === 'ACTIVE' || thread.status === 'LOCKED')

const togglePin = (thread) => {
  const pinned = !thread.pinned
  if (pinned && !window.confirm(t('pin.confirmReplace'))) return
  runAction(() => adminStore.pinThread(thread.id, pinned), pinned ? 'pin.pinned' : 'pin.unpinned')
}

const lockThread = (id) => runAction(() => adminStore.lockThread(id), 'admin.statusUpdated')

const deleteThread = (id) => {
  if (!window.confirm(t('admin.confirmDeleteThread'))) return
  runAction(() => adminStore.deleteThread(id), 'admin.threadDeleted')
}

const showComment = (id) =>
  runAction(() => adminStore.toggleCommentVisibility(id), 'admin.visibilityUpdated')

const deleteComment = (id) => {
  if (!window.confirm(t('admin.confirmDeleteComment'))) return
  runAction(() => adminStore.deleteComment(id), 'admin.commentDeleted')
}

onMounted(() => loadThreads(0))
</script>

<style scoped>
.tabs {
  display: flex;
  gap: 8px;
  margin: 16px 0;
}

.tabs button {
  padding: 8px 14px;
  border: 1px solid #ddd;
  background: white;
  border-radius: 6px;
  cursor: pointer;
}

.tabs button.active {
  background: #007bff;
  color: white;
  border-color: #007bff;
}

.filters {
  display: flex;
  gap: 8px;
  margin-bottom: 16px;
}

.filter-select {
  padding: 8px 12px;
  border: 1px solid #ddd;
  border-radius: 6px;
}

.list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.item-card {
  border: 1px solid #eee;
  border-radius: 8px;
  padding: 14px;
}

.item-header {
  display: flex;
  gap: 8px;
  align-items: center;
  flex-wrap: wrap;
}

.item-title {
  font-weight: 600;
  color: #007bff;
  text-decoration: none;
}

.badge {
  background: #f0f0f0;
  padding: 2px 8px;
  border-radius: 4px;
  font-size: 12px;
}

.item-actions {
  margin-top: 10px;
  display: flex;
  gap: 8px;
}

.btn {
  padding: 6px 12px;
  border: none;
  border-radius: 6px;
  background: #007bff;
  color: white;
  cursor: pointer;
}

.btn-small {
  font-size: 13px;
}

.btn-danger {
  background: #dc3545;
}

.comment-body {
  margin: 0 0 8px;
}

.item-meta,
.log-reason {
  color: #666;
  font-size: 13px;
}
</style>
