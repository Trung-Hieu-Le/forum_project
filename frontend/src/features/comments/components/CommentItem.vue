<template>
  <div class="comment-item" :class="{ 'comment-hidden': isHidden }">
    <div class="comment-avatar">
      <img
        v-if="comment.createdBy?.avatar"
        :src="comment.createdBy.avatar"
        alt=""
        class="avatar avatar-image"
      />
      <div
        v-else
        class="avatar"
        :style="{ backgroundColor: getColorFromUserId(comment.createdBy?.id) }"
      >
        {{ comment.createdBy?.username?.charAt(0).toUpperCase() || '?' }}
      </div>
    </div>

    <div class="comment-body">
      <header class="comment-header">
        <strong class="comment-author"><UserLink :user="comment.createdBy" /></strong>
        <span class="comment-date">{{ formatDate(comment.createdAt) }}</span>
        <span v-if="isEdited" class="comment-edited">{{ t('commentsUi.item.edited') }}</span>
        <span v-if="isHidden" class="badge-hidden">{{ t('commentsUi.item.hidden') }}</span>
      </header>

      <!-- eslint-disable-next-line vue/no-v-html -- passed through sanitizeHtml (DOMPurify) -->
      <div v-if="!isEditingLocal" class="comment-content rich-content" v-html="sanitizedBody"></div>

      <div v-else class="comment-edit-form">
        <RichTextEditor v-model="editedBody" :disabled="isUpdating" />
        <div class="edit-actions">
          <button
            class="btn btn-sm btn-primary"
            :disabled="isUpdating || isHtmlEmpty(editedBody)"
            @click="handleUpdateComment"
          >
            {{ isUpdating ? t('commentsUi.item.updating') : t('admin.update') }}
          </button>
          <button class="btn btn-sm btn-secondary" :disabled="isUpdating" @click="cancelEdit">
            {{ t('common.cancel') }}
          </button>
        </div>
      </div>

      <div class="comment-actions">
        <button
          v-if="canToggleVisibility"
          class="btn-text btn-sm"
          :disabled="isUpdating"
          @click="$emit('toggle-visibility', comment.id)"
        >
          {{ isHidden ? t('admin.show') : t('commentsUi.item.hide') }}
        </button>
        <button
          v-if="isOwnerOrAdmin"
          class="btn-text btn-sm"
          :disabled="isUpdating"
          @click="startEdit"
        >
          {{ t('admin.edit') }}
        </button>
        <button
          v-if="isOwnerOrAdmin"
          class="btn-text btn-danger btn-sm"
          :disabled="isUpdating"
          @click="confirmDelete"
        >
          {{ t('admin.delete') }}
        </button>
        <button class="btn-text btn-sm" @click="toggleReply">
          {{ showReplyForm ? t('common.cancel') : t('commentsUi.item.reply') }}
        </button>
      </div>

      <div v-if="error" class="comment-error">{{ error }}</div>
    </div>

    <div v-if="showReplyForm" class="comment-reply-form">
      <RichTextEditor
        v-model="replyBody"
        :placeholder="t('commentsUi.item.replyPlaceholder')"
        :disabled="isReplying"
      />
      <div class="edit-actions">
        <button
          class="btn btn-sm btn-primary"
          :disabled="isReplying || isHtmlEmpty(replyBody)"
          @click="handleReply"
        >
          {{ isReplying ? t('commentsUi.item.replying') : t('commentsUi.item.reply') }}
        </button>
        <button class="btn btn-sm btn-secondary" :disabled="isReplying" @click="toggleReply">
          {{ t('common.cancel') }}
        </button>
      </div>
    </div>

    <div v-if="comment.replies && comment.replies.length > 0" class="comment-replies">
      <CommentItem
        v-for="reply in comment.replies"
        :key="reply.id"
        :comment="reply"
        :thread-id="threadId"
        :is-nested="true"
        :root-comment-id="rootCommentId || comment.id"
        @reply="$emit('reply', $event)"
        @update="$emit('update')"
        @delete="$emit('delete', $event)"
        @toggle-visibility="$emit('toggle-visibility', $event)"
      />
    </div>
  </div>
</template>

<script setup>
import { ref, computed } from 'vue'
import { useI18n } from 'vue-i18n'
import { useAuthStore } from '@/features/auth/store.js'
import { useCommentStore } from '@/features/comments/store.js'
import { formatDateTime as formatDate, wasEdited } from '@/shared/utils/format.js'
import { sanitizeHtml, isHtmlEmpty } from '@/shared/utils/html.js'
import { canManageContent, canRestoreHidden } from '@/shared/utils/moderation.js'
import RichTextEditor from '@/shared/ui/RichTextEditor.vue'
import { errorMessage } from '@/shared/api/errors.js'
import UserLink from '@/shared/ui/UserLink.vue'

const props = defineProps({
  comment: {
    type: Object,
    required: true,
  },
  threadId: {
    type: [String, Number],
    required: true,
  },
  isNested: {
    type: Boolean,
    default: false,
  },
  /** Top-level comment id — replies to nested comments attach here (1-level nesting). */
  rootCommentId: {
    type: [String, Number],
    default: null,
  },
})
const emit = defineEmits(['update', 'reply', 'delete', 'toggle-visibility'])

const { t } = useI18n()
const authStore = useAuthStore()
const commentStore = useCommentStore()

const isEditingLocal = ref(false)
const isUpdating = ref(false)
const isReplying = ref(false)
const showReplyForm = ref(false)
const editedBody = ref(props.comment.body)
const replyBody = ref('')
const error = ref(null)

