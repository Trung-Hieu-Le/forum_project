import { ref, onMounted, onBeforeUnmount, watch } from 'vue'

/**
 * Infinite scroll via IntersectionObserver on a sentinel element.
 * @param {Function} onLoadMore - called when sentinel enters viewport
 * @param {import('vue').Ref<boolean>} canLoadMore - whether more data is available
 * @param {import('vue').Ref<boolean>} isLoading - whether a fetch is in progress
 */
export function useInfiniteScroll(onLoadMore, canLoadMore, isLoading) {
  const sentinel = ref(null)
  let observer = null

  const observe = () => {
    if (!sentinel.value) return
    observer?.disconnect()
    observer = new IntersectionObserver(
      (entries) => {
        if (
          entries[0]?.isIntersecting &&
          canLoadMore.value &&
          !isLoading.value
        ) {
          onLoadMore()
        }
      },
      { rootMargin: '120px' }
    )
    observer.observe(sentinel.value)
  }

  onMounted(() => observe())

  watch(sentinel, () => observe())

  onBeforeUnmount(() => {
    observer?.disconnect()
  })

  return { sentinel }
}
