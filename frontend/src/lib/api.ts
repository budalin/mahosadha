export type User = { id: string; email: string; name: string; role: "ADMIN" | "DEVELOPER" };
export type Document = { type: string; content?: unknown[] };
export type IssueCard = {
  id: string; title: string; type: string; category: string; environment: string;
  excerpt: string; createdAt: string; updatedAt: string; likes: number; commentCount: number;
};
export type Knowledge = IssueCard & {
  description: Document; rootCause: Document | null; resolution: Document | null;
  troubleshooting: Document | null; prevention: Document | null; status: string;
  creatorId: string; version: number; labels: string[]; serviceIds: string[]; relatedIds: string[]; liked: boolean;
};
export type Service = {
  id: string; name: string; description: string; ownerTeam: string;
  repositoryUrl: string | null; documentationUrl: string | null;
  technologyStack: string; environmentDetails: string;
};
export type RefData = { types: Option[]; categories: Option[]; environments: Option[] };
export type Option = { slug: string; name: string };
export type IssueInput = {
  title: string; description: Document; rootCause: Document | null; resolution: Document | null;
  troubleshooting: Document | null; prevention: Document | null;
  type: string; category: string; environment: string; labels: string[];
  serviceIds: string[]; relatedIds: string[]; version?: number;
};

export async function api<T>(path: string, options: RequestInit = {}): Promise<T> {
  const method = options.method?.toUpperCase() ?? "GET";
  const headers = new Headers(options.headers);
  if (options.body && !(options.body instanceof FormData)) headers.set("Content-Type", "application/json");
  if (!["GET", "HEAD"].includes(method)) {
    const response = await fetch("/api/v1/csrf", { credentials: "same-origin", cache: "no-store" });
    if (!response.ok) throw new Error("Could not establish a secure session");
    const { token } = await response.json();
    headers.set("X-XSRF-TOKEN", token);
  }
  const response = await fetch(`/api/v1${path}`, { ...options, headers, credentials: "same-origin", cache: "no-store" });
  if (!response.ok) {
    const error = await response.json().catch(() => ({ message: response.statusText }));
    throw new Error(error.message ?? `Request failed (${response.status})`);
  }
  if (response.status === 204) return undefined as T;
  return response.json();
}
