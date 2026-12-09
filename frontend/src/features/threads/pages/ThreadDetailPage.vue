<template>
  <div class="thread-detail-container">
    <router-link to="/home" class="breadcrumb-link"
      >← {{ t('threadsUi.detail.backToHome') }}</router-link
    >

    <div v-if="threadStore.loading && !threadStore.currentThread" class="loading-state">
      <div class="spinner"></div>
      <p>{{ t('threadsUi.detail.loading') }}</p>
    </div>

    <template v-else-if="threadStore.currentThread">
      <article class="thread-detail" :class="{ 'thread-hidden': isHidden }">
        <header class="detail-header">
          <h1 class="thread-title">{{ currentThread.title }}</h1>
          <div class="detail-meta">
            <span class="meta-badge">{{ currentThread.topic?.name }}</span>
            <span v-if="isHidden" class="meta-badge-hidden">{{
              t('threadsUi.detail.hidden')
            }}</span>
            <FollowButton kind="thread" :target-id="currentThread.id" />
          </div>
        </header>

        <div class="thread-info">
          <span class="info-item">
            <strong>{{ t('threadsUi.detail.author') }}</strong>
            <UserLink :user="currentThread.createdBy" />
          </span>
          <span class="info-item">
            <strong>{{ t('threadsUi.detail.created') }}</strong>
            {{ formatDate(currentThread.createdAt) }}
          </span>
          <span v-if="isEdited" class="info-item">
            <strong>{{ t('threadsUi.detail.updated') }}</strong>
            {{ formatDate(currentThread.updatedAt) }}
          </span>
        </div>

        <!-- eslint-disable-next-line vue/no-v-html -- passed through sanitizeHtml (DOMPurify) -->
        <div class="thread-body rich-content" v-html="sanitizedBody"></div>

        <div v-if="isOwnerOrAdmin || canPin" class="thread-actions">
          <button
            v-if="canPin"
            class="btn btn-outline"
            :disabled="threadStore.loading"
            @click="togglePin"
          >
            {{ currentThread.pinned ? t('pin.unpin') : t('pin.pin') }}
          </button>
          <button
            v-if="canToggleVisibility"
            class="btn btn-outline"
            :disabled="threadStore.loading"
            @click="toggleVisibility"
          >
            {{ isHidden ? t('threadsUi.detail.showPost') : t('threadsUi.detail.hidePost') }}
          </button>
          <button
            class="btn btn-warning"
            :disabled="threadStore.loading"
            @click="editCurrentThread"
          >
            {{ t('admin.edit') }}
          </button>
          <button
            class="btn btn-danger"
            :disabled="threadStore.loading"
            @click="confirmDeleteThread"
          >
            {{ t('admin.delete') }}
          </button>
        </div>
      </article>

      <CommentList
        :thread-id="currentThread.id"
        :comment-count="currentThread.commentCount || 0"
        @comment-count-changed="updateCommentCount"
      />
    </template>

    <div v-else class="error-state">
      <p>{{ loadErrorText }}</p>
      <button v-if="loadError === 'error'" class="btn btn-secondary" @click="retryLoad">
        {{ t('threadsUi.detail.retry') }}
      </button>
      <router-link to="/home" class="btn btn-primary">{{
        t('threadsUi.detail.backToHome')
      }}</router-link>
    </div>

    <ThreadCreateModal
      :is-open="isEditModalOpen"
      :editing-thread="editingThreadData"
      :topics="topics"
      @close="closeEditModal"
      @submit="handleEditSubmit"
    />
  </div>
</template>

