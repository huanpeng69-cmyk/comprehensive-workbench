import { get, post, buildHeaders } from './http'

/**
 * 表单代填前端 API（ADR-M016）。
 *
 * 闭环：智能体在 /agent 流式循环里调 parse_form_fill 工具 -> 工具返回文本含 sessionId
 * -> 前端解析 -> 用户确认 -> applyFormFill 落库（服务端走既有守卫）。
 */

/** apply 请求：sessionId（一次性）+ 业务类型 + 目标记录 id。 */
/** apply 请求：sessionId（一次性）+ 业务类型 + 目标记录 id（string；工资 recordId=${month}-，其它为数值型 id 的字符串形式）。 */

/** 读取当前用户自己创建的暂存字段，不消费 session；供 AI 侧栏填入本地页面草稿。 */
export function previewFormFill(sessionId: string): Promise<Record<string, unknown>> {
  return post<Record<string, unknown>>('/api/ai/form-fill/preview', { sessionId })
}
export interface FormFillApplyRequest {
  sessionId: string
  bizType: string
  bizId: string
}

/** 提交一次代填：把解析阶段暂存的值应用到目标业务记录。 */
export function applyFormFill(payload: FormFillApplyRequest): Promise<unknown> {
  return post<unknown>('/api/ai/form-fill/apply', payload)
}

/** 已注册的可代填表单类型。 */
export function listFormFillBizTypes(): Promise<string[]> {
  return get<string[]>('/api/ai/form-fill/biz-types')
}

/** 某表单类型的可填字段白名单（schema），供前端构造 user 消息时带给模型。 */
export interface FieldSpecDto {
  field: string
  type: string
  required: boolean
  maxLength: number
  label: string
}

export function listFormFillFields(bizType: string): Promise<FieldSpecDto[]> {
  return get<FieldSpecDto[]>(`/api/ai/form-fill/fields?bizType=${encodeURIComponent(bizType)}`)
}

/** 文档提取结果。 */
export interface ExtractedDocument {
  text: string
  fileName: string
  format: string
  charCount: number
}

/** 解析上传响应体，失败时抛出可读错误。 */
function readExtractResponse(
  status: number,
  body: { code: string; message: string; data: ExtractedDocument } | null
): ExtractedDocument {
  if (body === null) {
    throw new Error(`文档提取失败（HTTP ${status}）`)
  }
  if (body.code !== '0') {
    throw new Error(body.message || '文档提取失败')
  }
  return body.data
}

/**
 * 上传并提取文档正文。
 *
 * Content-Type 覆盖为空串，让浏览器自动生成带 boundary 的 multipart 头；
 * 否则 buildHeaders 里硬编码的 application/json 会让服务端解析不出文件。
 */
export async function extractDocument(file: File): Promise<ExtractedDocument> {
  const form = new FormData()
  form.append('file', file)
  // multipart：必须让浏览器自己生成带 boundary 的 Content-Type。
  // buildHeaders 会硬编码 application/json（或空串），两者都会让 Spring 判定
  // 「not a multipart request」→ 500。故取出鉴权头后删掉 Content-Type。
  const headers = buildHeaders()
  delete (headers as Record<string, string>)['Content-Type']
  const res = await fetch('/api/ai/form-fill/extract', {
    method: 'POST',
    headers,
    body: form
  })
  const body = (await res.json().catch(() => null)) as
    | { code: string; message: string; data: ExtractedDocument }
    | null
  return readExtractResponse(res.status, body)
}

/** 从 tool_result 文本里解析 sessionId；无标记返回 null。 */
export function parseSessionIdFromToolResult(content: string): string | null {
  const m = /sessionId=([A-Za-z0-9_-]+)/.exec(content || '')
  return m ? m[1] : null
}