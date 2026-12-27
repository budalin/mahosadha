"use client";

import { useEffect, useState } from "react";
import Image from "next/image";
import { usePathname } from "next/navigation";
import { Link } from "next-view-transitions";
import { Blocks, Files, LayoutDashboard, LockKeyhole, LogOut, Plus, Users } from "lucide-react";
import { api, User } from "@/lib/api";
import { isNavigationActive } from "@/lib/navigation";
import { Brand } from "./Brand";
import { LoadingAnimation } from "./LoadingAnimation";

type AuthMethods = { google: boolean; local: boolean };

export function AppShell({ children }: { children: React.ReactNode }) {
  const [user, setUser] = useState<User | null | undefined>(undefined);
  const [methods, setMethods] = useState<AuthMethods>();
  const [localUsername, setLocalUsername] = useState("admin");
  const [localPassword, setLocalPassword] = useState("");
  const [localError, setLocalError] = useState("");
  const [localBusy, setLocalBusy] = useState(false);
  const path = usePathname();
  useEffect(() => {
    api<User>("/me").then(setUser).catch(() => setUser(null));
    api<AuthMethods>("/auth/methods").then(setMethods)
      .catch(() => setMethods({ google: true, local: false }));
  }, []);
  async function signOut() {
    try {
      const { token } = await api<{ token: string }>("/csrf");
      const response = await fetch("/logout", { method: "POST", headers: { "X-XSRF-TOKEN": token }, credentials: "same-origin" });
      if (!response.ok) throw new Error("Could not sign out");
      window.location.assign("/");
    } catch { window.location.assign("/"); }
  }
  async function localLogin(event: React.FormEvent) {
    event.preventDefault();
    setLocalBusy(true);
    setLocalError("");
    try {
      await api<void>("/auth/local", {
        method: "POST",
        body: JSON.stringify({ username: localUsername, password: localPassword })
      });
      window.location.assign("/");
    } catch (error) {
      setLocalError((error as Error).message);
      setLocalBusy(false);
    }
  }
  const brand = <Brand />;
  if (user === undefined || (!user && !methods)) return <main className="loading" role="status">{brand}
    <span className="loading-state"><LoadingAnimation />Opening the knowledge base…</span></main>;
  if (!user) return <main className="sign-in">
    <div className="intro">
      {brand}
      <div className="intro-copy">
        <h1>Engineering<br />knowledge base</h1>
        <p>Search past issues, trace root causes, and share the fixes that worked for your team.</p>
      </div>
      <Image className="intro-emblem" src="/mahosadha-emblem.png" alt="" width={390} height={379} priority />
    </div>
    <div className="sign-card">
    <h2>Welcome back</h2>
    {/* <p>Sign in to your Mahosadha workspace.</p> */}
    {typeof window !== "undefined" && new URLSearchParams(window.location.search).has("auth") &&
      <p role="alert" className="error">Sign-in failed. Check that your Google email is verified and invited, then try again.</p>}
    {methods?.google !== false &&
      <a className={methods?.local ? "button google" : "button google primary"} href="/oauth2/authorization/google">
        <svg viewBox="0 0 24 24" width="20" height="20" aria-hidden="true">
          <path fill="#4285f4" d="M23.5 12.3q0-1.2-.2-2.3H12v4.6h6.5a5.6 5.6 0 0 1-2.4 3.6v3h3.9q3.5-3.2 3.5-8.9"/>
          <path fill="#34a853" d="M12 24q4.8 0 8-2.8l-3.9-3a7.2 7.2 0 0 1-10.9-3.9h-4v3.1A12 12 0 0 0 12 24"/>
          <path fill="#fbbc05" d="M5.2 14.3a7.3 7.3 0 0 1 0-4.6V6.6h-4a12 12 0 0 0 0 10.8Z"/>
          <path fill="#ea4335" d="M5.2 9.7A7.2 7.2 0 0 1 17 6.8l3.5-3.4A12 12 0 0 0 1.2 6.6Z"/>
        </svg>Continue with Google</a>}
    {methods?.local && <>
      {/* <h3>Local development</h3> */}
      <form onSubmit={localLogin}>
        <div className="field"><label htmlFor="local-username">Username</label>
          <input id="local-username" autoComplete="username" value={localUsername}
            onChange={e => setLocalUsername(e.target.value)} required /></div>
        <div className="field"><label htmlFor="local-password">Password</label>
          <input id="local-password" type="password" autoComplete="current-password" value={localPassword}
            onChange={e => setLocalPassword(e.target.value)} required /></div>
        {localError && <p role="alert" className="error">{localError}</p>}
        <button className="button primary" type="submit" disabled={localBusy}>
          {localBusy ? "Signing in…" : "Sign in locally"}</button>
      </form>
      {/* <small>Local admin access is for development only. Do not enable it in production.</small> */}
    </>}
    <small className="access"><LockKeyhole size={15} />Access is limited to invited team members.</small>
  </div></main>;
  const links = [{ href: "/", text: "Overview", icon: LayoutDashboard }, { href: "/issues", text: "All knowledge", icon: Files },
    { href: "/services", text: "Services", icon: Blocks },
    ...(user.role === "ADMIN" ? [{ href: "/admin", text: "Team access", icon: Users }] : [])];
  const navigation = links.map(({ href, text, icon: Icon }) =>
    <Link key={href} href={href} aria-current={isNavigationActive(path, href) ? "page" : undefined}>
      <Icon size={19} aria-hidden />{text}</Link>);
  const logout = <button type="button" onClick={signOut} title="Sign out" aria-label="Sign out"><LogOut size={19} /></button>;
  return <div className="app-shell">
    <a className="skip-link" href="#main-content">Skip to main content</a>
    <aside className="sidebar">
      <Link href="/">{brand}</Link>
      <nav aria-label="Main navigation">{navigation}</nav>
      <div className="sidebar-bottom"><span className="avatar">{user.name[0]?.toUpperCase()}</span>
        <div><strong>{user.name}</strong><small>{user.role.toLowerCase()}</small></div>
        {logout}</div>
    </aside>
    <div className="main-shell">
      <header className="topbar"><Link className="mobile-brand" href="/">{brand}</Link>
        <span className="topbar-hint">Engineering workspace</span>
        <Link href="/issues/new" className="button primary"><Plus size={18} />New knowledge</Link>{logout}</header>
      <nav className="mobile-nav" aria-label="Mobile navigation">{navigation}</nav>
      <main className="content" id="main-content" tabIndex={-1}>{children}</main>
    </div>
  </div>;
}
