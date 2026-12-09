import { reactive } from 'vue'
import api from '@/shared/api/http.js'

/**
 * Value rules (min/max length, phone pattern). The backend entities own them and publish them at
 * GET /api/limits; these defaults only cover the moment before the response arrives (or an outage)
 * and are checked against the server numbers by the backend's FieldLimitsTest.
 */
export const DEFAULT_LIMITS = {
  username: { min: 3, max: 30 },
  fullname: { min: 2, max: 100 },
  password: { min: 8, max: 128 },
  phonePattern: '^[+]?[0-9]{7,15}$|^$',
  avatarUrl: { min: 0, max: 255 },
  threadTitle: { min: 3, max: 255 },
  threadBody: { min: 10, max: 50000 },
  commentBody: { min: 1, max: 5000 },
  topicName: { min: 0, max: 100 },
  topicDescription: { min: 0, max: 500 },
  topicIcon: { min: 0, max: 50 },
}

export const limits = reactive(structuredClone(DEFAULT_LIMITS))

/** Replaces the defaults with the server's numbers; keeps the defaults if the request fails. */
export async function loadLimits() {
  try {
    const response = await api.get('/limits')
    Object.assign(limits, response.data.data)
  } catch {
    // defaults stay in place; the server still enforces its own rules
  }
}

export const inRange = (text, range) =>
  (text?.length ?? 0) >= range.min && (text?.length ?? 0) <= range.max
export const matchesPhone = (phone) => new RegExp(limits.phonePattern).test(phone)
