<template>
  <section class="comments-section">
    <header class="comments-header">
      <h3>{{ t('commentsUi.list.title', { count: totalComments }) }}</h3>
      <button
        class="btn btn-primary btn-sm"
        :disabled="commentStore.mutating"
        @click="showCommentForm = !showCommentForm"
      >
        {{ showCommentForm ? t('common.cancel') : t('commentsUi.list.addComment') }}
      </button>
    </header>

    <div v-if="showCommentForm" class="comment-form-wrapper">
      <div class="form-group">
        <label>{{ t('commentsUi.list.yourComment') }}</label>
        <RichTextEditor
          v-model="newCommentBody"
          :placeholder="t('commentsUi.list.placeholder')"
          :disabled="isCreating"
        />
      </div>

      <div class="form-actions">
        <button
          class="btn btn-primary"
          :disabled="isCreating || !hasCommentBody"
          @click="handleCreateComment"
        >
          {{ isCreating ? t('commentsUi.list.posting') : t('commentsUi.list.postComment') }}
        </button>
        <button class="btn btn-secondary" :disabled="isCreating" @click="showCommentForm = false">
          {{ t('common.cancel') }}
        </button>
      </div>

      <div v-if="createError" class="form-error">{{ createError }}</div>
    </div>

    <div class="comments-list">
      <div v-if="commentStore.loadingList && comments.length === 0" class="loading-state">
        {{ t('commentsUi.list.loading') }}
      </div>

      <div v-else-if="loadError && comments.length === 0" class="empty-state">
        <p>{{ loadError }}</p>
        <button class="btn btn-secondary btn-sm" @click="loadComments">
          {{ t('commentsUi.list.retry') }}
        </button>
      </div>

      <div v-else-if="comments.length === 0" class="empty-state">
        <p>{{ t('commentsUi.list.empty') }}</p>
      </div>

      <CommentItem
        v-for="comment in comments"
        v-else
        :key="comment.id"
        :comment="comment"
        :thread-id="threadId"
        @reply="handleCommentReply"
        @update="handleCommentUpdate"
        @delete="handleCommentDelete"
        @toggle-visibility="handleToggleVisibility"
      />
    </div>

    <div ref="sentinel" class="scroll-sentinel">
      <div v-if="commentStore.loadingList && comments.length > 0" class="loading-more">
        <div class="spinner-sm"></div>
        <span>{{ t('commentsUi.list.loadingMore') }}</span>
      </div>
      <p v-else-if="!hasMore && comments.length > 0" class="end-message">
        {{ t('commentsUi.list.noMore') }}
      </p>
    </div>
  </section>
</template>

