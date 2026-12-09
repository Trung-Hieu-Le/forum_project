<template>
  <div id="app">
    <AppToaster />
    <router-view />
  </div>
</template>

<script setup>
import AppToaster from '@/shared/ui/AppToaster.vue'
</script>

<style>
* {
  margin: 0;
  padding: 0;
  box-sizing: border-box;
}

body {
  font-family:
    -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, Oxygen, Ubuntu, Cantarell, sans-serif;
  line-height: 1.6;
  color: #333;
}

#app {
  min-height: 100vh;
  background: #f5f5f5;
}
</style>
