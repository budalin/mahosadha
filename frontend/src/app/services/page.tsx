"use client";
import { useEffect, useState } from "react";
import { Link } from "next-view-transitions";
import { api, Service, User } from "@/lib/api";
export default function Services() {
  const [items, setItems] = useState<Service[]>([]), [me, setMe] = useState<User>();
  const [draft, setDraft] = useState({ name: "", description: "", ownerTeam: "", repositoryUrl: "",
    documentationUrl: "", technologyStack: "", environmentDetails: "" });
  const [error, setError] = useState("");
  useEffect(() => { api<Service[]>("/microservices").then(setItems).catch(e => setError(e.message));
    api<User>("/me").then(setMe).catch(() => {}); }, []);
  async function add(e: React.FormEvent) {
    e.preventDefault();
    try {
      await api("/microservices", { method: "POST", body: JSON.stringify(draft) });
      setDraft({ name: "", description: "", ownerTeam: "", repositoryUrl: "",
        documentationUrl: "", technologyStack: "", environmentDetails: "" });
      setItems(await api<Service[]>("/microservices"));
    } catch (e) { setError((e as Error).message); }
  }
  return <><p className="eyebrow">Service directory</p><h1>Services</h1>
    <p className="lead">Connect technical issues to the services they affect and the teams who know them best.</p>
    {error && <p role="alert" className="error">{error}</p>}
    <div className="section-head"><h2>Service registry</h2></div>
    {items.length ? <div className="card-grid">{items.map(service => <Link className="card" key={service.id} href={`/services/${service.id}`}>
      <span className="pill">{service.ownerTeam || "Engineering"}</span><h3>{service.name}</h3>
      <p>{service.description || "No description yet."}</p><div className="stat-line">View related issues →</div>
    </Link>)}</div> : <div className="empty">No services have been registered yet.</div>}
    {me?.role === "ADMIN" && <form onSubmit={add} className="form-panel" style={{ marginTop: 30, maxWidth: 480 }}>
      <h2>Add a service</h2>
      {([["name","Service name"],["description","Description"],["ownerTeam","Owner or team"],
        ["repositoryUrl","Repository URL"],["documentationUrl","Documentation URL"],
        ["technologyStack","Technology stack"],["environmentDetails","Environment details"]] as const).map(([key,label]) =>
          <div className="field" key={key}><label htmlFor={key}>{label}</label>
            <input id={key} type={key.endsWith("Url") ? "url" : "text"} required={key === "name"}
              value={draft[key]} onChange={e => setDraft(previous => ({...previous,[key]:e.target.value}))} /></div>)}
      <button className="button primary">Create service</button></form>}
  </>;
}
