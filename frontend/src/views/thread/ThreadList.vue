<template>
  <MainLayout>
    <div class="thread-list-container">
      <ThreadFeed title="Forum Threads" />
    </div>
  </MainLayout>
</template>

<script>
import MainLayout from '../../layout/MainLayout.vue'
import ThreadFeed from '../../components/Thread/ThreadFeed.vue'

export default {
  name: 'ThreadList',
  components: {
    MainLayout,
    ThreadFeed
  }
}
</script>

<style scoped>
.thread-list-container {
  padding: 24px;
}
</style>