const sanitizedBody = computed(() => sanitizeHtml(props.comment.body))

// Author, or staff whose role is at least the author's (a moderator gets no buttons on an admin's comment).
const isOwnerOrAdmin = computed(() =>
  canManageContent({
    actor: authStore.currentUser,
    ownerId: props.comment.createdBy?.id,
    ownerRole: props.comment.createdBy?.role,
  })
)

const isHidden = computed(() => props.comment.visible === false)

// A hide by staff can only be undone by an equal or higher role (the server enforces it too).
const canToggleVisibility = computed(() => {
  if (!isOwnerOrAdmin.value) return false
  return (
    !isHidden.value ||
    canRestoreHidden({
      actor: authStore.currentUser,
      ownerId: props.comment.createdBy?.id,
      hiddenByRole: props.comment.hiddenByRole,
    })
  )
})

const isEdited = computed(() => wasEdited(props.comment.createdAt, props.comment.updatedAt))

const getColorFromUserId = (userId) => {
  const colors = ['#FF6B6B', '#4ECDC4', '#45B7D1', '#FFA07A', '#98D8C8', '#F7DC6F']
  const hash = userId ? userId.toString().charCodeAt(0) : 0
  return colors[hash % colors.length]
}

const startEdit = () => {
  editedBody.value = props.comment.body
  isEditingLocal.value = true
}

const cancelEdit = () => {
  isEditingLocal.value = false
  editedBody.value = props.comment.body
  error.value = null
}

const handleUpdateComment = async () => {
  if (isHtmlEmpty(editedBody.value)) return

  isUpdating.value = true
  error.value = null

  try {
    await commentStore.updateComment(
      props.comment.id,
      { body: editedBody.value.trim() },
      props.threadId
    )
    isEditingLocal.value = false
    emit('update', props.comment.id)
  } catch (err) {
    error.value = errorMessage(err, t('commentsUi.errors.update'))
  } finally {
    isUpdating.value = false
  }
}

const confirmDelete = () => {
  if (window.confirm(t('commentsUi.item.confirmDelete'))) {
    emit('delete', props.comment.id)
  }
}

const toggleReply = () => {
  showReplyForm.value = !showReplyForm.value
  if (!showReplyForm.value) {
    replyBody.value = ''
  }
}

const handleReply = async () => {
  if (isHtmlEmpty(replyBody.value)) return

  isReplying.value = true
  error.value = null

  try {
    // Flatten nesting: reply to a child attaches under the root parent comment
    const parentCommentId = props.isNested ? props.rootCommentId : props.comment.id

    await commentStore.createComment(props.threadId, {
      body: replyBody.value.trim(),
      parentCommentId,
    })
    replyBody.value = ''
    showReplyForm.value = false
    emit('reply', props.comment.id)
  } catch (err) {
    error.value = errorMessage(err, t('commentsUi.errors.reply'))
  } finally {
    isReplying.value = false
  }
}
</script>

<style scoped>
.comment-item {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  margin-bottom: 16px;
  padding: 12px;
  background: #f9f9f9;
  border-radius: 6px;
}

.comment-hidden {
  opacity: 0.7;
  border: 1px dashed #e0e0e0;
}

.comment-avatar {
  flex-shrink: 0;
}

.avatar {
  width: 40px;
  height: 40px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  color: white;
  font-weight: 600;
  font-size: 14px;
}

.avatar-image {
  object-fit: cover;
  display: block;
}

.comment-body {
  flex: 1;
  min-width: 0;
}

.comment-header {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 8px;
  flex-wrap: wrap;
}

.comment-author {
  color: #333;
  font-size: 14px;
}

.comment-date {
  font-size: 12px;
  color: #999;
}

.comment-edited {
  font-size: 12px;
  color: #999;
  font-style: italic;
}

.badge-hidden {
  font-size: 11px;
  background: #fff3e0;
  color: #e65100;
  padding: 2px 6px;
  border-radius: 4px;
}

.comment-content {
  margin-bottom: 8px;
  font-size: 14px;
  line-height: 1.5;
  color: #555;
}

.comment-actions {
  display: flex;
  gap: 12px;
  margin-top: 8px;
  font-size: 12px;
  flex-wrap: wrap;
}

.btn-text {
  background: none;
  border: none;
  color: #1976d2;
  cursor: pointer;
  padding: 0;
  font-size: 12px;
  font-weight: 500;
}

.btn-text.btn-danger {
  color: #d32f2f;
}

.comment-edit-form,
.comment-reply-form {
  width: 100%;
  margin-top: 12px;
  padding-top: 12px;
  border-top: 1px solid #e0e0e0;
}

.edit-actions {
  display: flex;
  gap: 8px;
  margin-top: 8px;
}

.btn {
  padding: 6px 12px;
  border: none;
  border-radius: 4px;
  cursor: pointer;
  font-size: 12px;
}

.btn-primary {
  background: #1976d2;
  color: white;
}

.btn-secondary {
  background: #f0f0f0;
  color: #333;
}

.comment-error {
  color: #d32f2f;
  font-size: 12px;
  margin-top: 8px;
  padding: 8px;
  background: #ffebee;
  border-radius: 4px;
}

.comment-replies {
  width: 100%;
  margin-top: 12px;
  margin-left: 20px;
  border-left: 2px solid #e0e0e0;
  padding-left: 12px;
}
</style>
