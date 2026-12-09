<template>
  <h2>{{ t('admin.usersTitle') }}</h2>

  <div class="filters">
    <input
      v-model="keyword"
      type="text"
      :placeholder="t('admin.searchUsers')"
      class="filter-input"
    />
    <select v-model="roleFilter" class="filter-select">
      <option value="">{{ t('admin.allRoles') }}</option>
      <option value="USER">{{ t('miscUi.admin.roles.USER') }}</option>
      <option value="MODERATOR">{{ t('miscUi.admin.roles.MODERATOR') }}</option>
      <option value="ADMIN">{{ t('miscUi.admin.roles.ADMIN') }}</option>
    </select>
    <button class="btn" @click="loadUsers(0)">{{ t('admin.search') }}</button>
  </div>

  <div v-if="adminStore.loading" class="loading">{{ t('common.loading') }}</div>
  <div v-else-if="adminStore.error" class="error">{{ adminStore.error }}</div>
  <div v-else class="table-wrap">
    <table class="data-table">
      <thead>
        <tr>
          <th>ID</th>
          <th>{{ t('auth.username') }}</th>
          <th>{{ t('auth.email') }}</th>
          <th>{{ t('miscUi.admin.role') }}</th>
          <th>{{ t('admin.enabled') }}</th>
          <th>{{ t('admin.actions') }}</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="user in adminStore.users" :key="user.id">
          <td>{{ user.id }}</td>
          <td>{{ user.username }}</td>
          <td>{{ user.email }}</td>
          <td>
            <select
              :value="user.role"
              :disabled="user.id === authStore.currentUser?.id || user.role === 'ADMIN'"
              @change="changeRole(user, $event.target.value)"
            >
              <option value="USER">{{ t('miscUi.admin.roles.USER') }}</option>
              <option value="MODERATOR">{{ t('miscUi.admin.roles.MODERATOR') }}</option>
              <option value="ADMIN">{{ t('miscUi.admin.roles.ADMIN') }}</option>
            </select>
          </td>
          <td>
            {{ user.enabled !== false ? t('admin.yes') : t('admin.no') }}
            <span v-if="user.enableRequestedAt" class="appeal">{{
              t('admin.enableRequested')
            }}</span>
          </td>
          <td>
            <button
              v-if="
                user.id !== authStore.currentUser?.id &&
                (user.role !== 'ADMIN' || user.enabled === false)
              "
              class="btn btn-small"
              @click="toggleEnabled(user)"
            >
              {{ user.enabled !== false ? t('admin.disable') : t('admin.enable') }}
            </button>
            <button class="btn btn-small btn-edit" @click="openEdit(user)">
              {{ t('admin.edit') }}
            </button>
            <button
              v-if="user.id !== authStore.currentUser?.id && user.role !== 'ADMIN'"
              class="btn btn-small btn-danger"
              @click="removeUser(user)"
            >
              {{ t('admin.delete') }}
            </button>
          </td>
        </tr>
      </tbody>
    </table>

    <div class="pagination">
      <button :disabled="page <= 0" @click="loadUsers(page - 1)">{{ t('admin.prev') }}</button>
      <span>{{ page + 1 }} / {{ Math.max(totalPages, 1) }}</span>
      <button :disabled="page + 1 >= totalPages" @click="loadUsers(page + 1)">
        {{ t('admin.next') }}
      </button>
    </div>
  </div>

  <div v-if="editing" class="modal-overlay" @click="closeEdit">
    <div class="modal-content" @click.stop>
      <h3>{{ t('admin.editUser') }} #{{ editing.id }}</h3>
      <form @submit.prevent="saveEdit">
        <label>
          {{ t('auth.username') }}
          <input
            v-model="form.username"
            type="text"
            :maxlength="limits.username.max"
            class="field"
          />
        </label>
        <label>
          {{ t('auth.email') }}
          <input v-model="form.email" type="email" class="field" />
        </label>
        <label>
          {{ t('auth.fullname') }}
          <input
            v-model="form.fullname"
            type="text"
            :maxlength="limits.fullname.max"
            class="field"
          />
        </label>
        <label>
          {{ t('auth.phone') }}
          <input v-model="form.phone" type="text" class="field" />
        </label>
        <p v-if="formError" class="error">{{ formError }}</p>
        <div class="modal-actions">
          <button type="button" class="btn btn-secondary" :disabled="saving" @click="closeEdit">
            {{ t('common.cancel') }}
          </button>
          <button type="submit" class="btn" :disabled="saving">{{ t('common.save') }}</button>
        </div>
      </form>
    </div>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { useAdminStore } from '@/features/admin/store.js'
import { useAuthStore } from '@/features/auth/store.js'
import { useNotification } from '@/shared/composables/useNotification.js'
import { errorMessage } from '@/shared/api/errors.js'
import { limits, inRange, matchesPhone } from '@/shared/api/limits.js'

const { t } = useI18n()
const adminStore = useAdminStore()
const authStore = useAuthStore()
const toast = useNotification()

