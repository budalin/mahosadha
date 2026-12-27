"use client";
import { use, useEffect, useState } from "react";
import { Link } from "next-view-transitions";
import { IssueCard } from "@/components/IssueCard";
import { api, IssueCard as Card, Service, User } from "@/lib/api";
export default function ServiceDetail({ params }: { params: Promise<{ id: string }> }) {
  const { id } = use(params);
  const [service, setService] = useState<Service>(), [issues, setIssues] = useState<Card[]>([]);
  const [me, setMe] = useState<User>(), [error, setError] = useState("");
  useEffect(() => {
    api<Service>(`/microservices/${id}`).then(setService).catch(() => {});
    api<{ items: Card[] }>(`/issues?serviceId=${id}`).then(result => setIssues(result.items)).catch(() => {});
    api<User>("/me").then(setMe).catch(() => {});
  }, [id]);
  async function save(e: React.FormEvent) {
    e.preventDefault();
    try {
      await api(`/microservices/${id}`, { method: "PATCH", body: JSON.stringify(service) });
      setError(""); setService(await api<Service>(`/microservices/${id}`));
    } catch (e) { setError((e as Error).message); }
  }
  return <><Link href="/services" className="text-link">← All services</Link>
    <p className="eyebrow" style={{ marginTop: 30 }}>Service</p><h1>{service?.name || "Loading…"}</h1>
    <p className="lead">{service?.description}</p>
    {service && <div className="form-panel"><p><strong>Owner:</strong> {service.ownerTeam || "Unassigned"}</p>
      <p><strong>Stack:</strong> {service.technologyStack || "Not recorded"}</p>
      <p><strong>Environments:</strong> {service.environmentDetails || "Not recorded"}</p>
      {service.repositoryUrl && <p><a className="text-link" href={service.repositoryUrl} rel="noopener noreferrer">Repository ↗</a></p>}
      {service.documentationUrl && <p><a className="text-link" href={service.documentationUrl} rel="noopener noreferrer">Documentation ↗</a></p>}</div>}
    {me?.role === "ADMIN" && service && <form className="form-panel" onSubmit={save}>
      <h2>Update service</h2>
      {([["name","Name"],["description","Description"],["ownerTeam","Owner or team"],
        ["repositoryUrl","Repository URL"],["documentationUrl","Documentation URL"],
        ["technologyStack","Technology stack"],["environmentDetails","Environment details"]] as const).map(([key,label]) =>
        <div className="field" key={key}><label htmlFor={key}>{label}</label>
          <input id={key} type={key.endsWith("Url") ? "url" : "text"}
            value={service[key] ?? ""} onChange={e => setService(current => current && ({...current,[key]:e.target.value}))} /></div>)}
      {error && <p role="alert" className="error">{error}</p>}
      <button className="button primary">Save service</button>
    </form>}
    <div className="section-head"><h2>Related issues</h2></div>
    {issues.length ? <div className="card-grid">{issues.map(knowledge => <IssueCard key={knowledge.id} knowledge={knowledge} />)}</div> :
      <div className="empty">No issues linked to this service yet.</div>}
  </>;
}
