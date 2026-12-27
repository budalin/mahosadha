"use client";
import { useEditor, EditorContent, JSONContent } from "@tiptap/react";
import StarterKit from "@tiptap/starter-kit";
import Link from "@tiptap/extension-link";
import Image from "@tiptap/extension-image";
import TaskList from "@tiptap/extension-task-list";
import TaskItem from "@tiptap/extension-task-item";
import Table from "@tiptap/extension-table";
import TableRow from "@tiptap/extension-table-row";
import TableCell from "@tiptap/extension-table-cell";
import TableHeader from "@tiptap/extension-table-header";
import CodeBlockLowlight from "@tiptap/extension-code-block-lowlight";
import { createLowlight, common } from "lowlight";
import { api, Document } from "@/lib/api";
import { Dictation, type useDictation } from "./Dictation";

const lowlight = createLowlight(common);
const extensions = [
  StarterKit.configure({ codeBlock: false }), CodeBlockLowlight.configure({ lowlight }),
  Link.configure({ openOnClick: false, validate: href => /^https?:\/\//i.test(href) }),
  Image.configure({ allowBase64: false }), TaskList, TaskItem.configure({ nested: true }),
  Table.configure({ resizable: false }), TableRow, TableHeader, TableCell
];
const blank = { type: "doc", content: [{ type: "paragraph" }] };
export function RichEditor({ value, onChange, issueId, readOnly = false, dictation, label }: {
  value: Document | null; onChange: (doc: Document) => void; issueId?: string; readOnly?: boolean;
  dictation?: ReturnType<typeof useDictation>; label?: string;
}) {
  const editor = useEditor({
    extensions, content: (value || blank) as JSONContent, immediatelyRender: false,
    editable: !readOnly,
    onUpdate: ({ editor }) => onChange(editor.getJSON() as Document),
    editorProps: { attributes: { "aria-label": label || "Rich text content" } }
  }, [issueId]);
  if (!editor) return <div className="empty">Loading editor…</div>;
  const instance = editor;
  function link() {
    const href = window.prompt("Enter an HTTPS link");
    if (href && /^https?:\/\//i.test(href)) instance.chain().focus().setLink({ href }).run();
  }
  async function image(file?: File) {
    if (!file || !issueId) return;
    try {
      const body = new FormData(); body.append("file", file);
      const uploaded = await api<{ url: string }>(`/issues/${issueId}/images`, { method: "POST", body });
      instance.chain().focus().setImage({ src: uploaded.url }).run();
    } catch (e) { alert((e as Error).message); }
  }
  return <div className={readOnly ? "editor-content rich-content" : "editor-content"}>{!readOnly && <div className="editor-toolbar" role="toolbar" aria-label="Formatting">
    {dictation && label && <Dictation controller={dictation} field={label} editor={editor} />}
    {([
      ["H2", () => editor.chain().focus().toggleHeading({ level: 2 }).run()],
      ["H3", () => editor.chain().focus().toggleHeading({ level: 3 }).run()],
      ["Bold", () => editor.chain().focus().toggleBold().run()],
      ["Italic", () => editor.chain().focus().toggleItalic().run()],
      ["Code", () => editor.chain().focus().toggleCode().run()],
      ["Code block", () => editor.chain().focus().toggleCodeBlock().run()],
      ["Bullets", () => editor.chain().focus().toggleBulletList().run()],
      ["Numbers", () => editor.chain().focus().toggleOrderedList().run()],
      ["Checklist", () => editor.chain().focus().toggleTaskList().run()],
      ["Quote", () => editor.chain().focus().toggleBlockquote().run()],
      ["Table", () => editor.chain().focus().insertTable({ rows: 3, cols: 3 }).run()],
      ["Link", link]
    ] as [string, () => void][]).map(([label, action]) =>
      <button key={label} type="button" onClick={action} aria-label={label}>{label}</button>)}
    {issueId && <label className="button" style={{ fontSize: 12, padding: "5px 9px" }}>Image
      <input aria-label="Upload image" type="file" accept="image/png,image/jpeg" hidden onChange={e => image(e.target.files?.[0])} /></label>}
  </div>}<EditorContent editor={editor} /></div>;
}
