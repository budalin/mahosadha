import type { Metadata } from "next";
import { AppShell } from "@/components/AppShell";
import { ViewTransitions } from "next-view-transitions";
import "./font.css";
import "./globals.css";

export const metadata: Metadata = { title: "Mahosadha | Engineering knowledge", description: "A home for engineering fixes and learnings.", icons: { icon: "/mahosadha-icon.png" } };
export default function RootLayout({ children }: Readonly<{ children: React.ReactNode }>) {
  return <html lang="en"><body><ViewTransitions><AppShell>{children}</AppShell></ViewTransitions></body></html>;
}
