import { access, copyFile, mkdir } from "node:fs/promises";

const assets = new URL("../public/asr/", import.meta.url);
const dist = new URL("../node_modules/onnxruntime-web/dist/", import.meta.url);
for (const file of ["myanmar.onnx", "tokens.json"]) {
  await access(new URL(file, assets));
}
await mkdir(new URL("runtime/", assets), { recursive: true });
for (const file of ["ort.wasm.min.mjs", "ort-wasm-simd-threaded.mjs", "ort-wasm-simd-threaded.wasm"]) {
  await copyFile(new URL(file, dist), new URL(`runtime/${file}`, assets));
}
