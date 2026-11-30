<script setup>
import { ref } from 'vue'
import { createKb, upload } from './api.js'

const kbName = ref('')
const kbDesc = ref('')
const createdKbId = ref('')
const kbId = ref('')
const docName = ref('')
const content = ref('')
const createResult = ref('')
const uploadResult = ref('')
const creating = ref(false)
const uploading = ref(false)

async function handleCreateKb() {
  createResult.value = ''
  if (!kbName.value.trim()) {
    createResult.value = '请填写知识库名称'
    return
  }
  creating.value = true
  try {
    const data = await createKb(kbName.value.trim(), kbDesc.value.trim())
    createdKbId.value = data.id
    kbId.value = data.id
    createResult.value = `创建成功，知识库 ID：${data.id}（已自动填入下方）`
  } catch (e) {
    createResult.value = `创建失败：${e.message}`
  } finally {
    creating.value = false
  }
}

async function handleUpload() {
  uploadResult.value = ''
  if (!kbId.value.trim() || !docName.value.trim() || !content.value.trim()) {
    uploadResult.value = '请填写知识库 ID、文档名和内容'
    return
  }
  uploading.value = true
  try {
    const data = await upload(kbId.value.trim(), docName.value.trim(), content.value)
    uploadResult.value = `上传成功，切成 ${data.chunks} 块`
  } catch (e) {
    uploadResult.value = `上传失败：${e.message}`
  } finally {
    uploading.value = false
  }
}
</script>

<template>
  <main class="page">
    <header>
      <h1>agent-lab 知识库</h1>
      <p>对应后端两个接口：建库、上传文本入库</p>
    </header>

    <section class="card">
      <h2>1. 创建知识库</h2>
      <p class="hint">POST /kb?name=...&description=...</p>
      <label>
        库名
        <input v-model="kbName" placeholder="例如：产品手册库" />
      </label>
      <label>
        描述（选填）
        <input v-model="kbDesc" placeholder="例如：客服用的产品文档" />
      </label>
      <button :disabled="creating" @click="handleCreateKb">
        {{ creating ? '处理中...' : '创建知识库' }}
      </button>
      <p v-if="createResult" class="result">{{ createResult }}</p>
    </section>

    <section class="card">
      <h2>2. 上传文本入库</h2>
      <p class="hint">POST /kb/{kbId}/upload</p>
      <label>
        知识库 ID
        <input v-model="kbId" placeholder="建库成功后自动填入，也可手动输入" />
      </label>
      <label>
        文档名
        <input v-model="docName" placeholder="例如：退货政策.txt" />
      </label>
      <label>
        内容
        <textarea v-model="content" rows="10" placeholder="粘贴纯文本内容"></textarea>
      </label>
      <button :disabled="uploading" @click="handleUpload">
        {{ uploading ? '处理中...' : '上传入库' }}
      </button>
      <p v-if="uploadResult" class="result">{{ uploadResult }}</p>
    </section>
  </main>
</template>
