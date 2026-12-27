"use client";
import { useEffect, useState } from "react";
import Image from "next/image";
import { Link } from "next-view-transitions";
import { Search } from "lucide-react";
import { IssueCard } from "@/components/IssueCard";
import { api, IssueCard as Card } from "@/lib/api";

type Dashboard = { recent: Card[]; popular: Card[]; frequentlyAccessed: Card[] };
const feeds = [
  ["recent", "Recent knowledge"],
  ["popular", "Most helpful"],
  ["frequentlyAccessed", "Frequently revisited"]
] as const;

export default function Home() {
  const [data, setData] = useState<Dashboard>();
  const [feed, setFeed] = useState<keyof Dashboard>("recent");
  const [error, setError] = useState("");
  useEffect(() => { api<Dashboard>("/dashboard").then(setData).catch(e => setError(e.message)); }, []);
  const cards = data?.[feed];
  return <>
    <div className="overview">
      <div>
        <h1>Engineering knowledge</h1>
        <p className="lead">Search incidents, root causes, and fixes documented by your team.</p>
        <form role="search" action="/issues">
          <input name="q" type="search" aria-label="Search knowledge" placeholder="Search errors, fixes, or services…" />
          <button aria-label="Search"><Search size={21} /></button>
        </form>
      </div>
      <Image className="overview-emblem" src="/mahosadha-emblem.png" alt="" width={260} height={253} />
    </div>
    <div className="section-head"><h2>Team knowledge</h2><Link href="/issues">View all knowledge</Link></div>
    <div className="feeds" role="group" aria-label="Knowledge lists">
      {feeds.map(([key, title]) => <button key={key} aria-pressed={key === feed} onClick={() => setFeed(key)}>{title}</button>)}
    </div>
    {error ? <p role="alert" className="error">{error}</p> :
      !data ? <p role="status" className="muted">Loading knowledge…</p> : cards?.length ?
        <div className="card-grid">{cards.map(knowledge => <IssueCard knowledge={knowledge} key={knowledge.id} />)}</div> :
        <div className="empty">Nothing here yet. <Link className="text-link" href="/issues/new">Document the first fix</Link></div>}
  </>;
}
