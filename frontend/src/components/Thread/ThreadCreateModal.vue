<template>
  <div class="modal-overlay" v-if="isOpen" @click="closeModal">
    <div class="modal-content" @click.stop>
      <header class="modal-header">
        <h2>{{ isEditing ? 'Edit Thread' : 'Create New Thread' }}</h2>
        <button class="btn-close" @click="closeModal" :disabled="isLoading">×</button>
      </header>

      <form @submit.prevent="handleSubmit" class="thread-form">
        <div class="form-group">
          <label for="title">Title *</label>
          <input
            id="title"
            v-model="formData.title"
            type="text"
            placeholder="Thread title"
            required
            maxlength="255"
            :disabled="isLoading"
            class="form-input"
          />
          <span class="char-count">{{ formData.title.length }}/255</span>
        </div>

        <div class="form-row">
          <div class="form-group">
            <label for="topic">Topic *</label>
            <select
              id="topic"
              v-model="formData.topicId"
              required
              :disabled="isLoading"
              class="form-input"
            >
              <option value="">Select a topic</option>
              <option v-for="topic in topics" :key="topic.id" :value="topic.id">
                {{ topic.name }}
              </option>
            </select>
          </div>

          <div class="form-group">
            <label for="visibility">Visibility</label>
            <select
              id="visibility"
              v-model="formData.visibility"
              :disabled="isLoading"
              class="form-input"
            >
              <option value="PUBLIC">Public</option>
              <option value="PRIVATE">Private</option>
            </select>
          </div>
        </div>

        <div class="form-group">
          <label for="body">Content *</label>
          <TipTapEditor
            v-model="formData.body"
            placeholder="Write your post content..."
            :disabled="isLoading"
          />
        </div>

        <div class="form-actions">
          <button
            type="button"
            @click="closeModal"
            :disabled="isLoading"
            class="btn btn-secondary"
          >
            Cancel
          </button>
          <button
            type="submit"
            :disabled="isLoading || !formData.title || !hasBody || !formData.topicId"
            class="btn btn-primary"
          >
            <span v-if="isLoading">
              <i class="spinner"></i> {{ isEditing ? 'Updating...' : 'Creating...' }}
            </span>
            <span v-else>
              {{ isEditing ? 'Update Thread' : 'Create Thread' }}
            </span>
          </button>
        </div>

        <div v-if="error" class="form-error">{{ error }}</div>
      </form>
    </div>
  </div>
</template>

<script>
import { ref, reactive, watch, computed } from 'vue'
import { useThreadStore } from '../../stores/thread'
import { isHtmlEmpty } from '../../utils/html'
import TipTapEditor from '../Editor/TipTapEditor.vue'

export default {
  name: 'ThreadCreateModal',
  components: { TipTapEditor },
  props: {
    isOpen: {
      type: Boolean,
      required: true
    },
    editingThread: {
      type: Object,
      default: null
    },
    topics: {
      type: Array,
      default: () => []
    }
  },
  emits: ['close', 'submit'],
  setup(props, { emit }) {
    const threadStore = useThreadStore()

    const formData = reactive({
      title: '',
      body: '',
      topicId: '',
      visibility: 'PUBLIC'
    })

    const isLoading = ref(false)
    const error = ref(null)

    const isEditing = ref(false)

    watch(
      () => props.isOpen,
      (newVal) => {
        if (newVal && props.editingThread) {
          isEditing.value = true
          formData.title = props.editingThread.title
          formData.body = props.editingThread.body
          formData.topicId = props.editingThread.topic?.id
          formData.visibility = props.editingThread.visibility || 'PUBLIC'
        } else {
          resetForm()
        }
      }
    )

    const resetForm = () => {
      formData.title = ''
      formData.body = ''
      formData.topicId = ''
      formData.visibility = 'PUBLIC'
      error.value = null
      isEditing.value = false
    }

    const closeModal = () => {
      resetForm()
      emit('close')
    }

    const hasBody = computed(() => !isHtmlEmpty(formData.body))

    const handleSubmit = async () => {
      if (!formData.title.trim() || !formData.topicId || isHtmlEmpty(formData.body)) {
        error.value = 'Please fill in all required fields'
        return
      }

      isLoading.value = true
      error.value = null

      try {
        const payload = {
          title: formData.title.trim(),
          body: formData.body.trim(),
          topicId: formData.topicId,
          visibility: formData.visibility
        }

        if (isEditing.value && props.editingThread) {
          await threadStore.updateThread(props.editingThread.id, payload)
        } else {
          await threadStore.createThread(payload)
        }

        emit('submit')
        closeModal()
      } catch (err) {
        error.value = err.response?.data?.message || 'Failed to submit thread'
      } finally {
        isLoading.value = false
      }
    }

    return {
      formData,
      isLoading,
      error,
      isEditing,
      hasBody,
      closeModal,
      handleSubmit
    }
  }
}
</script>