<script setup>
import { ref, computed, watch, onBeforeUnmount } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { useThreadStore } from '@/features/threads/store.js'
import { useCommentStore } from '@/features/comments/store.js'
import { useTopicStore } from '@/features/topics/store.js'
import CommentList from '@/features/comments/components/CommentList.vue'
import ThreadCreateModal from '@/features/threads/components/ThreadCreateModal.vue'
import { useAuthStore } from '@/features/auth/store.js'
import { useNotification } from '@/shared/composables/useNotification.js'
import { formatDateTime as formatDate, wasEdited } from '@/shared/utils/format.js'
import { sanitizeHtml } from '@/shared/utils/html.js'
import { canManageContent, canRestoreHidden } from '@/shared/utils/moderation.js'
import { errorMessage } from '@/shared/api/errors.js'
import { adminService } from '@/features/admin/api.js'
import UserLink from '@/shared/ui/UserLink.vue'
import FollowButton from '@/features/follows/components/FollowButton.vue'

const { t } = useI18n()
const route = useRoute()
const router = useRouter()
const threadStore = useThreadStore()
const commentStore = useCommentStore()
const authStore = useAuthStore()
const notification = useNotification()

const threadId = computed(() => route.params.id)
const isEditModalOpen = ref(false)
const editingThreadData = ref(null)
const topicStore = useTopicStore()
const topics = computed(() => topicStore.items)
const loadError = ref(null)

const currentThread = computed(() => threadStore.currentThread)

const sanitizedBody = computed(() => sanitizeHtml(currentThread.value?.body || ''))

const loadErrorText = computed(() => {
  if (loadError.value === 'forbidden') return t('threadsUi.detail.forbidden')
  if (loadError.value === 'error') return t('threadsUi.detail.loadFailedRetry')
  return t('threadsUi.detail.notFound')
})

// Author, or staff whose role is at least the author's (a moderator gets no buttons on an admin's post).
const isOwnerOrAdmin = computed(() =>
  canManageContent({
    actor: authStore.currentUser,
    ownerId: currentThread.value?.createdBy?.id,
    ownerRole: currentThread.value?.createdBy?.role,
  })
)

const isHidden = computed(() => currentThread.value?.visibility === 'PRIVATE')

// A hide by staff can only be undone by an equal or higher role (the server enforces it too).
const canToggleVisibility = computed(
  () =>
    !isHidden.value ||
    canRestoreHidden({
      actor: authStore.currentUser,
      ownerId: currentThread.value?.createdBy?.id,
      hiddenByRole: currentThread.value?.hiddenByRole,
    })
)

const isEdited = computed(() => {
  return wasEdited(currentThread.value?.createdAt, currentThread.value?.updatedAt)
})

const loadThread = async (id) => {
  loadError.value = null
  try {
    await topicStore.fetchTopics()
    await threadStore.getThreadDetail(id)
  } catch (error) {
    const status = error.response?.status
    if (status === 403) {
      loadError.value = 'forbidden'
    } else if (status === 404) {
      loadError.value = 'not_found'
    } else {
      loadError.value = 'error'
      notification.error(errorMessage(error, t('threadsUi.errors.loadPost')))
    }
  }
}

const retryLoad = () => {
  if (threadId.value) loadThread(threadId.value)
}

watch(
  threadId,
  (id) => {
    if (id) {
      commentStore.clearComments(id)
      loadThread(id)
    }
  },
  { immediate: true }
)

onBeforeUnmount(() => {
  commentStore.clearComments(threadId.value)
  threadStore.invalidateDetailRequest()
})

const editCurrentThread = () => {
  editingThreadData.value = currentThread.value
  isEditModalOpen.value = true
}

const closeEditModal = () => {
  isEditModalOpen.value = false
  editingThreadData.value = null
}

const handleEditSubmit = async () => {
  closeEditModal()
  await threadStore.getThreadDetail(threadId.value)
}

// Staff may pin a listed public thread; each topic keeps one pin, so pinning replaces the previous one.
const canPin = computed(
  () =>
    authStore.isStaff &&
    currentThread.value?.visibility === 'PUBLIC' &&
    ['ACTIVE', 'LOCKED'].includes(currentThread.value?.status)
)

