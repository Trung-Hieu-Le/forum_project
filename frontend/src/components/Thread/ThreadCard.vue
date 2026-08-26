<template>
  <article class="thread-card" :class="{ 'thread-hidden': isHidden }">
    <header class="thread-header">
      <h2 class="thread-title">
        <router-link :to="`/thread/${thread.id}`">{{ thread.title }}</router-link>
      </h2>
      <span class="thread-topic" v-if="thread.topic">{{ thread.topic.name }}</span>
      <span v-if="isHidden" class="badge-hidden">Hidden</span>
    </header>

    <div class="thread-meta">
      <span class="meta-item">
        <strong>By:</strong> {{ thread.createdBy?.username }}
      </span>
      <span class="meta-item">
        <strong>Created:</strong> {{ formatDate(thread.createdAt) }}
      </span>
      <span class="meta-item">
        <strong>Comments:</strong> {{ thread.commentCount || 0 }}
      </span>
    </div>

    <p class="thread-excerpt">{{ excerpt }}</p>

    <div class="thread-actions">
      <router-link :to="`/thread/${thread.id}`" class="btn btn-secondary btn-sm">
        Read More
      </router-link>

      <div class="thread-owner-actions" v-if="isOwnerOrAdmin">
        <button
          class="btn btn-outline btn-sm"
          @click="$emit('toggle-visibility', thread.id)"
          :disabled="isLoading"
        >
          {{ isHidden ? 'Show' : 'Hide' }}
        </button>
        <button
          class="btn btn-warning btn-sm"
          @click="$emit('edit', thread)"
          :disabled="isLoading"
        >
          Edit
        </button>
        <button
          class="btn btn-danger btn-sm"
          @click="confirmDelete"
          :disabled="isLoading"
        >
          Delete
        </button>
      </div>
    </div>
  </article>
</template>

<script>
import { computed } from 'vue'
import { useAuthStore } from '../../stores/auth'
import { isSameUser } from '../../utils/user'
import { formatDate, stripHtml, truncateText } from '../../utils/string'

export default {
  name: 'ThreadCard',
  props: {
    thread: {
      type: Object,
      required: true
    },
    isLoading: {
      type: Boolean,
      default: false
    }
  },
  emits: ['edit', 'delete', 'toggle-visibility'],
  setup(props, { emit }) {
    const authStore = useAuthStore()

    const isOwnerOrAdmin = computed(() => {
      return (
        isSameUser(authStore.currentUser?.id, props.thread.createdBy?.id) ||
        authStore.isAdmin
      )
    })

    const isHidden = computed(() => props.thread.visibility === 'PRIVATE')

    const excerpt = computed(() => {
      const plain = stripHtml(props.thread.body || '')
      return truncateText(plain, 200)
    })

    const confirmDelete = () => {
      if (window.confirm('Are you sure you want to delete this post?')) {
        emit('delete', props.thread.id)
      }
    }

    return {
      isOwnerOrAdmin,
      isHidden,
      excerpt,
      confirmDelete,
      formatDate
    }
  }
}
</script>

<style scoped>
.thread-card {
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
