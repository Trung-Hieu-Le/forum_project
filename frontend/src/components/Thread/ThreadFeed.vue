<template>
  <div class="thread-feed">
    <header class="page-header">
      <h1>{{ title }}</h1>
      <button
        class="btn btn-primary btn-lg"
        @click="openCreateModal"
        :disabled="threadStore.loading"
      >
        + {{ createLabel }}
      </button>
    </header>

    <div class="thread-controls">
      <div class="search-box">
        <input
          v-model="searchQuery"
          type="text"
          :placeholder="searchPlaceholder"
          class="search-input"
          @keyup.enter="handleSearch"
          :disabled="threadStore.loading"
        />
        <button
          class="btn btn-secondary btn-sm"
          @click="handleSearch"
          :disabled="threadStore.loading"
        >
          Search
        </button>
        <button
          v-if="searchQuery"
          class="btn btn-secondary btn-sm"
          @click="clearSearch"
          :disabled="threadStore.loading"
        >
          Clear
        </button>
      </div>

      <div class="sort-box">
        <label>Sort by:</label>
        <select
          v-model="sortBy"
          class="sort-select"
          @change="handleSort"
          :disabled="threadStore.loading"
        >
          <option value="createdAt">Newest</option>
          <option value="updatedAt">Recently Updated</option>
          <option value="title">Title (A-Z)</option>
        </select>
      </div>
    </div>

    <div v-if="threadStore.loading && threads.length === 0" class="loading-state">
      <div class="spinner"></div>
      <p>Loading posts...</p>
    </div>

    <div v-else-if="threads.length === 0" class="empty-state">
      <p>No posts found. Be the first to create one!</p>
      <button class="btn btn-primary" @click="openCreateModal">Create Post</button>
    </div>

    <div v-else class="threads-grid">
      <ThreadCard
        v-for="thread in threads"
        :key="thread.id"
        :thread="thread"
        :isLoading="threadStore.loading"
        @edit="editThread"
        @delete="deleteThread"
        @toggle-visibility="toggleVisibility"
      />
    </div>

    <div ref="sentinel" class="scroll-sentinel">
      <div v-if="threadStore.loading && threads.length > 0" class="loading-more">
        <div class="spinner spinner-sm"></div>
        <span>Loading more...</span>
      </div>
      <p v-else-if="!threadStore.hasNextPage && threads.length > 0" class="end-message">
        No more posts
      </p>
    </div>

    <div v-if="threadStore.error" class="error-message">
      {{ threadStore.error }}
      <button class="btn-close" @click="clearError">×</button>
    </div>

    <ThreadCreateModal
      :isOpen="isCreateModalOpen"
      :editingThread="editingThread"
      :topics="topics"
      @close="closeCreateModal"
      @submit="handleThreadSubmit"
    />
  </div>
</template>

<script>
import { ref, computed, onMounted } from 'vue'
import { useThreadStore } from '../../stores/thread'
import { topicService } from '../../services/topicService'
import { useInfiniteScroll } from '../../composables/useInfiniteScroll'
import { PER_PAGE } from '../../constants/pagination'
import ThreadCard from './ThreadCard.vue'
import ThreadCreateModal from './ThreadCreateModal.vue'

