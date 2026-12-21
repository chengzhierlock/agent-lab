<script setup>
import { ref, nextTick } from 'vue'
import { createKb, upload, uploadFile } from './api.js'

const activeView = ref('kb')
const kbName = ref('')
const kbDesc = ref('')
const kbId = ref('')
const docName = ref('')
const content = ref('')
const busy = ref(false)
const streamEl = ref(null)

// 上传区两种模式：文件（走后端 Tika 解析）/ 纯文本（原接口）
const uploadMode = ref('file')
const selectedFile = ref(null)
const fileInput = ref(null)
const ALLOWED_EXT = ['txt', 'md', 'markdown', 'pdf']
const MAX_FILE_BYTES = 20 * 1024 * 1024

const messages = ref([
  { role: 'assistant', text: '你好。先在左侧创建一个知识库，再上传文档或粘贴纯文本。支持 .txt / .md / .markdown / .pdf。' }
])

async function scrollToBottom() {
  await nextTick()
  if (streamEl.value) streamEl.value.scrollTop = streamEl.value.scrollHeight
}

async function submitKb() {
  if (busy.value || !kbName.value.trim()) return
  const name = kbName.value.trim()
  const desc = kbDesc.value.trim()
  messages.value.push({ role: 'user', text: `创建知识库：${name}` })
  kbName.value = ''
  kbDesc.value = ''
  busy.value = true
  await scrollToBottom()
  try {
    const data = await createKb(name, desc)
    kbId.value = data.id
    messages.value.push({
      role: 'assistant',
      kind: 'ok',
      text: `知识库已创建。ID：${data.id}\n该 ID 已自动填入上传区，可以直接上传文档。`
    })
  } catch (e) {
    messages.value.push({ role: 'assistant', kind: 'error', text: `创建失败：${e.message}` })
  } finally {
    busy.value = false
    await scrollToBottom()
  }
}

async function submitUpload() {
  if (busy.value || !kbId.value.trim() || !docName.value.trim() || !content.value.trim()) return
  const id = kbId.value.trim()
  const name = docName.value.trim()
  const text = content.value
  messages.value.push({ role: 'user', text: `上传文本：${name}（${text.length} 字）` })
  docName.value = ''
  content.value = ''
  busy.value = true
  await scrollToBottom()
  try {
    const data = await upload(id, name, text)
    messages.value.push({
      role: 'assistant',
      kind: 'ok',
      text: `上传完成。文档已切分为 ${data.chunks} 块，向量已写入数据库。`
    })
  } catch (e) {
    messages.value.push({ role: 'assistant', kind: 'error', text: `上传失败：${e.message}` })
  } finally {
    busy.value = false
    await scrollToBottom()
  }
}

function pickFile(event) {
  const file = event.target.files?.[0]
  event.target.value = ''  // 允许重复选同一个文件
  if (!file) return
  const ext = file.name.split('.').pop()?.toLowerCase() || ''
  if (!ALLOWED_EXT.includes(ext)) {
    messages.value.push({ role: 'assistant', kind: 'error', text: `不支持的文件类型 .${ext}，请选择 txt / md / markdown / pdf。` })
    scrollToBottom()
    return
  }
  if (file.size > MAX_FILE_BYTES) {
    messages.value.push({ role: 'assistant', kind: 'error', text: `文件 ${(file.size / 1024 / 1024).toFixed(1)}MB，超过 20MB 上限。` })
    scrollToBottom()
    return
  }
  selectedFile.value = file
}

function clearFile() {
  selectedFile.value = null
}

async function submitFile() {
  if (busy.value || !kbId.value.trim() || !selectedFile.value) return
  const id = kbId.value.trim()
  const file = selectedFile.value
  messages.value.push({ role: 'user', text: `上传文件：${file.name}（${(file.size / 1024).toFixed(0)} KB）` })
  busy.value = true
  await scrollToBottom()
  try {
    const data = await uploadFile(id, file)
    selectedFile.value = null
    messages.value.push({
      role: 'assistant',
      kind: 'ok',
      text: `上传完成。探测类型 ${data.mimeType}，解析为纯文本后切成 ${data.chunks} 块，向量已写入数据库。`
    })
  } catch (e) {
    messages.value.push({ role: 'assistant', kind: 'error', text: `上传失败：${e.message}` })
  } finally {
    busy.value = false
    await scrollToBottom()
  }
}
</script>

