<script setup lang="ts">
import { computed, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { MagicStick, Promotion, Refresh } from '@element-plus/icons-vue'
import { sendAgentMessage, type AgentToolCallEvent, type AgentToolResultEvent } from '@/api/aiWriting'
import { extractDocument, previewFormFill, parseSessionIdFromToolResult } from '@/api/formFill'
import { useAiPageContext } from '@/composables/useAiPageContext'

const { context, isOpen, closeSidebar, snapshot } = useAiPageContext()
const input = ref('')
const loading = ref(false)
const draft = ref<Record<string, unknown> | null>(null)
const sessionId = ref<string | null>(null)
const assistantText = ref('')
const error = ref('')
const docName = ref('')
const docText = ref('')
const extracting = ref(false)
const docInput = ref<HTMLInputElement | null>(null)
const title = computed(() => context.value?.title || '当前页面')
const canDraft = computed(() => !!context.value?.fillDraft && !!draft.value)

async function onFileChange(event: Event) {
  const file = (event.target as HTMLInputElement | null)?.files?.[0]
  if (!file) return
  extracting.value = true
  error.value = ''
  try {
    const result = await extractDocument(file)
    docName.value = result.fileName
    docText.value = result.text
    ElMessage.success(`已读取 ${result.fileName}（${result.charCount} 字）`)
  } catch (e: unknown) {
    docName.value = ''
    docText.value = ''
    error.value = e instanceof Error ? e.message : '文档读取失败'
  } finally {
    extracting.value = false
    if (docInput.value) docInput.value.value = ''
  }
}

function pickFile() {
  docInput.value?.click()
}

async function send() {
  const text = input.value.trim()
  if (!text || loading.value) return
  loading.value = true
  error.value = ''
  assistantText.value = ''
  draft.value = null
  sessionId.value = null
  input.value = ''
  const page = snapshot()
  const schema = context.value?.fields || []
  const sid = crypto.randomUUID()
  const prompt = [
    '你是当前企业管理页面的操作助手。',
    '你可以读取当前页面上下文，但不得猜测页面之外的数据。',
    '如果用户要求修改可编辑字段，只调用 parse_form_fill 生成结构化字段值，不要直接落库。',
    '不要修改密码、身份证号、手机号、API key、审批状态、删除标记或任何未出现在字段白名单中的字段。',
    `本次页面：${title.value}，pageKey=${String(page.pageKey || '')}。`,
    `本次 sessionId=${sid}。字段白名单=${JSON.stringify(schema)}。`,
    `当前页面上下文=${JSON.stringify(page.data)}。`,
    docText.value ? `[上传文档：${docName.value}]\n${docText.value}` : '',
    `用户指令=${text}`
  ].join('\n')
  try {
    await sendAgentMessage(
      { systemPrompt: prompt, messages: [{ role: 'user', content: text + (docText.value ? `\n\n文档内容：\n${docText.value}` : '') }], tools: ['query_business_data', 'parse_form_fill'] },
      {
        onMessage: (delta) => { assistantText.value += delta },
        onToolCall: (_event: AgentToolCallEvent) => {},
        onToolResult: async (event: AgentToolResultEvent) => {
          const parsed = parseSessionIdFromToolResult(event.content)
          if (!parsed) return
          sessionId.value = parsed
          try {
            draft.value = await previewFormFill(parsed)
          } catch (e: unknown) {
            error.value = e instanceof Error ? e.message : '读取 AI 草稿失败'
          }
        },
        onError: (message) => { error.value = message },
        onDone: () => { loading.value = false }
      }
    )
  } catch (e: unknown) {
    error.value = e instanceof Error ? e.message : 'AI 请求失败'
    loading.value = false
  }
}
function applyDraft() {
  if (!draft.value || !context.value?.fillDraft) return
  context.value.fillDraft(draft.value)
  ElMessage.success('AI 字段已填入当前页面草稿，请检查后点击页面原有保存按钮')
}

function clearDraft() {
  draft.value = null
  sessionId.value = null
  assistantText.value = ''
}
</script>

<template>
  <el-drawer
    :model-value="isOpen"
    :title="`AI 助手 · ${title}`"
    direction="rtl"
    size="420px"
    append-to-body
    @close="closeSidebar"
  >
    <div class="ai-sidebar-body">
      <div class="ai-sidebar-context">
        <el-icon><MagicStick /></el-icon>
        <span>AI 只能读取当前页面可见上下文；保存仍由页面原有按钮完成。</span>
      </div>
      <div class="ai-sidebar-upload">
        <el-button type="primary" plain :loading="extracting" @click="pickFile">
          {{ extracting ? '读取中…' : '上传文档自动填表' }}
        </el-button>
        <span v-if="docName" class="ai-sidebar-doc">{{ docName }}（{{ docText.length }} 字）</span>
        <el-button v-if="docName" text size="small" @click="docName = ''; docText = ''">移除</el-button>
        <input
          ref="docInput"
          type="file"
          accept=".txt,.md,.csv,.docx,.xlsx,.pdf"
          hidden
          @change="onFileChange"
        />
      </div>

      <div v-if="assistantText" class="ai-sidebar-answer">{{ assistantText }}</div>
      <el-alert v-if="error" type="error" :closable="false" show-icon>{{ error }}</el-alert>

      <div v-if="draft" class="ai-sidebar-draft">
        <div class="ai-sidebar-draft-head">
          <strong>待填草稿</strong>
          <el-button text size="small" :icon="Refresh" @click="clearDraft">清空</el-button>
        </div>
        <pre>{{ JSON.stringify(draft, null, 2) }}</pre>
        <el-button v-if="canDraft" type="primary" :icon="Promotion" @click="applyDraft">
          填入当前页面草稿
        </el-button>
        <el-alert v-else type="info" :closable="false">当前页面暂时只支持读取，AI 不会改动它。</el-alert>
      </div>

      <el-input
        v-model="input"
        type="textarea"
        :rows="4"
        resize="none"
        :disabled="loading"
        placeholder="例如：查看当前页面有哪些待审批请假；把选中的姓名改成……"
        @keydown.enter.exact.prevent="send"
      />
      <el-button class="ai-sidebar-send" type="primary" :loading="loading" :disabled="!input.trim()" @click="send">
        {{ loading ? '处理中…' : '发送' }}
      </el-button>
    </div>
  </el-drawer>
</template>

<style scoped>
.ai-sidebar-body { display: flex; flex-direction: column; gap: 14px; }
.ai-sidebar-context { display: flex; gap: 8px; color: var(--el-text-color-secondary); font-size: 12px; line-height: 1.6; }
.ai-sidebar-answer { white-space: pre-wrap; padding: 10px; border-radius: 8px; background: var(--el-fill-color-light); font-size: 13px; line-height: 1.6; }
.ai-sidebar-draft { padding: 12px; border: 1px solid var(--el-color-primary-light-5); border-radius: 8px; background: var(--el-color-primary-light-9); }
.ai-sidebar-draft-head { display: flex; justify-content: space-between; align-items: center; margin-bottom: 8px; }
.ai-sidebar-draft pre { max-height: 220px; overflow: auto; white-space: pre-wrap; font-size: 12px; margin: 0 0 10px; }
.ai-sidebar-upload { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.ai-sidebar-doc { color: var(--el-text-color-secondary); font-size: 12px; max-width: 230px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.ai-sidebar-send { width: 100%; }
</style>
