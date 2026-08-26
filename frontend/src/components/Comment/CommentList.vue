<template>
  <section class="comments-section">
    <header class="comments-header">
      <h3>Comments ({{ totalComments }})</h3>
      <button
        class="btn btn-primary btn-sm"
        @click="showCommentForm = !showCommentForm"
        :disabled="commentStore.mutating"
      >
        {{ showCommentForm ? 'Cancel' : 'Add Comment' }}
      </button>
    </header>

    <div v-if="showCommentForm" class="comment-form-wrapper">
      <div class="form-group">
        <label>Your Comment *</label>
        <TipTapEditor
          v-model="newCommentBody"
          placeholder="Share your thoughts..."
          :disabled="isCreating"
        />
      </div>

      <div class="form-actions">
        <button
          class="btn btn-primary"
          @click="handleCreateComment"
          :disabled="isCreating || !hasCommentBody"
        >
          {{ isCreating ? 'Posting...' : 'Post Comment' }}
        </button>
        <button
          class="btn btn-secondary"
          @click="showCommentForm = false"
          :disabled="isCreating"
        >
          Cancel
        </button>
      </div>

      <div v-if="createError" class="form-error">{{ createError }}</div>
    </div>

    <div class="comments-list">
      <div v-if="commentStore.loadingList && comments.length === 0" class="loading-state">
        Loading comments...
      </div>

      <div v-else-if="loadError && comments.length === 0" class="empty-state">
        <p>{{ loadError }}</p>
        <button class="btn btn-secondary btn-sm" @click="loadComments">Retry</button>
      </div>

      <div v-else-if="comments.length === 0" class="empty-state">
        <p>No comments yet. Be the first to comment!</p>
      </div>

      <CommentItem
        v-else
        v-for="comment in comments"
        :key="comment.id"
        :comment="comment"
        :threadId="threadId"
        @reply="handleCommentReply"
        @update="handleCommentUpdate"
        @delete="handleCommentDelete"
        @toggle-visibility="handleToggleVisibility"
      />
    </div>

    <div ref="sentinel" class="scroll-sentinel">
      <div v-if="commentStore.loadingList && comments.length > 0" class="loading-more">
        Loading more comments...
      </div>
      <p v-else-if="!hasMore && comments.length > 0" class="end-message">
        No more comments
      </p>
    </div>
  </section>
</template>

<script>
import { ref, computed, onMounted, watch } from 'vue'
import { useCommentStore } from '../../stores/comment'
import { useInfiniteScroll } from '../../composables/useInfiniteScroll'
import { useNotification } from '../../composables/useNotification'
import { PER_PAGE } from '../../constants/pagination'
import { isHtmlEmpty } from '../../utils/html'
import TipTapEditor from '../Editor/TipTapEditor.vue'
import CommentItem from './CommentItem.vue'

export default {
  name: 'CommentList',
  components: { CommentItem, TipTapEditor },
  props: {
    threadId: {
      type: [String, Number],
      required: true
    },
    commentCount: {
      type: Number,
      default: 0
    }
  },
  emits: ['comment-count-changed'],
  setup(props, { emit }) {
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
        loadError.value = error.response?.data?.message || 'Failed to load comments'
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

      isCreating.value = true
      createError.value = null

      try {
        await commentStore.createComment(props.threadId, {
          body: newCommentBody.value.trim()
        })
        newCommentBody.value = ''
        showCommentForm.value = false
        totalComments.value += 1
        emit('comment-count-changed', totalComments.value)
      } catch (error) {
        createError.value = error.response?.data?.message || 'Failed to post comment'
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
        notification.error(error.response?.data?.message || 'Failed to delete comment')
      }
    }

    const handleToggleVisibility = async (commentId) => {
      try {
        await commentStore.toggleCommentVisibility(props.threadId, commentId)
      } catch (error) {
        notification.error(error.response?.data?.message || 'Failed to toggle visibility')
      }
    }

    return {
      commentStore,
      comments,
      showCommentForm,
      newCommentBody,
      isCreating,
      createError,
      totalComments,
      hasMore,
      sentinel,
      loadError,
      loadComments,
      hasCommentBody,
      handleCreateComment,
      handleCommentReply,
      handleCommentUpdate,
      handleCommentDelete,
      handleToggleVisibility
    }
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
</style>
