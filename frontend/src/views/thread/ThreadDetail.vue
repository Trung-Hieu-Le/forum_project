<template>
  <MainLayout>
    <div class="thread-detail-container">
      <router-link to="/home" class="breadcrumb-link">← Back to Home</router-link>

      <div v-if="threadStore.loading && !threadStore.currentThread" class="loading-state">
        <div class="spinner"></div>
        <p>Loading post...</p>
      </div>

      <template v-else-if="threadStore.currentThread">
        <article class="thread-detail" :class="{ 'thread-hidden': isHidden }">
          <header class="detail-header">
            <h1 class="thread-title">{{ currentThread.title }}</h1>
            <div class="detail-meta">
              <span class="meta-badge">{{ currentThread.topic?.name }}</span>
              <span v-if="isHidden" class="meta-badge-hidden">Hidden</span>
            </div>
          </header>

          <div class="thread-info">
            <span class="info-item">
              <strong>Author:</strong> {{ currentThread.createdBy?.username }}
            </span>
            <span class="info-item">
              <strong>Created:</strong> {{ formatDate(currentThread.createdAt) }}
            </span>
            <span v-if="isEdited" class="info-item">
              <strong>Updated:</strong> {{ formatDate(currentThread.updatedAt) }}
            </span>
          </div>

          <div class="thread-body rich-content" v-html="sanitizedBody"></div>

          <div class="thread-actions" v-if="isOwnerOrAdmin">
            <button
              class="btn btn-outline"
              @click="toggleVisibility"
              :disabled="threadStore.loading"
            >
              {{ isHidden ? 'Show Post' : 'Hide Post' }}
            </button>
            <button
              class="btn btn-warning"
              @click="editCurrentThread"
              :disabled="threadStore.loading"
            >
              Edit
            </button>
            <button
              class="btn btn-danger"
              @click="confirmDeleteThread"
              :disabled="threadStore.loading"
            >
              Delete
            </button>
          </div>
        </article>

        <CommentList
          :threadId="currentThread.id"
          :commentCount="currentThread.commentCount || 0"
          @comment-count-changed="updateCommentCount"
        />
      </template>

      <div v-else class="error-state">
        <p>{{ errorMessage }}</p>
        <button
          v-if="loadError === 'error'"
          class="btn btn-secondary"
          @click="retryLoad"
        >
          Retry
        </button>
        <router-link to="/home" class="btn btn-primary">Back to Home</router-link>
      </div>

      <ThreadCreateModal
        :isOpen="isEditModalOpen"
        :editingThread="editingThreadData"
        :topics="topics"
        @close="closeEditModal"
        @submit="handleEditSubmit"
      />
    </div>
  </MainLayout>
</template>

<script>
import { ref, computed, watch, onBeforeUnmount } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useThreadStore } from '../../stores/thread'
import { useCommentStore } from '../../stores/comment'
import { topicService } from '../../services/topicService'
import MainLayout from '../../layout/MainLayout.vue'
import CommentList from '../../components/Comment/CommentList.vue'
import ThreadCreateModal from '../../components/Thread/ThreadCreateModal.vue'
import { useAuthStore } from '../../stores/auth'
import { useNotification } from '../../composables/useNotification'
import { formatDate } from '../../utils/string'
import { sanitizeHtml } from '../../utils/html'
import { isSameUser } from '../../utils/user'

export default {
  name: 'ThreadDetail',
  components: {
    MainLayout,
    CommentList,
    ThreadCreateModal
  },
  setup() {
    const route = useRoute()
    const router = useRouter()
    const threadStore = useThreadStore()
    const commentStore = useCommentStore()
    const authStore = useAuthStore()
    const notification = useNotification()

    const threadId = computed(() => route.params.id)
    const isEditModalOpen = ref(false)
    const editingThreadData = ref(null)
    const topics = ref([])
    const loadError = ref(null)

    const currentThread = computed(() => threadStore.currentThread)

    const sanitizedBody = computed(() => sanitizeHtml(currentThread.value?.body || ''))

    const errorMessage = computed(() => {
      if (loadError.value === 'forbidden') return 'You do not have permission to view this post.'
      if (loadError.value === 'error') return 'Failed to load post. Please try again.'
      return 'Post not found.'
    })

    const isOwnerOrAdmin = computed(() => {
      return (
        isSameUser(authStore.currentUser?.id, currentThread.value?.createdBy?.id) ||
        authStore.isAdmin
      )
    })

    const isHidden = computed(() => currentThread.value?.visibility === 'PRIVATE')

    const isEdited = computed(() => {
      return currentThread.value?.updatedAt !== currentThread.value?.createdAt
    })

    const loadThread = async (id) => {
      loadError.value = null
      try {
        const topicsRes = await topicService.fetchTopics()
        topics.value = topicsRes.data.data || []
        await threadStore.getThreadDetail(id)
      } catch (error) {
        const status = error.response?.status
        if (status === 403) {
          loadError.value = 'forbidden'
        } else if (status === 404) {
          loadError.value = 'not_found'
        } else {
          loadError.value = 'error'
          notification.error(error.response?.data?.message || 'Failed to load post')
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

    const toggleVisibility = async () => {
      try {
        await threadStore.toggleThreadVisibility(threadId.value)
      } catch (error) {
        notification.error(error.response?.data?.message || 'Failed to toggle visibility')
      }
    }

    const confirmDeleteThread = () => {
      if (window.confirm('Are you sure you want to delete this post?')) {
        deleteThread()
      }
    }

    const deleteThread = async () => {
      try {
        await threadStore.deleteThread(threadId.value)
        router.push('/home')
      } catch (error) {
        notification.error(error.response?.data?.message || 'Failed to delete thread')
      }
    }

    const updateCommentCount = (count) => {
      threadStore.updateCommentCount(threadId.value, count)
    }

    return {
      threadStore,
      currentThread,
      isOwnerOrAdmin,
      isHidden,
      isEdited,
      isEditModalOpen,
      editingThreadData,
      topics,
      loadError,
      errorMessage,
      retryLoad,
      editCurrentThread,
      closeEditModal,
      handleEditSubmit,
      toggleVisibility,
      confirmDeleteThread,
      updateCommentCount,
      sanitizedBody,
      formatDate
    }
  }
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
