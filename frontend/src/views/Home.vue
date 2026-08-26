<template>
  <MainLayout>
    <div class="page">
      <ThreadFeed title="Home" create-label="Create Post" />
    </div>
  </MainLayout>
</template>

<script>
import MainLayout from '../layout/MainLayout.vue'
import ThreadFeed from '../components/Thread/ThreadFeed.vue'

export default {
  name: 'Home',
  components: { MainLayout, ThreadFeed }
}
</script>

<style scoped>
.page {
  padding: 24px;
}
</style>
