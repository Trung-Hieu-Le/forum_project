/**
 * Human-readable message for a failed request. The backend sends RFC 9457 problem details
 * (`message` mirrors `detail`); network errors and non-HTTP failures fall back to `fallback`.
 */
export function errorMessage(error, fallback) {
  return error?.response?.data?.message || fallback
}

/** Per-field validation errors (`{ field: message }`) from a 400 problem response, or `{}`. */
export function fieldErrors(error) {
  return error?.response?.data?.errors || {}
}
