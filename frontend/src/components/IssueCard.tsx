import { Link } from "next-view-transitions";
import { Heart, MessageSquare } from "lucide-react";
import { IssueCard as Card } from "@/lib/api";

export function IssueCard({ knowledge }: { knowledge: Card }) {
  return <Link className="card" href={`/issues/${knowledge.id}`}>
    <div className="card-meta"><span className="pill">{knowledge.type}</span><span>{knowledge.category}</span></div>
    <h3>{knowledge.title}</h3>
    <p>{knowledge.excerpt || "Open this knowledge to read the investigation."}</p>
    <div className="stat-line"><span>{new Date(knowledge.updatedAt).toLocaleDateString(undefined, { dateStyle: "medium" })}</span>
      <span><Heart size={15} aria-label="Likes" />{knowledge.likes}</span>
      <span><MessageSquare size={15} aria-label="Comments" />{knowledge.commentCount}</span></div>
  </Link>;
}