<style scoped>
.modal-overlay {
  position: fixed;
  top: 0;
  left: 0;
  right: 0;
  bottom: 0;
  background: rgba(0, 0, 0, 0.5);
  display: flex;
  align-items: center;
  justify-content: center;
  z-index: 1000;
  animation: fadeIn 0.2s ease;
}

@keyframes fadeIn {
  from {
    opacity: 0;
  }
  to {
    opacity: 1;
  }
}

.modal-content {
  background: white;
  border-radius: 8px;
  width: 90%;
  max-width: 800px;
  max-height: 90vh;
  overflow-y: auto;
  box-shadow: 0 20px 60px rgba(0, 0, 0, 0.3);
  animation: slideUp 0.3s ease;
}

@keyframes slideUp {
  from {
    transform: translateY(20px);
    opacity: 0;
  }
  to {
    transform: translateY(0);
    opacity: 1;
  }
}

.modal-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 20px;
  border-bottom: 1px solid #e0e0e0;
}

.modal-header h2 {
  margin: 0;
  font-size: 20px;
  font-weight: 600;
}

.btn-close {
  background: none;
  border: none;
  font-size: 28px;
  color: #666;
  cursor: pointer;
  padding: 0;
  width: 36px;
  height: 36px;
  display: flex;
  align-items: center;
  justify-content: center;
}

.btn-close:hover:not(:disabled) {
  color: #000;
}

.btn-close:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

.thread-form {
  padding: 20px;
}

.form-group {
  margin-bottom: 20px;
}

.form-group label {
  display: block;
  margin-bottom: 8px;
  font-weight: 500;
  color: #333;
}

.form-input,
.form-textarea {
  width: 100%;
  padding: 10px;
  border: 1px solid #ddd;
  border-radius: 4px;
  font-size: 14px;
  font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif;
}

.form-input:focus,
.form-textarea:focus {
  outline: none;
  border-color: #1976d2;
  box-shadow: 0 0 0 3px rgba(25, 118, 210, 0.1);
}

.form-input:disabled,
.form-textarea:disabled {
  background: #f5f5f5;
  color: #999;
  cursor: not-allowed;
}

.char-count {
  display: block;
  margin-top: 4px;
  font-size: 12px;
  color: #999;
  text-align: right;
}

.form-row {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
}

.editor-wrapper {
  position: relative;
}

.editor-hint {
  margin-top: 8px;
  font-size: 12px;
  color: #666;
}

.editor-hint strong {
  color: #333;
}

.form-actions {
  display: flex;
  gap: 12px;
  margin-top: 24px;
  justify-content: flex-end;
}

.btn {
  padding: 10px 20px;
  border: none;
  border-radius: 4px;
  cursor: pointer;
  font-size: 14px;
  font-weight: 500;
  transition: all 0.2s ease;
  display: flex;
  align-items: center;
  gap: 8px;
}

.btn-primary {
  background: #1976d2;
  color: white;
}

.btn-primary:hover:not(:disabled) {
  background: #1565c0;
}

.btn-secondary {
  background: #f5f5f5;
  color: #333;
}

.btn-secondary:hover:not(:disabled) {
  background: #e0e0e0;
}

.btn:disabled {
  opacity: 0.6;
  cursor: not-allowed;
}

.spinner {
  display: inline-block;
  width: 14px;
  height: 14px;
  border: 2px solid rgba(255, 255, 255, 0.3);
  border-top-color: white;
  border-radius: 50%;
  animation: spin 0.8s linear infinite;
}

@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}

.form-error {
  color: #d32f2f;
  font-size: 14px;
  margin-top: 16px;
  padding: 12px;
  background: #ffebee;
  border-radius: 4px;
}

@media (max-width: 640px) {
  .modal-content {
    width: 95%;
    max-height: 95vh;
  }

  .form-row {
    grid-template-columns: 1fr;
  }

  .form-actions {
    flex-direction: column-reverse;
  }

  .btn {
    width: 100%;
  }
}
</style>
