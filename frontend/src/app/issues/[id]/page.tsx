"use client";
import { use, useCallback, useEffect, useState } from "react";
import { Link } from "next-view-transitions";
import { api, Document, Knowledge, Service, User } from "@/lib/api";
import { RichEditor } from "@/components/RichEditor";

type Comment = { id: string; body: string; authorId: string; authorName: string; createdAt: string };
export default function IssueDetail({ params }: { params: Promise<{ id: string }> }) {
  const { id } = use(params);
  const [knowledge, setIssue] = useState<Knowledge>(), [me, setMe] = useState<User>();
  const [services, setServices] = useState<Service[]>([]), [comments, setComments] = useState<Comment[]>([]);
  const [body, setBody] = useState(""), [error, setError] = useState("");
  const refresh = useCallback(async () => {
    try {
      const [current, serviceList, commentList] = await Promise.all([
        api<Knowledge>(`/issues/${id}`), api<Service[]>("/microservices"), api<Comment[]>(`/issues/${id}/comments`)]);
      setIssue(current); setServices(serviceList); setComments(commentList);
    } catch (e) { setError((e as Error).message); }
  }, [id]);
  useEffect(() => {
    refresh(); api<User>("/me").then(setMe).catch(() => {});
    api<void>(`/issues/${id}/views`, { method: "POST" }).catch(() => {});
    // The daily view insertion is idempotent on the server.
  }, [id, refresh]);
  async function mutate(path: string, method = "POST", payload?: object) {
    try {
      await api(`/issues/${id}${path}`, { method, body: payload ? JSON.stringify(payload) : undefined });
      await refresh();
    } catch (e) { setError((e as Error).message); }
  }
  if (!knowledge) return <p role="status" className="muted">{error || "Loading knowledge…"}</p>;
  const canEdit = me?.role === "ADMIN" || me?.id === knowledge.creatorId;
  const sections: [string, Document | null][] = [
    ["Description", knowledge.description], ["Root cause analysis", knowledge.rootCause],
    ["Resolution", knowledge.resolution], ["Troubleshooting steps", knowledge.troubleshooting],
    ["Preventive measures", knowledge.prevention]
  ];
  return <><Link href="/issues" className="text-link">← All issues</Link>
    <div className="page-head" style={{ marginTop: 24 }}><div><div className="card-meta">
      <span className="pill">{knowledge.type}</span><span>{knowledge.category}</span><span>{knowledge.environment}</span>
      {knowledge.status === "ARCHIVED" && <span className="pill amber">Archived</span>}</div>
      <h1>{knowledge.title}</h1><p className="muted">Updated {new Date(knowledge.updatedAt).toLocaleDateString()} · Version {knowledge.version}</p>
    </div>{canEdit && <Link className="button" href={`/issues/${id}/edit`}>Edit knowledge</Link>}</div>
    {error && <p role="alert" className="error">{error}</p>}
    <div className="detail-layout"><article>
      {sections.map(([title, value]) => value && <section className="detail-section" key={title}>
        <h2>{title}</h2><RichEditor key={`${title}-${knowledge.version}`} readOnly value={value} onChange={() => {}} />
      </section>)}
      <hr className="divider" />
      <div className="form-actions"><button className="button" disabled={knowledge.status !== "ACTIVE"}
        onClick={() => mutate("/like",knowledge.liked ? "DELETE" : "PUT")}>
          {knowledge.liked ? "♥ Liked" : "♡ Helpful"} · {knowledge.likes}</button>
        <span className="muted">{knowledge.commentCount} comments</span></div>
      <section className="detail-section"><h2>Discussion</h2>
        {comments.length ? comments.map(comment => <div className="comment" key={comment.id}>
          <strong>{comment.authorName}</strong><span className="muted"> · {new Date(comment.createdAt).toLocaleString()}</span>
          <p>{comment.body}</p>{(me?.id === comment.authorId || me?.role === "ADMIN") &&
            <><button className="text-link" onClick={() => {
              const edited = window.prompt("Edit comment", comment.body);
              if (edited && edited.trim() && edited !== comment.body) mutate(`/comments/${comment.id}`,"PATCH",{body: edited});
            }}>Edit</button>{" · "}<button className="text-link"
              onClick={() => mutate(`/comments/${comment.id}`,"DELETE")}>Remove comment</button></>}
        </div>) : <p className="muted">No comments yet.</p>}
        {knowledge.status === "ACTIVE" && <form onSubmit={e => { e.preventDefault(); if (body.trim()) {
          mutate("/comments","POST",{ body }).then(() => setBody(""));
        } }}><div className="field"><label htmlFor="comment">Add a note</label>
          <textarea id="comment" maxLength={5000} value={body} onChange={e => setBody(e.target.value)} /></div>
          <button className="button primary" type="submit">Post comment</button></form>}
      </section>
    </article><aside className="detail-aside">
      <p><strong>Related services</strong>{services.filter(s => knowledge.serviceIds.includes(s.id)).map(s =>
        <Link key={s.id} className="text-link" style={{ display: "block", margin: "8px 0" }} href={`/services/${s.id}`}>{s.name} →</Link>)}
        {!knowledge.serviceIds.length && <span className="muted">None linked</span>}</p>
      <p><strong>Labels</strong>{knowledge.labels.map(label => <span className="pill" key={label} style={{ margin: "2px" }}>{label}</span>)}</p>
      <p><strong>Related knowledge</strong>{knowledge.relatedIds.map(related => <Link key={related} className="text-link"
        style={{ display: "block", margin: "8px 0" }} href={`/issues/${related}`}>{related.slice(0, 8)} →</Link>)}</p>
      <p><strong>Record</strong><Link className="text-link" href={`/issues/${id}/history`}>View change history →</Link></p>
      {canEdit && <div><strong className="eyebrow">Manage</strong><button className="button danger"
        onClick={() => mutate(knowledge.status === "ACTIVE" ? "/archive" : "/restore")}>
          {knowledge.status === "ACTIVE" ? "Archive knowledge" : "Restore knowledge"}</button></div>}
    </aside></div>
  </>;
}
