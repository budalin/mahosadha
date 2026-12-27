"use client";
import { useEffect, useState } from "react";
import { useTransitionRouter, Link } from "next-view-transitions";
import { api, Document, Knowledge, IssueInput, RefData, Service } from "@/lib/api";
import { useDictation } from "./Dictation";
import { Dropdown } from "./Dropdown";
import { RichEditor } from "./RichEditor";

const blank: Document = { type: "doc", content: [{ type: "paragraph" }] };
const defaults: IssueInput = {
  title: "", description: blank, rootCause: null, resolution: null, troubleshooting: null,
  prevention: null, type: "bug", category: "backend", environment: "development",
  labels: [], serviceIds: [], relatedIds: []
};
export function IssueForm({ initial }: { initial?: Knowledge }) {
  const router = useTransitionRouter();
  const dictation = useDictation();
  const [input, setInput] = useState<IssueInput>(initial ? {
    title: initial.title, description: initial.description, rootCause: initial.rootCause,
    resolution: initial.resolution, troubleshooting: initial.troubleshooting, prevention: initial.prevention,
    type: initial.type, category: initial.category, environment: initial.environment,
    labels: initial.labels, serviceIds: initial.serviceIds, relatedIds: initial.relatedIds, version: initial.version
  } : defaults);
  const [ref, setRef] = useState<RefData>();
  const [services, setServices] = useState<Service[]>([]);
  const [error, setError] = useState(""), [saving, setSaving] = useState(false);
  useEffect(() => {
    api<RefData>("/reference-data").then(setRef).catch(e => setError(e.message));
    api<Service[]>("/microservices").then(setServices).catch(e => setError(e.message));
  }, []);
  function set<K extends keyof IssueInput>(key: K, value: IssueInput[K]) {
    setInput(previous => ({ ...previous, [key]: value }));
  }
  async function submit(e: React.FormEvent) {
    e.preventDefault();
    if (dictation.busy) return;
    setSaving(true); setError("");
    try {
      const knowledge = await api<Knowledge>(initial ? `/issues/${initial.id}` : "/issues",
        { method: initial ? "PUT" : "POST", body: JSON.stringify(input) });
      router.push(`/issues/${knowledge.id}`);
    } catch (err) { setError((err as Error).message); setSaving(false); }
  }
  const docs = [
    ["description", "Knowledge description", ""],
    ["rootCause", "Root cause", ""],
    ["resolution", "Resolution", ""],
    ["troubleshooting", "Troubleshooting steps", ""],
    ["prevention", "Preventive measures", ""]
  ] as const;
  return <form onSubmit={submit}><div className="form-layout"><div>
    <div className="form-panel"><h2>The knowledge</h2>
      <div className="field"><label htmlFor="knowledge-title">Title *</label>
        <input id="knowledge-title" required maxLength={200} value={input.title} onChange={e => set("title",e.target.value)} placeholder="e.g. Database connections exhausted after rollout" /></div>
      <div className="form-grid">
        {([["type","Knowledge type","types"],["category","Category","categories"],["environment","Environment","environments"]] as const)
          .map(([key,title,options]) => <div className="field" key={key}><label htmlFor={key}>{title}</label>
            <Dropdown id={key} label={title} options={ref?.[options] ?? []} value={input[key]}
              onChange={value => set(key, value)} /></div>)}
      </div>
    </div>
    <p className="muted" role="status">{dictation.phase === "unavailable" ?
      "Dictation unavailable. Use HTTPS or localhost and check that the local speech model is installed." :
      dictation.phase === "loading" ? "Loading the local Myanmar speech model…" :
      ""}</p>
    {docs.map(([key,title,hint]) => <section className="form-panel" key={key}>
      <h2>{title}</h2><p className="muted">{hint}</p>
      <RichEditor key={key} value={input[key]} label={title} dictation={saving ? undefined : dictation}
        issueId={initial?.id} onChange={doc => set(key,doc)} />
    </section>)}
  </div><aside><div className="form-panel"><h2>Organize</h2>
    <div className="field"><label htmlFor="labels">Labels</label><input id="labels" value={input.labels.join(", ")}
      onChange={e => set("labels",e.target.value.split(",").map(v => v.trim()))} placeholder="database, rollout" />
      <small>Separate labels with commas.</small></div>
    <div className="field"><label htmlFor="services">Related microservices</label>
      <Dropdown id="services" label="Related microservices" value={input.serviceIds}
        options={services.map(s => ({ slug: s.id, name: s.name }))}
        placeholder={services.length ? "Select services" : "No services available"}
        onChange={ids => set("serviceIds", ids)} />
      <small>You can select multiple services.</small></div>
    <div className="field"><label htmlFor="related">Related knowledge IDs</label>
      <input id="related" value={input.relatedIds.join(", ")}
        onChange={e => set("relatedIds",e.target.value.split(",").map(v => v.trim()).filter(Boolean))}
        placeholder="Paste UUIDs, separated by commas" /></div>
    {initial ? <p className="muted">Images can be added to existing issues. Version {initial.version}.</p> :
      <p className="muted">Save once before adding images.</p>}
    {error && <p role="alert" className="error">{error}</p>}
    <div className="form-actions"><button className="button primary" disabled={saving || dictation.busy} type="submit">
      {saving ? "Saving…" : initial ? "Save changes" : "Create knowledge"}</button>
      <Link className="button" href={initial ? `/issues/${initial.id}` : "/issues"}>Cancel</Link></div>
  </div></aside></div></form>;
}