export default {
  name: 'ThreadFeed',
  components: {
    ThreadCard,
    ThreadCreateModal
  },
  props: {
    title: {
      type: String,
      default: 'Forum Posts'
    },
    createLabel: {
      type: String,
      default: 'Create Post'
    },
    searchPlaceholder: {
      type: String,
      default: 'Search posts...'
    }
  },
  setup() {
    const threadStore = useThreadStore()

    const searchQuery = ref('')
    const sortBy = ref('createdAt')
    const isCreateModalOpen = ref(false)
    const editingThread = ref(null)
    const topics = ref([])

    const threads = computed(() => threadStore.threads)
    const canLoadMore = computed(() => threadStore.hasNextPage)
    const isLoading = computed(() => threadStore.loading)

    const { sentinel } = useInfiniteScroll(
      () => threadStore.loadMoreThreads(),
      canLoadMore,
      isLoading
    )

    onMounted(async () => {
      try {
        const topicsRes = await topicService.fetchTopics()
        topics.value = topicsRes.data.data || []
      } catch {
        topics.value = []
      }
      await threadStore.fetchThreads(0, PER_PAGE)
    })

    const openCreateModal = () => {
      editingThread.value = null
      isCreateModalOpen.value = true
    }

    const closeCreateModal = () => {
      isCreateModalOpen.value = false
      editingThread.value = null
    }

    const handleThreadSubmit = () => {
      closeCreateModal()
    }

    const editThread = (thread) => {
      editingThread.value = thread
      isCreateModalOpen.value = true
    }

    const deleteThread = async (threadId) => {
      try {
        await threadStore.deleteThread(threadId)
      } catch (error) {
        console.error('Failed to delete thread:', error)
      }
    }

    const toggleVisibility = async (threadId) => {
      try {
        await threadStore.toggleThreadVisibility(threadId)
      } catch (error) {
        console.error('Failed to toggle visibility:', error)
      }
    }

    const handleSearch = async () => {
      if (!searchQuery.value.trim()) {
        await clearSearch()
        return
      }
      try {
        await threadStore.searchThreads(searchQuery.value.trim(), 0, PER_PAGE)
      } catch (error) {
        console.error('Search failed:', error)
      }
    }

    const clearSearch = async () => {
      searchQuery.value = ''
      await threadStore.fetchThreads(0, PER_PAGE)
    }

    const handleSort = () => {
      threadStore.setSortBy(sortBy.value)
      if (searchQuery.value.trim()) {
        threadStore.searchThreads(searchQuery.value.trim(), 0, PER_PAGE)
      } else {
        threadStore.fetchThreads(0, PER_PAGE)
      }
    }

    const clearError = () => {
      threadStore.error = null
    }

    return {
      threadStore,
      threads,
      searchQuery,
      sortBy,
      isCreateModalOpen,
      editingThread,
      topics,
      sentinel,
      openCreateModal,
      closeCreateModal,
      handleThreadSubmit,
      editThread,
      deleteThread,
      toggleVisibility,
      handleSearch,
      clearSearch,
      handleSort,
      clearError
    }
  }
}
</script>

<style scoped>
.thread-feed {
  max-width: 1000px;
  margin: 0 auto;
}

.page-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 24px;
  gap: 16px;
}

.page-header h1 {
  margin: 0;
  font-size: 32px;
  font-weight: 700;
}

.btn-lg {
  padding: 12px 24px;
  font-size: 16px;
}

.thread-controls {
  display: grid;
  grid-template-columns: 1fr auto;
  gap: 16px;
  margin-bottom: 24px;
  background: white;
  padding: 16px;
  border-radius: 8px;
  border: 1px solid #e0e0e0;
}

.search-box {
  display: flex;
  gap: 8px;
}

.search-input {
  flex: 1;
  padding: 10px;
  border: 1px solid #ddd;
  border-radius: 4px;
  font-size: 14px;
}

.search-input:focus {
  outline: none;
  border-color: #1976d2;
  box-shadow: 0 0 0 3px rgba(25, 118, 210, 0.1);
}

.sort-box {
  display: flex;
  align-items: center;
  gap: 8px;
}

.sort-select {
  padding: 8px;
  border: 1px solid #ddd;
  border-radius: 4px;
  font-size: 14px;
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
  padding: 8px 12px;
  font-size: 13px;
}

.btn:disabled {
  opacity: 0.6;
  cursor: not-allowed;
}

.loading-state,
.empty-state {
  display: flex;
  flex-direction: column;
  align-items: center;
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

.spinner-sm {
  width: 24px;
  height: 24px;
  border-width: 3px;
  margin-bottom: 0;
}

@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}

.threads-grid {
  display: grid;
  gap: 16px;
}

.scroll-sentinel {
  min-height: 48px;
  display: flex;
  justify-content: center;
  align-items: center;
  padding: 16px 0;
}

.loading-more {
  display: flex;
  align-items: center;
  gap: 8px;
  color: #666;
  font-size: 14px;
}

.end-message {
  color: #999;
  font-size: 14px;
  margin: 0;
}

.error-message {
  display: flex;
  justify-content: space-between;
  align-items: center;
  background: #ffebee;
  border: 1px solid #ef5350;
  color: #d32f2f;
  padding: 16px;
  border-radius: 4px;
  margin-top: 16px;
}

.btn-close {
  background: none;
  border: none;
  color: #d32f2f;
  font-size: 20px;
  cursor: pointer;
}

@media (max-width: 640px) {
  .page-header {
    flex-direction: column;
    align-items: stretch;
  }

  .thread-controls {
    grid-template-columns: 1fr;
  }

  .search-box {
    flex-direction: column;
  }
}
</style>
