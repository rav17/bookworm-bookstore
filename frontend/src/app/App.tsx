import type { QueryClient } from "@tanstack/react-query";
import { RouterProvider } from "react-router/dom";
import type { createAppRouter } from "./router";
import { AppProviders } from "./providers";
import { ErrorBoundary } from "../shared/ui/ErrorBoundary";

interface AppProps {
  router: ReturnType<typeof createAppRouter>;
  queryClient?: QueryClient;
}

export function App({ router, queryClient }: AppProps) {
  return (
    <ErrorBoundary>
      <AppProviders queryClient={queryClient}>
        <RouterProvider router={router} />
      </AppProviders>
    </ErrorBoundary>
  );
}
