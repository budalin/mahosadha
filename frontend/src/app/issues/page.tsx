"use client";
import { useEffect, useState } from "react";
import { useRouter, useSearchParams } from "next/navigation";
import { ChevronDown } from "lucide-react";
import { Dropdown } from "@/components/Dropdown";
import { IssueCard } from "@/components/IssueCard";
import { api, IssueCard as Card, RefData, Service } from "@/lib/api";

const filterKeys = ["type", "category", "environment", "serviceId", "label", "creatorId", "createdFrom", "updatedFrom"] as const;

export default function Issues() {
  const router = useRouter(), params = useSearchParams();
  const [result, setResult] = useState<{ items: Card[]; total: number; size: number }>();
  const [ref, setRef] = useState<RefData>();
  const [services, setServices] = useState<Service[]>([]);
  const [error, setError] = useState("");
  const [query, setQuery] = useState(params.get("q") || "");
  useEffect(() => {
    api<RefData>("/reference-data").then(setRef).catch(e => setError(e.message));
    api<Service[]>("/microservices").then(setServices).catch(e => setError(e.message));
  }, []);
  useEffect(() => { setQuery(params.get("q") || ""); }, [params]);
  useEffect(() => { api<{ items: Card[]; total: number; size: number }>(`/issues?${params}`)
    .then(setResult).catch(e => setError(e.message)); }, [params]);
  function change(key: string, value: string) {
    const next = new URLSearchParams(params.toString());
    if (value) next.set(key, value); else next.delete(key);
    if (key !== "page") next.delete("page");
    router.push(`/issues?${next}`);
  }
  function clearFilters() {
    const next = new URLSearchParams(params.toString());
    filterKeys.forEach(key => next.delete(key));
    next.delete("page");
    const search = next.toString();
    router.push(search ? `/issues?${search}` : "/issues");
  }
  const activeFilterCount = filterKeys.filter(key => params.has(key)).length;
  const page = Number(params.get("page") || "0");
  return <><div className="page-head"><div><p className="eyebrow">Knowledge archive</p><h1>All knowledge</h1>
    <p className="lead">Search across symptoms, root causes, solutions, and technical notes.</p></div></div>
    <form className="search-panel" onSubmit={e => { e.preventDefault(); change("q", query); }}>
      <input aria-label="Search knowledge" placeholder="Search fixes, errors, or symptoms…" value={query} onChange={e => setQuery(e.target.value)} />
      <button className="button primary" type="submit">Search</button>
    </form>
    <details className="advanced-filters"><summary><span>Filters</span>
      {activeFilterCount > 0 && <span className="filter-count">{activeFilterCount} active</span>}
      <ChevronDown className="filter-chevron" size={18} aria-hidden="true" /></summary>
      <div className="advanced-filter-grid">
        <div className="filter-control">
          <span>Knowledge type</span>
          <Dropdown label="Knowledge type" value={params.get("type") || ""} onChange={value => change("type", value)}
            options={[{ slug: "", name: "All types" }, ...ref?.types ?? []]} />
        </div>
        <div className="filter-control">
          <span>Category</span>
          <Dropdown label="Category" value={params.get("category") || ""} onChange={value => change("category", value)}
            options={[{ slug: "", name: "All categories" }, ...ref?.categories ?? []]} />
        </div>
        <div className="filter-control">
          <span>Environment</span>
          <Dropdown label="Environment" value={params.get("environment") || ""} onChange={value => change("environment", value)}
            options={[{ slug: "", name: "All environments" }, ...ref?.environments ?? []]} />
        </div>
        <div className="filter-control">
          <span>Microservice</span>
          <Dropdown label="Microservice" value={params.get("serviceId") || ""} onChange={value => change("serviceId", value)}
            options={[{ slug: "", name: "All services" }, ...services.map(s => ({ slug: s.id, name: s.name }))]} />
        </div>
        <label className="filter-control">
          <span>Label</span>
          <input key={params.get("label") || ""} aria-label="Label" placeholder="Enter a label" defaultValue={params.get("label") || ""}
            onBlur={e => change("label",e.target.value)} />
        </label>
        <label className="filter-control">
          <span>Creator ID</span>
          <input key={params.get("creatorId") || ""} aria-label="Creator ID" placeholder="Enter creator ID" defaultValue={params.get("creatorId") || ""}
            onBlur={e => change("creatorId",e.target.value)} />
        </label>
        <label className="filter-control filter-date">
          <span>Created after</span>
          <input key={params.get("createdFrom") || ""} type="datetime-local" defaultValue={params.get("createdFrom") ? params.get("createdFrom")!.slice(0,16) : ""}
            onChange={e => change("createdFrom",e.target.value ? new Date(e.target.value).toISOString() : "")} />
        </label>
        <label className="filter-control filter-date">
          <span>Updated after</span>
          <input key={params.get("updatedFrom") || ""} type="datetime-local" defaultValue={params.get("updatedFrom") ? params.get("updatedFrom")!.slice(0,16) : ""}
            onChange={e => change("updatedFrom",e.target.value ? new Date(e.target.value).toISOString() : "")} />
        </label>
        <div className="filter-actions">
          {activeFilterCount > 0 && <button className="button" type="button" onClick={clearFilters}>Clear filters</button>}
        </div>
      </div>
    </details>
    {error && <p className="error" role="alert">{error}</p>}
    <div className="results-toolbar">
      <p className="results-count" role="status" aria-live="polite">{result ?
        <><strong>{result.total}</strong> {result.total === 1 ? "result" : "results"}</> : "Loading results…"}</p>
      <div className="results-sort"><span>Sort by</span>
        <Dropdown label="Sort by" value={params.get("sort") || "created"} onChange={value => change("sort", value)}
          options={[
            { slug: "created", name: "Newest" }, { slug: "updated", name: "Recently updated" },
            { slug: "popular", name: "Most liked" }, { slug: "relevance", name: "Relevance" }
          ]} />
      </div>
    </div>
    {result?.items.length ? <div className="card-grid">{result.items.map(knowledge => <IssueCard knowledge={knowledge} key={knowledge.id} />)}</div> :
      result && <div className="empty">No matching knowledge. Try a broader search or remove a filter.</div>}
    {result && result.total > result.size && <div className="form-actions">
      <button className="button" disabled={!page} onClick={() => change("page",String(page-1))}>Previous</button>
      <span className="muted">Page {page+1}</span>
      <button className="button" disabled={(page+1)*result.size >= result.total} onClick={() => change("page",String(page+1))}>Next</button>
    </div>}
  </>;
}
