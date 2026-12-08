import { createBrowserRouter, type RouteObject } from "react-router";
import { AppShell } from "./AppShell";
import { NotFoundPage, RootErrorPage, RouteErrorPage, RouteLoading } from "./RouteStates";

// Feature routes load through each feature's public index; server state is owned by TanStack Query, not route loaders.
export const appRoutes: RouteObject[] = [
  {
    path: "/",
    Component: AppShell,
    ErrorBoundary: RootErrorPage,
    HydrateFallback: RouteLoading,
    children: [
      {
        ErrorBoundary: RouteErrorPage,
        children: [
          {
            index: true,
            lazy: async () => ({ Component: (await import("../features/catalog")).HomePage }),
          },
          {
            path: "books",
            lazy: async () => ({ Component: (await import("../features/catalog")).CatalogPage }),
          },
          {
            path: "books/:bookId",
            lazy: async () => ({ Component: (await import("../features/product")).ProductDetailPage }),
          },
          { path: "*", Component: NotFoundPage },
        ],
      },
    ],
  },
];

export function createAppRouter() {
  return createBrowserRouter(appRoutes);
}
