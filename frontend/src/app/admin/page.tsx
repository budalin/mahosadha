"use client";
import { useEffect, useState } from "react";
import { Dropdown } from "@/components/Dropdown";
import { api, User } from "@/lib/api";
const roles = [{ slug: "DEVELOPER", name: "Developer" }, { slug: "ADMIN", name: "Admin" }];
type Invite = { id: string; email: string; role: string; active: boolean };
export default function Admin() {
  const [me, setMe] = useState<User>(), [invites, setInvites] = useState<Invite[]>([]);
  const [users, setUsers] = useState<User[]>([]);
  const [invitesLoading, setInvitesLoading] = useState(true), [usersLoading, setUsersLoading] = useState(true);
  const [email, setEmail] = useState(""), [role, setRole] = useState("DEVELOPER"), [error, setError] = useState("");
  useEffect(() => { api<User>("/me").then(setMe).catch(e => setError(e.message));
    api<Invite[]>("/admin/invites").then(setInvites).catch(e => setError(e.message)).finally(() => setInvitesLoading(false));
    api<User[]>("/admin/users").then(setUsers).catch(e => setError(e.message)).finally(() => setUsersLoading(false)); }, []);
  async function toggle(invite: Invite) {
    try {
      await api(`/admin/invites/${invite.id}`, { method: "PATCH", body: JSON.stringify({ active: !invite.active }) });
      setInvites(await api<Invite[]>("/admin/invites"));
    } catch (e) { setError((e as Error).message); }
  }
  async function changeRole(user: User, nextRole: string) {
    try {
      await api(`/admin/users/${user.id}/role`, { method: "PATCH", body: JSON.stringify({ role: nextRole }) });
      setUsers(await api<User[]>("/admin/users"));
    } catch (e) { setError((e as Error).message); }
  }
  async function submit(e: React.FormEvent) {
    e.preventDefault();
    try {
      await api("/admin/invites", { method: "POST", body: JSON.stringify({ email, role }) });
      setEmail(""); setInvites(await api<Invite[]>("/admin/invites"));
    } catch (e) { setError((e as Error).message); }
  }
  if (me && me.role !== "ADMIN") return <p role="alert">You need admin access to view this page.</p>;
  return <><p className="eyebrow">Workspace access</p><h1>Team access</h1>
    <p className="lead">Only invited, verified Google accounts can enter this workspace.</p>
    {error && <p className="error" role="alert">{error}</p>}
    <form onSubmit={submit} className="form-panel admin-invite">
      <h2>Invite a teammate</h2><div className="field"><label htmlFor="email">Google account email</label>
        <input id="email" type="email" required value={email} onChange={e => setEmail(e.target.value)} /></div>
      <div className="field"><label htmlFor="role">Role</label>
        <Dropdown id="role" label="Role" value={role} options={roles} onChange={setRole} /></div>
      <button className="button primary">Save invitation</button>
    </form>
    <div className="section-head"><h2>Invitations</h2><span className="muted">{invites.length}</span></div>
    <div className="admin-list">{invites.length ? invites.map(invite => <div className="admin-row" key={invite.id}>
      <div className="admin-row-main"><strong>{invite.email}</strong><span className="pill">{invite.role}</span>
        <span className={`invite-state${invite.active ? " is-active" : ""}`}>{invite.active ? "Active" : "Revoked"}</span></div>
      <button className="button" onClick={() => toggle(invite)}>
        {invite.active ? "Revoke" : "Reactivate"}</button></div>) :
      <p className="admin-empty" role="status">{invitesLoading ? "Loading invitations…" : "No invitations yet."}</p>}</div>
    <div className="section-head"><h2>Signed-in members</h2></div>
    <div className="admin-list">{users.length ? users.map(user => <div className="admin-row" key={user.id}>
      <div className="admin-row-main"><strong>{user.name}</strong><span className="muted">{user.email}</span></div>
      {me?.id !== user.id && <Dropdown label={`Role for ${user.email}`} value={user.role} options={roles}
        onChange={role => { if (role !== user.role) changeRole(user, role); }} />}</div>) :
      <p className="admin-empty" role="status">{usersLoading ? "Loading members…" : "No signed-in members yet."}</p>}</div>
  </>;
}
