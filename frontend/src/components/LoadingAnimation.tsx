"use client";

import dynamic from "next/dynamic";
import Image from "next/image";
import { useEffect, useState } from "react";

const DotLottieReact = dynamic(
  () => import("@lottiefiles/dotlottie-react").then(module => module.DotLottieReact),
  { ssr: false, loading: () => <Image src="/mahosadha-icon.png" alt="" width={24} height={24} /> }
);

export function LoadingAnimation() {
  const [reducedMotion, setReducedMotion] = useState(true);

  useEffect(() => {
    const preference = window.matchMedia("(prefers-reduced-motion: reduce)");
    const updatePreference = () => setReducedMotion(preference.matches);
    updatePreference();
    preference.addEventListener("change", updatePreference);
    return () => preference.removeEventListener("change", updatePreference);
  }, []);

  return <span className="loading-animation" aria-hidden="true">
    {reducedMotion ? <Image src="/mahosadha-icon.png" alt="" width={24} height={24} /> :
      <DotLottieReact src="/loading.json" autoplay loop style={{ width: "100%", height: "100%" }} />}
  </span>;
}
