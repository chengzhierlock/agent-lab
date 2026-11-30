<script setup>
import { ref, nextTick } from 'vue'
import { createKb, upload } from './api.js'

const activeView = ref('kb')
const kbName = ref('')
const kbDesc = ref('')
const kbId = ref('')
const docName = ref('')
const content = ref('')
const busy = ref(false)
const streamEl = ref(null)

const messages = ref([
  { role: 'assistant', text: '你好。先在左侧创建一个知识库，再把纯文本上传进来。目前支持两个操作：建库、上传文本。' }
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
      text: `知识库已创建。ID：${data.id}\n该 ID 已自动填入上传表单，可以直接上传文本。`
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
  messages.value.push({ role: 'user', text: `上传文档：${name}（${text.length} 字）` })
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
            <div class="field-row">
              <label class="field">
                <span>知识库 ID</span>
                <input v-model="kbId" placeholder="建库后自动填入，也可手动输入" />
              </label>
              <label class="field">
                <span>文档名</span>
                <input v-model="docName" placeholder="例如：退货政策.txt" />
              </label>
            </div>
            <label class="field">
              <span>文本内容</span>
              <textarea v-model="content" rows="5" placeholder="粘贴纯文本内容，后端会切块并向量化入库"></textarea>
            </label>
            <div class="composer-foot">
              <span class="tip">对应接口 POST /kb/{kbId}/upload</span>
              <button class="send" :disabled="busy || !kbId.trim() || !docName.trim() || !content.trim()" @click="submitUpload">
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
