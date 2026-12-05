import { computed, shallowRef } from 'vue'

export interface AiPageContext {
  pageKey: string
  title: string
  bizType?: string
  bizId?: string | number
  /** 当前页面可读快照；只返回当前用户本来可见的数据。 */
  snapshot: () => unknown
  /** 将 AI 生成的字段写入当前页面草稿，不直接落库。 */
  fillDraft?: (values: Record<string, unknown>) => void
  /** 页面原有保存函数；侧栏只在用户明确点击保存时调用。 */
  saveDraft?: () => Promise<unknown> | unknown
  fields?: Array<{ field: string; type: string; label: string; required?: boolean; maxLength?: number }>
}

const active = shallowRef<AiPageContext | null>(null)
const sidebarOpen = shallowRef(false)

export function useAiPageContext() {
  const context = computed(() => active.value)
  const isOpen = computed(() => sidebarOpen.value)

  function register(next: AiPageContext) {
    active.value = next
    return () => {
      if (active.value === next) active.value = null
    }
  }

  function setContext(next: AiPageContext | null) {
    active.value = next
  }

  function openSidebar() {
    sidebarOpen.value = true
  }

  function closeSidebar() {
    sidebarOpen.value = false
  }

  function toggleSidebar() {
    sidebarOpen.value = !sidebarOpen.value
  }

  function snapshot(): Record<string, unknown> {
    const current = active.value
    if (!current) {
      return { pageKey: '', title: '', text: collectVisibleText() }
    }
    let data: unknown
    try {
      data = current.snapshot()
    } catch {
      data = { error: '页面上下文读取失败' }
    }
    return {
      pageKey: current.pageKey,
      title: current.title,
      bizType: current.bizType || '',
      bizId: current.bizId ?? '',
      data
    }
  }

  return { context, isOpen, register, setContext, openSidebar, closeSidebar, toggleSidebar, snapshot }
}

/**
 * 未接入结构化适配器的只读页面仍可被 AI 读取当前可见数据。
 * 只取主内容区，并限制长度；不扫描侧边栏、token、模型配置和密码输入框。
 */
export function collectVisibleText(max = 12000): string {
  const root = document.querySelector('.wb-content')
  if (!root) return ''
  const clone = root.cloneNode(true) as HTMLElement
  clone.querySelectorAll('input[type="password"], [data-ai-private], .el-input__password').forEach((el) => el.remove())
  const text = (clone.innerText || '').replace(/\n{3,}/g, '\n\n').trim()
  return text.length <= max ? text : text.slice(0, max) + '\n…（页面内容已截断）'
}