const route = useRoute()
const keyword = ref(typeof route.query.keyword === 'string' ? route.query.keyword : '')
const roleFilter = ref('')
const page = ref(0)
const totalPages = ref(0)

const loadUsers = async (nextPage = 0) => {
  page.value = nextPage
  await adminStore.fetchUsers(nextPage, roleFilter.value || null, keyword.value.trim())
  totalPages.value = adminStore.usersPage.totalPages
}

const changeRole = async (user, role) => {
  if (user.role === role) return
  if (!window.confirm(t('admin.confirmRoleChange'))) return
  try {
    await adminStore.updateUserRole(user.id, role)
    toast.success(t('admin.roleUpdated'))
    await loadUsers(page.value)
  } catch (error) {
    toast.error(errorMessage(error, t('admin.actionFailed')))
  }
}

const toggleEnabled = async (user) => {
  const enabled = user.enabled === false
  const msg = enabled ? t('admin.confirmEnable') : t('admin.confirmDisable')
  if (!window.confirm(msg)) return
  try {
    await adminStore.updateUserEnabled(user.id, !user.enabled)
    toast.success(t('admin.statusUpdated'))
    await loadUsers(page.value)
  } catch (error) {
    toast.error(errorMessage(error, t('admin.actionFailed')))
  }
}

const editing = ref(null)
const saving = ref(false)
const formError = ref('')
const form = ref({ username: '', email: '', fullname: '', phone: '' })

const openEdit = (user) => {
  editing.value = user
  formError.value = ''
  form.value = {
    username: user.username,
    email: user.email,
    fullname: user.fullname || '',
    phone: user.phone || '',
  }
}

const closeEdit = () => {
  if (!saving.value) editing.value = null
}

const validateForm = () => {
  const f = form.value
  const range = (r) => t('validation.length', { min: r.min, max: r.max })
  if (!inRange(f.username.trim(), limits.username)) return range(limits.username)
  if (!/^\S+@\S+\.\S+$/.test(f.email.trim())) return t('admin.emailInvalid')
  if (!inRange(f.fullname.trim(), limits.fullname)) return range(limits.fullname)
  if (f.phone && !matchesPhone(f.phone)) return t('admin.phoneInvalid')
  return ''
}

const saveEdit = async () => {
  formError.value = validateForm()
  if (formError.value) return
  saving.value = true
  try {
    await adminStore.updateUser(editing.value.id, {
      username: form.value.username.trim(),
      email: form.value.email.trim(),
      fullname: form.value.fullname.trim(),
      phone: form.value.phone || null,
    })
    toast.success(t('admin.userUpdated'))
    editing.value = null
    await loadUsers(page.value)
  } catch (error) {
    formError.value = errorMessage(error, t('admin.actionFailed'))
  } finally {
    saving.value = false
  }
}

const removeUser = async (user) => {
  if (!window.confirm(t('admin.confirmDeleteUser'))) return
  try {
    await adminStore.deleteUser(user.id)
    toast.success(t('admin.userDeleted'))
    await loadUsers(page.value)
  } catch (error) {
    toast.error(errorMessage(error, t('admin.actionFailed')))
  }
}

onMounted(() => loadUsers(0))
</script>

<style scoped>
.appeal {
  margin-left: 6px;
  padding: 2px 6px;
  border-radius: 10px;
  background: #fff3cd;
  color: #664d03;
  font-size: 12px;
}

.filters {
  display: flex;
  gap: 8px;
  margin: 16px 0;
  flex-wrap: wrap;
}

.filter-input,
.filter-select {
  padding: 8px 12px;
  border: 1px solid #ddd;
  border-radius: 6px;
}

.btn {
  padding: 8px 16px;
  border: none;
  border-radius: 6px;
  background: #007bff;
  color: white;
  cursor: pointer;
}

.btn-small {
  padding: 4px 10px;
  font-size: 13px;
  margin-right: 4px;
}

.btn-danger {
  background: #dc3545;
}

.btn-secondary {
  background: #6c757d;
}

.modal-overlay {
  position: fixed;
  inset: 0;
  background: rgba(0, 0, 0, 0.45);
  display: flex;
  align-items: center;
  justify-content: center;
  z-index: 1000;
}

.modal-content {
  background: #fff;
  border-radius: 8px;
  padding: 20px;
  width: min(440px, 92vw);
}

.modal-content label {
  display: block;
  margin-top: 12px;
  font-size: 14px;
}

.field {
  display: block;
  width: 100%;
  margin-top: 4px;
  padding: 8px 12px;
  border: 1px solid #ddd;
  border-radius: 6px;
  box-sizing: border-box;
}

.modal-actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  margin-top: 16px;
}

.table-wrap {
  overflow-x: auto;
}

.data-table {
  width: 100%;
  border-collapse: collapse;
}

.data-table th,
.data-table td {
  border-bottom: 1px solid #eee;
  padding: 10px;
  text-align: left;
}

.pagination {
  display: flex;
  gap: 12px;
  align-items: center;
  margin-top: 16px;
}
</style>
