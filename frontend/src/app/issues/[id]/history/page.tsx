"use client";
import { use, useEffect, useState } from "react";
import { Link } from "next-view-transitions";
import { api } from "@/lib/api";
type Revision = { version: number; actorId: string; action: string; createdAt: string };
export default function History({ params }: { params: Promise<{ id: string }> }) {
  const { id } = use(params), [history, setHistory] = useState<Revision[]>([]);
  useEffect(() => { api<Revision[]>(`/issues/${id}/revisions`).then(setHistory).catch(() => {}); }, [id]);
  return <><Link href={`/issues/${id}`} className="text-link">← Back to knowledge</Link>
    <p className="eyebrow">Record history</p><h1>Change history</h1>
    {history.map(item => <div className="comment" key={`${item.version}-${item.action}`}>
      <strong>{item.action}</strong> · Version {item.version}<p className="muted">{new Date(item.createdAt).toLocaleString()} · {item.actorId}</p>
    </div>)}</>;
}
