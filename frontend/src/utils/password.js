const PASSWORD_MIN_LENGTH = 8
const PASSWORD_REGEX = /^(?=.*[a-z])(?=.*[A-Z])(?=.*\d)/

export function validatePassword(password) {
  if (!password) {
    return { valid: false, error: 'Password is required' }
  }
  if (password.length < PASSWORD_MIN_LENGTH) {
    return { valid: false, error: `Password must be at least ${PASSWORD_MIN_LENGTH} characters` }
  }
  if (!PASSWORD_REGEX.test(password)) {
    return {
      valid: false,
      error: 'Password must contain uppercase, lowercase, and digit'
    }
  }
  return { valid: true, error: null }
}
