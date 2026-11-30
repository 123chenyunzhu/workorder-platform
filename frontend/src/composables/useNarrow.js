import { onBeforeUnmount, ref } from 'vue'

const QUERY = '(max-width: 768px)'

/**
 * 只在「必须改结构」的地方用（例如 el-descriptions 的列数）。
 * 纯样式差异走 CSS 媒体查询，不要在 JS 里判断宽度。
 */
export function useNarrow() {
  const narrow = ref(false)
  if (typeof window !== 'undefined' && window.matchMedia) {
    const mql = window.matchMedia(QUERY)
    narrow.value = mql.matches
    const onChange = (event) => {
      narrow.value = event.matches
    }
    mql.addEventListener('change', onChange)
    onBeforeUnmount(() => mql.removeEventListener('change', onChange))
  }
  return narrow
}
