import { env, InferenceSession, Tensor } from "./runtime/ort.wasm.min.mjs";

env.wasm.numThreads = 1;
env.wasm.wasmPaths = new URL("./runtime/", self.location.href).href;

async function load() {
  const [session, tokens] = await Promise.all([
    InferenceSession.create("./myanmar.onnx", { executionProviders: ["wasm"] }),
    fetch("./tokens.json").then(response => response.json())
  ]);
  self.onmessage = async ({ data: samples }) => {
    try {
      const audio = new Tensor("float32", samples, [1, samples.length]);
      const { ids } = await session.run({ audio });
      // CTC: adjacent repeats collapse, but a blank separates repeated syllables.
      const syllables = [];
      let previous = -1;
      for (const id of ids.data) {
        if (id !== 0 && id !== previous && tokens[id]) syllables.push(tokens[id]);
        previous = id;
      }
      self.postMessage({ type: "result", text: syllables.join("") });
    } catch {
      self.postMessage({ type: "error" });
    }
  };
  self.postMessage({ type: "ready" });
}

load().catch(() => self.postMessage({ type: "unavailable" }));
