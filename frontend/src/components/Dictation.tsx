"use client";

import { Mic, Square, X } from "lucide-react";
import { useEffect, useRef, useState } from "react";
import type { Editor } from "@tiptap/react";

const sampleRate = 16000;
const maxSeconds = 30;
type Phase = "loading" | "unavailable" | "ready" | "requesting" | "recording" | "transcribing";
type Clip = {
  field: string;
  editor: Editor;
  recorder?: MediaRecorder;
  timer?: number;
};

function release(clip: Clip) {
  window.clearTimeout(clip.timer);
  clip.recorder?.stream.getTracks().forEach(track => track.stop());
}

async function decode(blob: Blob) {
  const context = new OfflineAudioContext(1, 1, sampleRate);
  const audio = await context.decodeAudioData(await blob.arrayBuffer());
  const samples = audio.getChannelData(0).slice(0, sampleRate * maxSeconds);
  if (samples.length < sampleRate / 2 || !samples.some(x => Math.abs(x) > 0.003)) {
    throw new Error("No speech detected. Try speaking closer to the microphone.");
  }
  return samples;
}

export function useDictation() {
  const worker = useRef<Worker | null>(null);
  const active = useRef<Clip | null>(null);
  const [phase, setPhase] = useState<Phase>("loading");
  const [error, setError] = useState({ field: "", message: "" });
  const [seconds, setSeconds] = useState(0);

  function finish(message = "") {
    const clip = active.current;
    if (!clip) return;
    active.current = null;
    release(clip);
    setError({ field: clip.field, message });
    setPhase("ready");
  }

  useEffect(() => {
    if (!navigator.mediaDevices?.getUserMedia || !window.MediaRecorder || !window.OfflineAudioContext || !window.Worker) {
      setPhase("unavailable");
      return;
    }
    const instance = new Worker("/asr/worker.js", { type: "module" });
    worker.current = instance;
    function unavailable() {
      finish();
      setPhase("unavailable");
    }
    instance.onerror = unavailable;
    instance.onmessage = ({ data }) => {
      if (data.type === "unavailable") return unavailable();
      if (data.type === "ready") return setPhase("ready");
      const clip = active.current;
      if (!clip) return;
      if (data.type === "error") return finish("Could not transcribe this clip. Try a shorter recording.");
      if (!data.text) return finish("No speech detected. Try recording again.");
      const { editor } = clip;
      if (!editor.isDestroyed) {
        // Insert plain text after the current selection without replacing existing content.
        const position = editor.state.selection.to;
        const preceding = editor.state.selection.$to.nodeBefore?.text ?? "";
        const prefix = /[a-zA-Z0-9]$/.test(preceding) ? " " : "";
        editor.chain().focus().insertContentAt(position, { type: "text", text: prefix + data.text }).run();
      }
      finish();
    };
    return () => {
      instance.terminate();
      worker.current = null;
      if (active.current) release(active.current);
      active.current = null;
    };
  }, []);

  useEffect(() => {
    if (phase !== "recording") return;
    const interval = window.setInterval(() => setSeconds(n => n + 1), 1000);
    return () => window.clearInterval(interval);
  }, [phase]);

  function stop() {
    const clip = active.current;
    if (clip?.recorder?.state !== "recording") return;
    clip.recorder.stop();
    release(clip);
    setPhase("transcribing");
  }

  async function start(field: string, editor: Editor) {
    if (active.current || phase !== "ready") return;
    const clip: Clip = { field, editor };
    active.current = clip;
    setError({ field: "", message: "" });
    setPhase("requesting");
    try {
      const stream = await navigator.mediaDevices.getUserMedia({ audio: { channelCount: 1 } });
      if (active.current !== clip) {
        stream.getTracks().forEach(track => track.stop());
        return;
      }
      let recorder: MediaRecorder;
      try {
        recorder = new MediaRecorder(stream);
      } catch (e) {
        stream.getTracks().forEach(track => track.stop());
        throw e;
      }
      clip.recorder = recorder;
      const chunks: Blob[] = [];
      recorder.ondataavailable = event => chunks.push(event.data);
      recorder.onerror = () => {
        if (active.current === clip) finish("Recording failed. Check your microphone and try again.");
      };
      recorder.onstop = async () => {
        if (active.current !== clip) return;
        release(clip);
        setPhase("transcribing");
        try {
          const samples = await decode(new Blob(chunks, { type: recorder.mimeType }));
          if (active.current === clip) worker.current?.postMessage(samples, [samples.buffer]);
        } catch (e) {
          if (active.current === clip) finish(e instanceof DOMException ? "Could not read the recording. Please try again." : (e as Error).message);
        }
      };
      recorder.start();
      setSeconds(0);
      setPhase("recording");
      clip.timer = window.setTimeout(stop, maxSeconds * 1000);
    } catch {
      if (active.current === clip) finish("Microphone unavailable. Check your browser permissions and try again.");
    }
  }

  return { phase, field: active.current?.field, busy: !!active.current, seconds, start, stop, cancel: () => finish(), error };
}

export function Dictation({ controller, field, editor }: {
  controller: ReturnType<typeof useDictation>; field: string; editor: Editor;
}) {
  const { phase, seconds, error } = controller;
  const current = controller.field === field;
  return <div className="dictation">
    {current && phase === "recording" ?
      <button type="button" className="recording" onClick={controller.stop} aria-label={`Stop dictating ${field}`}>
        <Square size={14} fill="currentColor" /> Stop ({maxSeconds - seconds}s)
      </button> :
      <button type="button" disabled={phase !== "ready"} title="Dictate in Burmese on this device"
        aria-label={`Dictate ${field}`} onClick={() => controller.start(field, editor)}>
        <Mic size={16} /> Dictate
      </button>}
    {current && (phase === "recording" || phase === "requesting") &&
      <button type="button" aria-label="Cancel dictation" onClick={controller.cancel}><X size={16} /> Cancel</button>}
    <span role="status">{current && phase === "requesting" ? "Waiting for microphone permission…" :
      current && phase === "transcribing" ? "Transcribing on this device…" : ""}</span>
    {error.field === field && error.message && <span className="error" role="alert">{error.message}</span>}
  </div>;
}
