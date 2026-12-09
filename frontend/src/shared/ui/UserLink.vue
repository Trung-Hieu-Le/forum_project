<template>
  <router-link v-if="user?.id" :to="`/users/${user.id}`" class="user-link">
    <img v-if="avatar && user.avatar" :src="user.avatar" alt="" class="user-link-avatar" />
    <span>{{ user.username }}</span>
  </router-link>
  <span v-else class="user-link">{{ user?.username }}</span>
</template>

<script setup>
/** A person's name that opens their public profile. Use it wherever an author is shown. */
defineProps({
  user: { type: Object, default: null },
  avatar: { type: Boolean, default: false },
})
</script>

<style scoped>
.user-link {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  color: inherit;
  font-weight: inherit;
  text-decoration: none;
}

a.user-link:hover {
  color: #007bff;
  text-decoration: underline;
}

.user-link-avatar {
  width: 20px;
  height: 20px;
  border-radius: 50%;
  object-fit: cover;
}
</style>
