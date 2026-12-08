import { StrictMode } from "react";
import { createRoot } from "react-dom/client";
import { App } from "./app/App";
import { createAppRouter } from "./app/router";
import "./styles/global.css";

const container = document.getElementById("root");
if (!container) {
  throw new Error("Book Worm could not start: the #root element is missing.");
}

createRoot(container).render(
  <StrictMode>
    <App router={createAppRouter()} />
  </StrictMode>,
);