const togglePin = async () => {
  const pinned = !currentThread.value.pinned
  if (pinned && !window.confirm(t('pin.confirmReplace'))) return
  try {
    await adminService.pinThread(threadId.value, pinned)
    await threadStore.getThreadDetail(threadId.value)
    notification.success(t(pinned ? 'pin.pinned' : 'pin.unpinned'))
  } catch (error) {
    notification.error(errorMessage(error, t('pin.failed')))
  }
}

const toggleVisibility = async () => {
  try {
    await threadStore.toggleThreadVisibility(threadId.value)
  } catch (error) {
    notification.error(errorMessage(error, t('threadsUi.errors.toggleVisibility')))
  }
}

const confirmDeleteThread = () => {
  if (window.confirm(t('threadsUi.card.confirmDelete'))) {
    deleteThread()
  }
}

const deleteThread = async () => {
  try {
    await threadStore.deleteThread(threadId.value)
    router.push('/home')
  } catch (error) {
    notification.error(errorMessage(error, t('threadsUi.errors.deleteThread')))
  }
}

const updateCommentCount = (count) => {
  threadStore.updateCommentCount(threadId.value, count)
}
</script>

<style scoped>
.thread-detail-container {
  max-width: 900px;
  margin: 0 auto;
  padding: 24px;
}

.breadcrumb-link {
  display: inline-block;
  margin-bottom: 24px;
  color: #1976d2;
  text-decoration: none;
  font-size: 14px;
  font-weight: 500;
}

.loading-state,
.error-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 12px;
  padding: 60px 20px;
  text-align: center;
  color: #999;
}

.spinner {
  width: 40px;
  height: 40px;
  border: 4px solid rgba(25, 118, 210, 0.2);
  border-top-color: #1976d2;
  border-radius: 50%;
  animation: spin 0.8s linear infinite;
  margin-bottom: 16px;
}

@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}

.thread-detail {
  background: white;
  border-radius: 8px;
  padding: 32px;
  margin-bottom: 32px;
  border: 1px solid #e0e0e0;
}

.thread-hidden {
  border-style: dashed;
  background: #fafafa;
}

.detail-header {
  margin-bottom: 24px;
  padding-bottom: 24px;
  border-bottom: 1px solid #e0e0e0;
}

.thread-title {
  margin: 0 0 12px 0;
  font-size: 28px;
  font-weight: 700;
}

.detail-meta {
  display: flex;
  gap: 12px;
  flex-wrap: wrap;
}

.meta-badge {
  display: inline-block;
  background: #e3f2fd;
  color: #1976d2;
  padding: 6px 12px;
  border-radius: 16px;
  font-size: 12px;
}

.meta-badge-hidden {
  display: inline-block;
  background: #fff3e0;
  color: #e65100;
  padding: 6px 12px;
  border-radius: 16px;
  font-size: 12px;
}

.thread-info {
  display: flex;
  gap: 24px;
  margin-bottom: 24px;
  font-size: 14px;
  color: #666;
  flex-wrap: wrap;
}

.thread-body {
  margin-bottom: 24px;
  line-height: 1.8;
  color: #333;
  font-size: 16px;
}

.thread-body :deep(p) {
  margin: 0 0 12px 0;
}

.thread-actions {
  display: flex;
  gap: 12px;
  padding-top: 24px;
  border-top: 1px solid #e0e0e0;
  flex-wrap: wrap;
}

.btn {
  padding: 10px 16px;
  border: none;
  border-radius: 4px;
  cursor: pointer;
  font-size: 14px;
  font-weight: 500;
}

.btn-outline {
  background: white;
  border: 1px solid #ccc;
  color: #666;
}

.btn-warning {
  background: #ffa726;
  color: white;
}

.btn-danger {
  background: #ef5350;
  color: white;
}

.btn-primary {
  background: #1976d2;
  color: white;
}

.btn:disabled {
  opacity: 0.6;
  cursor: not-allowed;
}
</style>
