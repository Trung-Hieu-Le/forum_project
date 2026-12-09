<template>
  <button
    v-if="!authStore.isDisabled"
    type="button"
    class="follow-btn"
    :class="{ following: state }"
    :disabled="busy || state === null"
    @click="toggle"
  >
    {{ state ? t('follow.following') : t('follow.follow') }}
  </button>
</template>

<script setup>
import { ref, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { followService } from '@/features/follows/api.js'
import { useAuthStore } from '@/features/auth/store.js'
import { useNotification } from '@/shared/composables/useNotification.js'
import { errorMessage } from '@/shared/api/errors.js'

/**
 * Follow / unfollow a thread or a user. A thread's state is fetched here; a user's comes from the profile
 * (`followed`), so the page can update its follower count on `changed`.
 */
const props = defineProps({
  kind: { type: String, required: true, validator: (v) => ['thread', 'user'].includes(v) },
  targetId: { type: [Number, String], required: true },
  followed: { type: Boolean, default: undefined },
})
const emit = defineEmits(['changed'])

const { t } = useI18n()
const authStore = useAuthStore()
const notification = useNotification()
const state = ref(props.followed ?? null)
const busy = ref(false)

const load = async () => {
  if (props.followed !== undefined) {
    state.value = props.followed
    return
  }
  state.value = null
  try {
    state.value = (await followService.isThreadFollowed(props.targetId)).data.data.followed
  } catch {
    state.value = false
  }
}

const toggle = async () => {
  busy.value = true
  try {
    const next = !state.value
    const call =
      props.kind === 'thread'
        ? next
          ? followService.followThread
          : followService.unfollowThread
        : next
          ? followService.followUser
          : followService.unfollowUser
    await call(props.targetId)
    state.value = next
    emit('changed', next)
  } catch (error) {
    notification.error(errorMessage(error, t('follow.failed')))
  } finally {
    busy.value = false
  }
}

watch(() => [props.targetId, props.followed], load, { immediate: true })
</script>

<style scoped>
.follow-btn {
  padding: 6px 14px;
  border: 1px solid #007bff;
  border-radius: 6px;
  background: white;
  color: #007bff;
  cursor: pointer;
}

.follow-btn.following {
  background: #007bff;
  color: white;
}

.follow-btn:disabled {
  opacity: 0.6;
  cursor: default;
}
</style>
