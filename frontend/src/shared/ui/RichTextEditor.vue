<template>
  <div class="tiptap-wrapper" :class="{ 'is-disabled': disabled }">
    <div v-if="editor" class="tiptap-toolbar" role="toolbar">
      <button
        type="button"
        class="toolbar-btn"
        :class="{ 'is-active': editor.isActive('heading', { level: 2 }) }"
        :disabled="disabled"
        :title="t('threadsUi.editor.heading')"
        @click="editor.chain().focus().toggleHeading({ level: 2 }).run()"
      >
        H
      </button>
      <span class="toolbar-sep" />
      <button
        type="button"
        class="toolbar-btn"
        :class="{ 'is-active': editor.isActive('bold') }"
        :disabled="disabled"
        :title="t('threadsUi.editor.bold')"
        @click="editor.chain().focus().toggleBold().run()"
      >
        <strong>B</strong>
      </button>
      <button
        type="button"
        class="toolbar-btn"
        :class="{ 'is-active': editor.isActive('italic') }"
        :disabled="disabled"
        :title="t('threadsUi.editor.italic')"
        @click="editor.chain().focus().toggleItalic().run()"
      >
        <em>I</em>
      </button>
      <button
        type="button"
        class="toolbar-btn"
        :class="{ 'is-active': editor.isActive('link') }"
        :disabled="disabled"
        :title="t('threadsUi.editor.link')"
        @click="setLink"
      >
        {{ t('threadsUi.editor.linkButton') }}
      </button>
      <span class="toolbar-sep" />
      <button
        type="button"
        class="toolbar-btn"
        :class="{ 'is-active': editor.isActive('bulletList') }"
        :disabled="disabled"
        :title="t('threadsUi.editor.bulletList')"
        @click="editor.chain().focus().toggleBulletList().run()"
      >
        {{ t('threadsUi.editor.bulletListButton') }}
      </button>
      <button
        type="button"
        class="toolbar-btn"
        :class="{ 'is-active': editor.isActive('orderedList') }"
        :disabled="disabled"
        :title="t('threadsUi.editor.numberedList')"
        @click="editor.chain().focus().toggleOrderedList().run()"
      >
        {{ t('threadsUi.editor.numberedListButton') }}
      </button>
      <span class="toolbar-sep" />
      <button
        type="button"
        class="toolbar-btn"
        :class="{ 'is-active': editor.isActive('blockquote') }"
        :disabled="disabled"
        :title="t('threadsUi.editor.quote')"
        @click="editor.chain().focus().toggleBlockquote().run()"
      >
        “ ”
      </button>
      <button
        type="button"
        class="toolbar-btn"
        :disabled="disabled || !editor.can().undo()"
        :title="t('threadsUi.editor.undo')"
        @click="editor.chain().focus().undo().run()"
      >
        ↺
      </button>
      <button
        type="button"
        class="toolbar-btn"
        :disabled="disabled || !editor.can().redo()"
        :title="t('threadsUi.editor.redo')"
        @click="editor.chain().focus().redo().run()"
      >
        ↻
      </button>
    </div>
    <editor-content :editor="editor" class="tiptap-content" />
  </div>
</template>

<script setup>
import { watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { useEditor, EditorContent } from '@tiptap/vue-3'
import { createEditorExtensions } from '@/shared/ui/editorExtensions.js'
import { sanitizeHtml } from '@/shared/utils/html.js'

const props = defineProps({
  modelValue: {
    type: String,
    default: '',
  },
  disabled: {
    type: Boolean,
    default: false,
  },
  placeholder: {
    type: String,
    default: '',
  },
})
const emit = defineEmits(['update:modelValue'])

const { t } = useI18n()

const editor = useEditor({
  content: props.modelValue || '',
  editable: !props.disabled,
  extensions: createEditorExtensions(props.placeholder),
  editorProps: {
    attributes: {
      class: 'tiptap-editor rich-content',
    },
  },
  onUpdate: ({ editor: instance }) => {
    const html = instance.isEmpty ? '' : sanitizeHtml(instance.getHTML())
    emit('update:modelValue', html)
  },
})

watch(
  () => props.modelValue,
  (value) => {
    if (!editor.value) return
    const current = editor.value.isEmpty ? '' : editor.value.getHTML()
    if ((value || '') !== current) {
      editor.value.commands.setContent(value || '', { emitUpdate: false })
    }
  }
)

watch(
  () => props.disabled,
  (disabled) => {
    editor.value?.setEditable(!disabled)
  }
)

const isSafeUrl = (url) => {
  try {
    const parsed = new URL(url, window.location.origin)
    return parsed.protocol === 'http:' || parsed.protocol === 'https:'
  } catch {
    return false
  }
}

const setLink = () => {
  if (!editor.value || props.disabled) return

  const previousUrl = editor.value.getAttributes('link').href
  const url = window.prompt('URL', previousUrl || 'https://')

  if (url === null) return

  if (url === '') {
    editor.value.chain().focus().extendMarkRange('link').unsetLink().run()
    return
  }

  if (!isSafeUrl(url)) {
    window.alert(t('threadsUi.editor.unsafeLink'))
    return
  }

  editor.value.chain().focus().extendMarkRange('link').setLink({ href: url }).run()
}
</script>

<style scoped>
.tiptap-wrapper {
  border: 1px solid #ced4da;
  border-radius: 6px;
  background: #fff;
  overflow: hidden;
}

.tiptap-wrapper.is-disabled {
  opacity: 0.7;
  background: #f8f9fa;
}

.tiptap-toolbar {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
  align-items: center;
  padding: 6px 8px;
  border-bottom: 1px solid #e9ecef;
  background: #f8f9fa;
}

.toolbar-btn {
  border: 1px solid transparent;
  background: transparent;
  border-radius: 4px;
  padding: 4px 8px;
  font-size: 0.85rem;
  line-height: 1.2;
  cursor: pointer;
  color: #333;
}

.toolbar-btn:hover:not(:disabled) {
  background: #e9ecef;
}

.toolbar-btn.is-active {
  background: #dee2e6;
  border-color: #ced4da;
}

.toolbar-btn:disabled {
  opacity: 0.45;
  cursor: not-allowed;
}

.toolbar-sep {
  width: 1px;
  height: 18px;
  background: #ced4da;
  margin: 0 2px;
}

.tiptap-content :deep(.tiptap-editor) {
  min-height: 180px;
  padding: 12px 14px;
  outline: none;
}

.tiptap-content :deep(.tiptap-editor p.is-editor-empty:first-child::before) {
  color: #adb5bd;
  content: attr(data-placeholder);
  float: left;
  height: 0;
  pointer-events: none;
}
</style>
