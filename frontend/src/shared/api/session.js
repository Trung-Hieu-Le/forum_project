import { ref } from 'vue'

/**
 * The access token lives only in memory (never localStorage/sessionStorage), so an XSS payload cannot
 * read a long-lived credential. A page reload restores it from the HttpOnly refresh cookie.
 */
export const accessToken = ref(null)
