import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";

export default defineConfig({
  plugins: [react()],
  appType: "spa",
  server: { port: 3000, strictPort: false },
  build: {
    outDir: "dist",
    emptyOutDir: true,
    rollupOptions: {
      output: {
        onlyExplicitManualChunks: true,
        manualChunks(id) {
          if (id.includes("/node_modules/leaflet/"))
            return "leaflet-vendor";
          if (
            [
              "/node_modules/react/",
              "/node_modules/react-dom/",
              "/node_modules/react-router-dom/",
              "/node_modules/scheduler/",
            ].some((part) => id.includes(part))
          )
            return "react-vendor";
        },
      },
    },
  },
});
