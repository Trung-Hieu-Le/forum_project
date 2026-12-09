import StarterKit from '@tiptap/starter-kit'
import Placeholder from '@tiptap/extension-placeholder'

/**
 * The editor's extensions. Whatever the editor can produce must survive `sanitizeHtml`
 * (see utils/html.js), otherwise a saved post silently loses formatting. So everything the
 * sanitizer does not allow (inline code, code blocks, horizontal rules) is switched off here.
 * StarterKit 3 already bundles Link and Underline: configure them here, never register them twice.
 */
export function createEditorExtensions(placeholder = '') {
  return [
    StarterKit.configure({
      heading: { levels: [2, 3] },
      code: false,
      codeBlock: false,
      horizontalRule: false,
      link: {
        openOnClick: false,
        protocols: ['http', 'https'],
        HTMLAttributes: { rel: 'noopener noreferrer', target: '_blank' },
      },
    }),
    Placeholder.configure({ placeholder }),
  ]
}
