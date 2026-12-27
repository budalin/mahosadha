import { afterEach, describe, expect, it, vi } from "vitest";
import { api } from "./api";

describe("authenticated API requests", () => {
  afterEach(() => vi.unstubAllGlobals());
  it("obtains CSRF protection before a mutation and attaches the token", async () => {
    const fetch = vi.fn()
      .mockResolvedValueOnce({ ok: true, json: async () => ({ token: "test-token" }) })
      .mockResolvedValueOnce({ ok: true, status: 204 });
    vi.stubGlobal("fetch", fetch);
    await api<void>("/issues/123/like", { method: "PUT" });
    expect(fetch).toHaveBeenCalledTimes(2);
    expect(fetch.mock.calls[0][0]).toBe("/api/v1/csrf");
    expect((fetch.mock.calls[1][1].headers as Headers).get("X-XSRF-TOKEN")).toBe("test-token");
  });
  it("does not fetch a CSRF token for a read", async () => {
    const fetch = vi.fn().mockResolvedValue({ ok: true, status: 200, json: async () => ({ items: [] }) });
    vi.stubGlobal("fetch", fetch);
    await api("/issues");
    expect(fetch).toHaveBeenCalledTimes(1);
  });
});
