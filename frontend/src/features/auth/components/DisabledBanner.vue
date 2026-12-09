<template>
  <div v-if="authStore.isDisabled" class="disabled-banner" role="alert">
    <p>
      {{ authStore.user.selfDisabled ? t('account.selfDisabled') : t('account.adminDisabled') }}
    </p>
    <button v-if="authStore.user.selfDisabled" class="btn" :disabled="busy" @click="enable">
      {{ t('account.enable') }}
    </button>
    <template v-else>
      <span v-if="authStore.user.enableRequestedAt" class="sent">{{
        t('account.requestSent')
      }}</span>
      <button class="btn" :disabled="busy" @click="request">{{ t('account.request') }}</button>
    </template>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { useAuthStore } from '@/features/auth/store.js'
import { useNotification } from '@/shared/composables/useNotification.js'
import { errorMessage } from '@/shared/api/errors.js'

const { t } = useI18n()
const authStore = useAuthStore()
const notification = useNotification()
const busy = ref(false)

const run = async (action, successKey) => {
  busy.value = true
  try {
    await action()
    notification.success(t(successKey))
  } catch (error) {
    notification.error(errorMessage(error, t('account.failed')))
  } finally {
    busy.value = false
  }
}

const enable = () => run(() => authStore.enableAccount(), 'account.enabledDone')
const request = () => run(() => authStore.requestEnable(), 'account.requestDone')
</script>

<style scoped>
.disabled-banner {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 12px;
  flex-wrap: wrap;
  padding: 10px 20px;
  background: #fff3cd;
  border-bottom: 1px solid #ffe08a;
  color: #664d03;
}

.disabled-banner p {
  margin: 0;
}

.sent {
  font-size: 13px;
}

.btn {
  padding: 6px 14px;
  border: none;
  border-radius: 6px;
  background: #007bff;
  color: white;
  cursor: pointer;
}

.btn:disabled {
  opacity: 0.6;
  cursor: default;
}
</style>
