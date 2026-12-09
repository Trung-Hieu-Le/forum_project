<template>
  <article class="thread-card" :class="{ 'thread-hidden': isHidden }">
    <span v-if="thread.pinned" class="pin-icon" :title="t('pin.pinned')">📌</span>
    <header class="thread-header">
      <h2 class="thread-title">
        <router-link :to="`/thread/${thread.id}`">{{ thread.title }}</router-link>
      </h2>
      <span v-if="thread.topic" class="thread-topic">{{ thread.topic.name }}</span>
      <span v-if="isHidden" class="badge-hidden">{{ t('threadsUi.card.hidden') }}</span>
    </header>

    <div class="thread-meta">
      <span class="meta-item">
        <strong>{{ t('threadsUi.card.by') }}</strong> <UserLink :user="thread.createdBy" />
      </span>
      <span class="meta-item">
        <strong>{{ t('threadsUi.card.created') }}</strong> {{ formatDate(thread.createdAt) }}
      </span>
      <span class="meta-item">
        <strong>{{ t('threadsUi.card.comments') }}</strong> {{ thread.commentCount || 0 }}
      </span>
    </div>

    <p class="thread-excerpt">{{ excerpt }}</p>

    <div class="thread-actions">
      <router-link :to="`/thread/${thread.id}`" class="btn btn-secondary btn-sm">
        {{ t('threadsUi.card.readMore') }}
      </router-link>

      <div v-if="isOwnerOrAdmin" class="thread-owner-actions">
        <button
          v-if="canToggleVisibility"
          class="btn btn-outline btn-sm"
          :disabled="isLoading"
          @click="$emit('toggle-visibility', thread.id)"
        >
          {{ isHidden ? t('threadsUi.card.show') : t('threadsUi.card.hide') }}
        </button>
        <button class="btn btn-warning btn-sm" :disabled="isLoading" @click="$emit('edit', thread)">
          {{ t('admin.edit') }}
        </button>
        <button class="btn btn-danger btn-sm" :disabled="isLoading" @click="confirmDelete">
          {{ t('admin.delete') }}
        </button>
      </div>
    </div>
  </article>
</template>

<script setup>
import { computed } from 'vue'
import { useI18n } from 'vue-i18n'
import { useAuthStore } from '@/features/auth/store.js'
import { canManageContent, canRestoreHidden } from '@/shared/utils/moderation.js'
import { stripHtml } from '@/shared/utils/html.js'
import { truncateText } from '@/shared/utils/string.js'
import UserLink from '@/shared/ui/UserLink.vue'
import { formatDateTime as formatDate } from '@/shared/utils/format.js'

const props = defineProps({
  thread: {
    type: Object,
    required: true,
  },
  isLoading: {
    type: Boolean,
    default: false,
  },
})
const emit = defineEmits(['edit', 'delete', 'toggle-visibility'])

const { t } = useI18n()
const authStore = useAuthStore()

// Author, or staff whose role is at least the author's (a moderator gets no buttons on an admin's post).
const isOwnerOrAdmin = computed(() =>
  canManageContent({
    actor: authStore.currentUser,
    ownerId: props.thread.createdBy?.id,
    ownerRole: props.thread.createdBy?.role,
  })
)

const isHidden = computed(() => props.thread.visibility === 'PRIVATE')

// A hide by staff can only be undone by an equal or higher role (the server enforces it too).
const canToggleVisibility = computed(
  () =>
    !isHidden.value ||
    canRestoreHidden({
      actor: authStore.currentUser,
      ownerId: props.thread.createdBy?.id,
      hiddenByRole: props.thread.hiddenByRole,
    })
)

const excerpt = computed(() => {
  const plain = stripHtml(props.thread.body || '')
  return truncateText(plain, 200)
})

const confirmDelete = () => {
  if (window.confirm(t('threadsUi.card.confirmDelete'))) {
    emit('delete', props.thread.id)
  }
}
</script>

<style scoped>
.pin-icon {
  position: absolute;
  top: 8px;
  right: 12px;
  font-size: 18px;
}

.thread-card {
  position: relative;
  background: white;
  border: 1px solid #e0e0e0;
  border-radius: 8px;
  padding: 20px;
  transition: box-shadow 0.2s ease;
}

.thread-card:hover {
  box-shadow: 0 4px 12px rgba(0, 0, 0, 0.1);
}

.thread-hidden {
  opacity: 0.75;
  border-style: dashed;
  background: #fafafa;
}

.thread-header {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 12px;
  flex-wrap: wrap;
}

.thread-title {
  margin: 0;
  font-size: 18px;
  font-weight: 600;
  flex: 1;
}

.thread-title a {
  color: #1976d2;
  text-decoration: none;
}

.thread-title a:hover {
  text-decoration: underline;
}

.thread-topic {
  display: inline-block;
  background: #e3f2fd;
  color: #1976d2;
  padding: 4px 8px;
  border-radius: 4px;
  font-size: 12px;
  font-weight: 500;
}

.badge-hidden {
  display: inline-block;
  background: #fff3e0;
  color: #e65100;
  padding: 4px 8px;
  border-radius: 4px;
  font-size: 12px;
  font-weight: 500;
}

.thread-meta {
  display: flex;
  gap: 16px;
  margin-bottom: 12px;
  font-size: 14px;
  color: #666;
  flex-wrap: wrap;
}

.thread-excerpt {
  margin: 12px 0;
  color: #555;
  line-height: 1.5;
}

.thread-actions {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
}

.thread-owner-actions {
  display: flex;
  gap: 8px;
  margin-left: auto;
}

.btn {
  padding: 6px 12px;
  border: none;
  border-radius: 4px;
  cursor: pointer;
  font-size: 14px;
}

.btn-secondary {
  background: #f5f5f5;
  color: #333;
}

.btn-outline {
  background: white;
  color: #666;
  border: 1px solid #ccc;
}

.btn-warning {
  background: #ffa726;
  color: white;
}

.btn-danger {
  background: #ef5350;
  color: white;
}

.btn-sm {
  padding: 4px 8px;
  font-size: 12px;
}

.btn:disabled {
  opacity: 0.6;
  cursor: not-allowed;
}

@media (max-width: 640px) {
  .thread-owner-actions {
    width: 100%;
    margin-left: 0;
  }
}
</style>
