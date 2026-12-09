<template>
  <h2>{{ t('admin.topicsTitle') }}</h2>

  <form class="topic-form" @submit.prevent="saveTopic">
    <input
      v-model="form.name"
      type="text"
      :maxlength="limits.topicName.max"
      :placeholder="t('admin.topicName')"
      required
    />
    <input
      v-model="form.description"
      type="text"
      :maxlength="limits.topicDescription.max"
      :placeholder="t('admin.topicDescription')"
    />
    <input
      v-model="form.icon"
      type="text"
      :maxlength="limits.topicIcon.max"
      :placeholder="t('admin.topicIcon')"
    />
    <button type="submit" class="btn">
      {{ editingId ? t('admin.update') : t('admin.create') }}
    </button>
    <button v-if="editingId" type="button" class="btn btn-secondary" @click="resetForm">
      {{ t('common.cancel') }}
    </button>
  </form>

  <div v-if="loading" class="loading">{{ t('common.loading') }}</div>
  <div v-else class="list">
    <div v-for="topic in topics" :key="topic.id" class="item-card">
      <div class="item-header">
        <strong>{{ topic.name }}</strong>
        <span class="badge">{{ t('miscUi.admin.threadCount', { count: topic.threadCount }) }}</span>
      </div>
      <p v-if="topic.description" class="desc">{{ topic.description }}</p>
      <div class="item-actions">
        <button class="btn btn-small" @click="editTopic(topic)">{{ t('admin.edit') }}</button>
        <button class="btn btn-small btn-danger" @click="removeTopic(topic)">
          {{ t('admin.delete') }}
        </button>
      </div>
    </div>
  </div>
</template>

<script setup>
import { limits } from '@/shared/api/limits.js'
import { computed, ref, onMounted } from 'vue'
import { useI18n } from 'vue-i18n'
import { useTopicStore } from '@/features/topics/store.js'
import { useNotification } from '@/shared/composables/useNotification.js'
import { errorMessage } from '@/shared/api/errors.js'

const { t } = useI18n()
const toast = useNotification()

const topicStore = useTopicStore()
const topics = computed(() => topicStore.items)
const loading = computed(() => topicStore.loading)
const editingId = ref(null)
const form = ref({ name: '', description: '', icon: '' })

const loadTopics = async () => {
  try {
    await topicStore.fetchTopics()
  } catch (error) {
    toast.error(errorMessage(error, t('admin.actionFailed')))
  }
}

const resetForm = () => {
  editingId.value = null
  form.value = { name: '', description: '', icon: '' }
}

const editTopic = (topic) => {
  editingId.value = topic.id
  form.value = {
    name: topic.name,
    description: topic.description || '',
    icon: topic.icon || '',
  }
}

const saveTopic = async () => {
  try {
    const payload = {
      name: form.value.name.trim(),
      description: form.value.description || null,
      icon: form.value.icon || null,
    }
    if (editingId.value) {
      await topicStore.updateTopic(editingId.value, payload)
      toast.success(t('admin.topicUpdated'))
    } else {
      await topicStore.createTopic(payload)
      toast.success(t('admin.topicCreated'))
    }
    resetForm()
  } catch (error) {
    toast.error(errorMessage(error, t('admin.actionFailed')))
  }
}

const removeTopic = async (topic) => {
  if (!window.confirm(t('admin.confirmDeleteTopic'))) return
  try {
    await topicStore.deleteTopic(topic.id)
    toast.success(t('admin.topicDeleted'))
  } catch (error) {
    toast.error(errorMessage(error, t('admin.actionFailed')))
  }
}

onMounted(loadTopics)
</script>

<style scoped>
.topic-form {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
  margin: 16px 0;
}

.topic-form input {
  padding: 8px 12px;
  border: 1px solid #ddd;
  border-radius: 6px;
  min-width: 160px;
}

.btn {
  padding: 8px 16px;
  border: none;
  border-radius: 6px;
  background: #007bff;
  color: white;
  cursor: pointer;
}

.btn-secondary {
  background: #6c757d;
}

.btn-small {
  padding: 4px 10px;
  font-size: 13px;
}

.btn-danger {
  background: #dc3545;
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
}

.badge {
  background: #f0f0f0;
  padding: 2px 8px;
  border-radius: 4px;
  font-size: 12px;
}

.desc {
  margin: 8px 0 0;
  color: #666;
}

.item-actions {
  margin-top: 10px;
  display: flex;
  gap: 8px;
}
</style>
