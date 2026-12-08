import react from "@vitejs/plugin-react";
import { defineConfig } from "vite";

export default defineConfig({
  plugins: [react()],
  server: {
    host: "127.0.0.1",
    port: 5173,
    strictPort: true,
    proxy: {
      // Keep the browser's Host so the API sees same-origin requests, as in production. Vite's string
      // shorthand rewrites Host, which makes unsafe requests cross-origin and the API rejects them.
      "/api": { target: "http://localhost:8080", changeOrigin: false },
    },
  },
});
