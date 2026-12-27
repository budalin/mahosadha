"use client";
import { use, useEffect, useState } from "react";
import { IssueForm } from "@/components/IssueForm";
import { api, Knowledge } from "@/lib/api";
export default function EditIssue({ params }: { params: Promise<{ id: string }> }) {
  const { id } = use(params), [knowledge, setIssue] = useState<Knowledge>(), [error, setError] = useState("");
  useEffect(() => { api<Knowledge>(`/issues/${id}`).then(setIssue).catch(e => setError(e.message)); }, [id]);
  return <><p className="eyebrow">Update the shared memory</p><h1>Edit this entry</h1>
    {error && <p role="alert" className="error">{error}</p>}
    {knowledge ? <IssueForm initial={knowledge} /> : <p className="muted">Loading…</p>}</>;
}
