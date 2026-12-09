<template>
  <div class="avatar-upload">
    <div class="avatar-preview">
      <img
        v-if="previewUrl"
        :src="previewUrl"
        :alt="t('miscUi.settings.avatarPreviewAlt')"
        class="avatar-image"
      />
      <div v-else class="avatar-placeholder">
        {{ initials }}
      </div>
    </div>
    <div class="avatar-actions">
      <label class="btn btn-secondary upload-btn">
        <input
          type="file"
          accept="image/jpeg,image/png,image/webp"
          class="file-input"
          :disabled="uploading"
          @change="handleFileChange"
        />
        {{ uploading ? t('settings.uploading') : t('settings.uploadAvatar') }}
      </label>
      <p class="avatar-hint">{{ t('settings.avatarHint') }}</p>
    </div>
  </div>
</template>

<script setup>
import { computed, ref, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { useSettingStore } from '@/features/settings/store.js'

const props = defineProps({
  avatar: {
    type: String,
    default: '',
  },
  username: {
    type: String,
    default: '',
  },
})
const emit = defineEmits(['uploaded'])

const { t } = useI18n()
const settingStore = useSettingStore()
const uploading = ref(false)
const previewUrl = ref(props.avatar || '')

const initials = computed(() => (props.username?.charAt(0) || '?').toUpperCase())

watch(
  () => props.avatar,
  (value) => {
    previewUrl.value = value || ''
  }
)

const handleFileChange = async (event) => {
  const file = event.target.files?.[0]
  event.target.value = ''
  if (!file) return

  uploading.value = true
  try {
    const avatarPath = await settingStore.uploadAvatar(file)
    previewUrl.value = avatarPath
    emit('uploaded', avatarPath)
  } catch (error) {
    emit('uploaded', null, error)
  } finally {
    uploading.value = false
  }
}
</script>

<style scoped>
.avatar-upload {
  display: flex;
  align-items: center;
  gap: 20px;
}

.avatar-preview {
  width: 96px;
  height: 96px;
  border-radius: 50%;
  overflow: hidden;
  flex-shrink: 0;
  background: #e9ecef;
}

.avatar-image,
.avatar-placeholder {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.avatar-placeholder {
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 32px;
  font-weight: 600;
  color: #495057;
  background: #dee2e6;
}

.file-input {
  display: none;
}

.upload-btn {
  cursor: pointer;
  display: inline-block;
}

.avatar-hint {
  margin: 8px 0 0;
  font-size: 13px;
  color: #666;
}
</style>