<template>
  <div class="app">
    <aside class="sidebar">
      <div class="brand">
        <span class="brand-mark">
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
            <path d="M4 17V7a1 1 0 0 1 1-1h4l2 3h8a1 1 0 0 1 1 1v7a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1z"/>
          </svg>
        </span>
        <span class="brand-name">agent-lab</span>
      </div>

      <nav class="nav">
        <button
          class="nav-item"
          :class="{ active: activeView === 'kb' }"
          @click="activeView = 'kb'"
        >
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
            <ellipse cx="12" cy="5" rx="8" ry="3"/>
            <path d="M4 5v6c0 1.7 3.6 3 8 3s8-1.3 8-3V5"/>
            <path d="M4 11v6c0 1.7 3.6 3 8 3s8-1.3 8-3v-6"/>
          </svg>
          <span>创建知识库</span>
        </button>
        <button
          class="nav-item"
          :class="{ active: activeView === 'upload' }"
          @click="activeView = 'upload'"
        >
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
            <path d="M12 16V4M7 9l5-5 5 5"/>
            <path d="M4 16v3a1 1 0 0 0 1 1h14a1 1 0 0 0 1-1v-3"/>
          </svg>
          <span>上传文档</span>
        </button>
      </nav>

      <div class="sidebar-foot">
        <p class="foot-title">当前后端接口</p>
        <code>POST /kb</code>
        <code>POST /kb/{kbId}/upload</code>
        <code>POST /kb/{kbId}/upload-file</code>
      </div>
    </aside>

    <main class="main">
      <header class="topbar">
        <h1>{{ activeView === 'kb' ? '创建知识库' : '上传文档' }}</h1>
        <span class="badge"><i></i> localhost:8090</span>
      </header>

      <div class="stream" ref="streamEl">
        <div v-for="(m, i) in messages" :key="i" class="row" :class="m.role">
          <div class="avatar">
            <svg v-if="m.role === 'assistant'" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
              <path d="M4 17V7a1 1 0 0 1 1-1h4l2 3h8a1 1 0 0 1 1 1v7a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1z"/>
            </svg>
            <span v-else>U</span>
          </div>
          <div class="bubble" :class="m.kind">
            <span class="bubble-label">{{ m.role === 'assistant' ? 'agent-lab' : '你' }}</span>
            <p>{{ m.text }}</p>
          </div>
        </div>
      </div>

      <div class="composer-wrap">
        <div class="composer">
          <div v-if="activeView === 'kb'" class="form">
            <div class="field-row">
              <label class="field">
                <span>库名</span>
                <input v-model="kbName" placeholder="例如：产品手册库" @keyup.enter="submitKb" />
              </label>
              <label class="field">
                <span>描述（选填）</span>
                <input v-model="kbDesc" placeholder="例如：客服用的产品文档" @keyup.enter="submitKb" />
              </label>
            </div>
            <div class="composer-foot">
              <span class="tip">对应接口 POST /kb</span>
              <button class="send" :disabled="busy || !kbName.trim()" @click="submitKb">
                {{ busy ? '处理中…' : '创建' }}
                <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                  <path d="M5 12h14M13 6l6 6-6 6"/>
                </svg>
              </button>
            </div>
          </div>

          <div v-else class="form">
            <label class="field">
              <span>知识库 ID</span>
              <input v-model="kbId" placeholder="建库后自动填入，也可手动输入" />
            </label>

            <div class="mode-switch">
              <button :class="{ active: uploadMode === 'file' }" @click="uploadMode = 'file'">上传文件</button>
              <button :class="{ active: uploadMode === 'text' }" @click="uploadMode = 'text'">粘贴文本</button>
            </div>

            <div v-if="uploadMode === 'file'" class="file-zone">
              <input ref="fileInput" type="file" accept=".txt,.md,.markdown,.pdf" class="file-input" @change="pickFile" />
              <button class="file-button" :disabled="busy" @click="fileInput?.click()">
                <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
                  <path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"/>
                  <path d="M14 2v6h6"/>
                </svg>
                选择文件
              </button>
              <div v-if="selectedFile" class="file-picked">
                <span class="file-name">{{ selectedFile.name }}</span>
                <span class="file-size">{{ (selectedFile.size / 1024).toFixed(0) }} KB</span>
                <button class="file-clear" :disabled="busy" @click="clearFile" aria-label="移除文件">×</button>
              </div>
              <span v-else class="file-hint">支持 .txt / .md / .markdown / .pdf，单文件不超过 20MB。后端按字节探测真实类型。</span>
            </div>

            <div v-else class="text-zone">
              <label class="field">
                <span>文档名</span>
                <input v-model="docName" placeholder="例如：退货政策.txt" />
              </label>
              <label class="field">
                <span>文本内容</span>
                <textarea v-model="content" rows="5" placeholder="粘贴纯文本内容，后端会切块并向量化入库"></textarea>
              </label>
            </div>

            <div class="composer-foot">
              <span class="tip">{{ uploadMode === 'file' ? '对应接口 POST /kb/{kbId}/upload-file' : '对应接口 POST /kb/{kbId}/upload' }}</span>
              <button
                v-if="uploadMode === 'file'"
                class="send"
                :disabled="busy || !kbId.trim() || !selectedFile"
                @click="submitFile"
              >
                {{ busy ? '处理中…' : '上传文件' }}
                <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                  <path d="M5 12h14M13 6l6 6-6 6"/>
                </svg>
              </button>
              <button
                v-else
                class="send"
                :disabled="busy || !kbId.trim() || !docName.trim() || !content.trim()"
                @click="submitUpload"
              >
                {{ busy ? '处理中…' : '上传' }}
                <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                  <path d="M5 12h14M13 6l6 6-6 6"/>
                </svg>
              </button>
            </div>
          </div>
        </div>
        <p class="disclaimer">仅提供后端已实现的接口，返回结果来自真实请求。</p>
      </div>
    </main>
  </div>
</template>
