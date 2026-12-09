// Mirrors the server: length is the rule (see limits.password), no character-class requirements, pasting allowed.
// The server additionally rejects passwords from a list of commonly used ones.
import { t } from '@/shared/i18n/index.js'

import { limits } from '@/shared/api/limits.js'

export function validatePassword(password) {
  if (!password) {
    return { valid: false, error: t('password.required') }
  }
  if (password.length < limits.password.min || password.length > limits.password.max) {
    return {
      valid: false,
      error: t('password.length', { min: limits.password.min, max: limits.password.max }),
    }
  }
  return { valid: true, error: null }
}