<script setup>
import { ref, computed, onMounted, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { useCommentStore } from '@/features/comments/store.js'
import { useInfiniteScroll } from '@/shared/composables/useInfiniteScroll.js'
import { useNotification } from '@/shared/composables/useNotification.js'
import { PER_PAGE } from '@/shared/constants/pagination.js'
import { limits, inRange } from '@/shared/api/limits.js'
import { isHtmlEmpty } from '@/shared/utils/html.js'
import RichTextEditor from '@/shared/ui/RichTextEditor.vue'
import CommentItem from '@/features/comments/components/CommentItem.vue'
import { errorMessage } from '@/shared/api/errors.js'

const props = defineProps({
  threadId: {
    type: [String, Number],
    required: true,
  },
  commentCount: {
    type: Number,
    default: 0,
  },
})
const emit = defineEmits(['comment-count-changed'])

const { t } = useI18n()
const commentStore = useCommentStore()
const notification = useNotification()

const showCommentForm = ref(false)
const newCommentBody = ref('')
const isCreating = ref(false)
const createError = ref(null)
const loadError = ref(null)
const totalComments = ref(props.commentCount)

const comments = computed(() => commentStore.getCommentsByThreadId(props.threadId))
const hasMore = computed(() => commentStore.hasMoreComments(props.threadId))
const isLoading = computed(() => commentStore.loadingList)

const hasCommentBody = computed(() => !isHtmlEmpty(newCommentBody.value))

const { sentinel } = useInfiniteScroll(
  () => commentStore.loadMoreComments(props.threadId),
  hasMore,
  isLoading
)

const loadComments = async () => {
  loadError.value = null
  try {
    await commentStore.fetchComments(props.threadId, 0, PER_PAGE)
  } catch (error) {
    loadError.value = errorMessage(error, t('commentsUi.errors.load'))
  }
}

onMounted(loadComments)

watch(
  () => props.threadId,
  () => {
    loadComments()
  }
)

watch(
  () => props.commentCount,
  (val) => {
    totalComments.value = val
  }
)

const handleCreateComment = async () => {
  if (isHtmlEmpty(newCommentBody.value)) return
  if (!inRange(newCommentBody.value.trim(), limits.commentBody)) {
    createError.value = t('validation.length', limits.commentBody)
    return
  }

  isCreating.value = true
  createError.value = null

  try {
    await commentStore.createComment(props.threadId, {
      body: newCommentBody.value.trim(),
    })
    newCommentBody.value = ''
    showCommentForm.value = false
    totalComments.value += 1
    emit('comment-count-changed', totalComments.value)
  } catch (error) {
    createError.value = errorMessage(error, t('commentsUi.errors.post'))
  } finally {
    isCreating.value = false
  }
}

const handleCommentReply = () => {
  totalComments.value += 1
  emit('comment-count-changed', totalComments.value)
}

const handleCommentUpdate = () => {
  // Store already updates the comment tree optimistically after edit.
}

const handleCommentDelete = async (commentId) => {
  try {
    const removedCount = await commentStore.deleteComment(props.threadId, commentId)
    totalComments.value = Math.max(0, totalComments.value - removedCount)
    emit('comment-count-changed', totalComments.value)
  } catch (error) {
    notification.error(errorMessage(error, t('commentsUi.errors.delete')))
  }
}

const handleToggleVisibility = async (commentId) => {
  try {
    await commentStore.toggleCommentVisibility(props.threadId, commentId)
  } catch (error) {
    notification.error(errorMessage(error, t('commentsUi.errors.toggleVisibility')))
  }
}
</script>

<style scoped>
.comments-section {
  margin-top: 32px;
  padding-top: 32px;
  border-top: 2px solid #e0e0e0;
}

.comments-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 20px;
}

.comments-header h3 {
  margin: 0;
  font-size: 18px;
  font-weight: 600;
}

.comment-form-wrapper {
  background: #f9f9f9;
  padding: 16px;
  border-radius: 6px;
  margin-bottom: 20px;
}

.form-group {
  margin-bottom: 12px;
}

.form-group label {
  display: block;
  margin-bottom: 6px;
  font-weight: 500;
  font-size: 14px;
}

.form-actions {
  display: flex;
  gap: 8px;
  margin-top: 12px;
}

.btn {
  padding: 10px 16px;
  border: none;
  border-radius: 4px;
  cursor: pointer;
  font-size: 14px;
  font-weight: 500;
}

.btn-primary {
  background: #1976d2;
  color: white;
}

.btn-secondary {
  background: #f0f0f0;
  color: #333;
}

.btn-sm {
  padding: 6px 12px;
  font-size: 13px;
}

.btn:disabled {
  opacity: 0.6;
  cursor: not-allowed;
}

.form-error {
  color: #d32f2f;
  font-size: 13px;
  margin-top: 12px;
  padding: 10px;
  background: #ffebee;
  border-radius: 4px;
}

.loading-state,
.empty-state {
  padding: 24px;
  text-align: center;
  color: #999;
}

.scroll-sentinel {
  min-height: 40px;
  display: flex;
  justify-content: center;
  padding: 12px 0;
}

.loading-more,
.end-message {
  color: #999;
  font-size: 14px;
}

.loading-more {
  display: flex;
  align-items: center;
  gap: 8px;
}

.spinner-sm {
  width: 24px;
  height: 24px;
  border: 3px solid rgba(25, 118, 210, 0.2);
  border-top-color: #1976d2;
  border-radius: 50%;
  animation: spin 0.8s linear infinite;
}

@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}
</style>
