import { currentLocale } from '@/shared/i18n/index.js'

/** Locale-aware date/time formatting (`Intl`, follows the active UI language). */
export function formatDate(value, options = { dateStyle: 'medium' }) {
  if (!value) return ''
  return new Intl.DateTimeFormat(currentLocale(), options).format(new Date(value))
}

export function formatDateTime(value) {
  return formatDate(value, { dateStyle: 'medium', timeStyle: 'short' })
}

export function formatNumber(value) {
  return new Intl.NumberFormat(currentLocale()).format(value ?? 0)
}

/** Saves in the same request stamp created/updated a few ms apart; only a later update counts as an edit. */
export function wasEdited(createdAt, updatedAt, toleranceMs = 2000) {
  if (!createdAt || !updatedAt) return false
  return new Date(updatedAt).getTime() - new Date(createdAt).getTime() > toleranceMs
}
