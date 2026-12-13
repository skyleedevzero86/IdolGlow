import { createRoot } from "react-dom/client";
import "./index.css";
import App from "./App.tsx";
import { DEMO_MODE } from "./shared/demo/demoMode";

const rootElement = document.getElementById("root");
if (!rootElement) {
  throw new Error("Failed to find root element");
}

const render = (): void => {
  createRoot(rootElement).render(<App />);
};

if (DEMO_MODE) {
  void import("./shared/demo/installLocalFetch").then(({ installLocalFetch }) => {
    installLocalFetch();
    render();
  });
} else {
  render();
}
