import { QueryClientProvider } from "@tanstack/react-query";
import { isRouteErrorResponse, Link, Links, Meta, NavLink, Outlet, Scripts, ScrollRestoration } from "react-router";

import type { Route } from "./+types/root";
import { queryClient } from "./api/client";
import { ThemeToggle } from "./components/ThemeToggle";
import { themeScript } from "./lib/theme";
import "@fontsource-variable/inter/wght.css";
import "@fontsource-variable/manrope/wght.css";
import "./app.css";

export function Layout({ children }: { children: React.ReactNode }) {
  return (
    <html lang="en">
      <head>
        <meta charSet="utf-8" />
        <meta name="viewport" content="width=device-width, initial-scale=1" />
        <script dangerouslySetInnerHTML={{ __html: themeScript }} />
        <Meta />
        <Links />
      </head>
      <body className="min-h-screen antialiased">
        {children}
        <ScrollRestoration />
        <Scripts />
      </body>
    </html>
  );
}

export default function App() {
  return (
    <QueryClientProvider client={queryClient}>
      <Shell>
        <Outlet />
      </Shell>
    </QueryClientProvider>
  );
}

const navLinkClass = ({ isActive }: { isActive: boolean }) =>
  `block border-b-2 py-1 ${isActive ? "border-berry font-semibold" : "border-transparent opacity-80 hover:opacity-100"}`;

function Shell({ children }: { children: React.ReactNode }) {
  return (
    <>
      <header className="bg-navy text-on-navy [&_:focus-visible]:outline-on-navy">
        <div className="mx-auto flex max-w-5xl flex-wrap items-center justify-between gap-x-4 gap-y-2 px-4 py-3">
          <Link
            to="/"
            className="inline-flex items-center gap-2 font-display text-heading font-extrabold tracking-tight"
          >
            <span className="size-2.5 rounded-full bg-berry" aria-hidden="true" />
            Gym Meet
          </Link>
          <div className="flex items-center gap-6">
            <nav aria-label="Main">
              <ul className="flex gap-6">
                <li>
                  <NavLink to="/" end className={navLinkClass}>
                    Competitions
                  </NavLink>
                </li>
                <li>
                  <NavLink to="/athletes" className={navLinkClass}>
                    Athletes
                  </NavLink>
                </li>
              </ul>
            </nav>
            <ThemeToggle />
          </div>
        </div>
      </header>
      <main className="mx-auto max-w-5xl px-4 py-6">{children}</main>
    </>
  );
}

export function HydrateFallback() {
  return (
    <Shell>
      <p className="text-ink-subtle">Loading…</p>
    </Shell>
  );
}

export function ErrorBoundary({ error }: Route.ErrorBoundaryProps) {
  let message = "Something went wrong";
  let details = "The page couldn't be loaded. Try again in a moment.";
  let stack: string | undefined;

  if (isRouteErrorResponse(error) && error.status === 404) {
    message = "Not found";
    details = "There's no page at this address.";
  } else if (import.meta.env.DEV && error instanceof Error) {
    details = error.message;
    stack = error.stack;
  }

  return (
    <Shell>
      <h1 className="font-display text-title">{message}</h1>
      <p className="mt-2 text-ink-muted">{details}</p>
      <p className="mt-4">
        <Link to="/" className="text-berry underline hover:text-berry-strong">
          See all competitions
        </Link>
      </p>
      {stack && (
        <pre className="mt-4 w-full overflow-x-auto p-4 text-body-sm">
          <code>{stack}</code>
        </pre>
      )}
    </Shell>
  );
}
