import Image from "next/image";

export function Brand() {
  return <span className="brand">
    <Image className="brand-emblem" src="/mahosadha-emblem.png" alt="" width={42} height={41} />
    <Image className="brand-wordmark" src="/mahosadha-wordmark.png" alt="Mahosadha" width={144} height={33} />
  </span>;
}
