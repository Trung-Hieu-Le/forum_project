import { describe, it, expect } from 'vitest'
import { Editor } from '@tiptap/core'
import { createEditorExtensions } from '@/shared/ui/editorExtensions.js'
import { sanitizeHtml } from '@/shared/utils/html.js'

const SAMPLE = `
  <h2>Title</h2><h3>Sub</h3>
  <p><strong>b</strong> <em>i</em> <u>u</u> <s>s</s> <a href="https://example.com">link</a></p>
  <ul><li><p>one</p></li></ul><ol><li><p>two</p></li></ol>
  <blockquote><p>quote</p></blockquote>
  <pre><code>code block</code></pre><p><code>inline</code></p><hr>
`

describe('rich text editor vs sanitizer', () => {
  it('produces nothing the sanitizer would strip', () => {
    const editor = new Editor({ extensions: createEditorExtensions(), content: SAMPLE })
    const html = editor.getHTML()
    const tags = (s) => [...s.matchAll(/<\/?([a-z0-9]+)/g)].map((m) => m[1]).sort()
    expect(tags(sanitizeHtml(html))).toEqual(tags(html))
    expect(html).not.toMatch(/<(code|pre|hr)/)
    editor.destroy()
  })

  it('registers each extension once (no duplicate Link)', () => {
    const editor = new Editor({ extensions: createEditorExtensions() })
    const all = editor.extensionManager.extensions.map((e) => e.name)
    expect(all.filter((n) => n === 'link')).toHaveLength(1)
    editor.destroy()
  })
})
