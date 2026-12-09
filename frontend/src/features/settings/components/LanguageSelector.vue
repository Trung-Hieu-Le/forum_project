<template>
  <div ref="selectorRef" class="language-selector">
    <button
      class="settings-icon"
      :aria-label="t('common.language')"
      type="button"
      @click="toggleMenu"
    >
      ⚙️
    </button>
    <div v-if="showMenu" class="settings-dropdown">
      <button
        v-for="lang in languages"
        :key="lang.code"
        :class="['lang-option', { active: currentLanguage === lang.code }]"
        type="button"
        @click="selectLanguage(lang.code)"
      >
        {{ lang.name }}
      </button>
      <template v-if="authStore.isAuthenticated">
        <hr class="separator" />
        <router-link to="/settings/profile" class="menu-link" @click="showMenu = false">
          {{ t('common.settings') }}
        </router-link>
      </template>
    </div>
  </div>
</template>

<script setup>
import { ref, onMounted, onUnmounted } from 'vue'
import { useI18n } from 'vue-i18n'
import { useAuthStore } from '@/features/auth/store.js'
import { useLocale } from '@/shared/composables/useLocale.js'

const { t } = useI18n()
const authStore = useAuthStore()
const { locale: currentLanguage, setLocale } = useLocale()

const showMenu = ref(false)
const selectorRef = ref(null)

const languages = [
  { code: 'en', name: 'English' },
  { code: 'vi', name: 'Tiếng Việt' },
  { code: 'ja', name: '日本語' },
]

const toggleMenu = () => {
  showMenu.value = !showMenu.value
}

const selectLanguage = async (code) => {
  showMenu.value = false
  await setLocale(code)
}

const handleClickOutside = (event) => {
  if (selectorRef.value && !selectorRef.value.contains(event.target)) {
    showMenu.value = false
  }
}

onMounted(() => document.addEventListener('click', handleClickOutside))
onUnmounted(() => document.removeEventListener('click', handleClickOutside))
</script>

<style scoped>
.language-selector {
  position: relative;
}

.settings-icon {
  background: none;
  border: none;
  font-size: 24px;
  cursor: pointer;
  padding: 0;
  transition: opacity 0.2s;
}

.settings-icon:hover {
  opacity: 0.7;
}

.settings-dropdown {
  position: absolute;
  top: 100%;
  right: 0;
  background: white;
  border: 1px solid #e0e0e0;
  border-radius: 6px;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.1);
  margin-top: 8px;
  min-width: 180px;
  z-index: 1001;
  overflow: hidden;
}

.separator {
  margin: 0;
  border: none;
  border-top: 1px solid #e0e0e0;
}

.menu-link {
  display: block;
  padding: 12px 16px;
  color: #333;
  text-decoration: none;
}

.menu-link:hover {
  background-color: #f5f5f5;
}

.lang-option {
  display: block;
  width: 100%;
  padding: 12px 16px;
  background: none;
  border: none;
  text-align: left;
  cursor: pointer;
  transition: background-color 0.2s;
}

.lang-option:hover {
  background-color: #f5f5f5;
}

.lang-option.active {
  background-color: #e8f0ff;
  color: #007bff;
  font-weight: 500;
}
</style>
