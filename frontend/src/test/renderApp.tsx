import { render } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { http, HttpResponse } from "msw";
import { createMemoryRouter } from "react-router";
import { App } from "../app/App";
import { appRoutes } from "../app/router";
import { createQueryClient } from "../shared/api/queryClient";
import { problem } from "./fixtures";
import { server } from "./server";

/** Renders the real route tree as a guest; register API handlers with `server.use` before calling. */
export function renderApp(initialPath: string) {
  server.use(
    http.get("*/api/v1/members/me", () =>
      HttpResponse.json(problem(401, "AUTHENTICATION_REQUIRED", "Authentication Required"), { status: 401 }),
    ),
  );
  const router = createMemoryRouter(appRoutes, { initialEntries: [initialPath] });
  const queryClient = createQueryClient();
  const user = userEvent.setup();
  const view = render(<App router={router} queryClient={queryClient} />);
  return { ...view, router, queryClient, user };
}
