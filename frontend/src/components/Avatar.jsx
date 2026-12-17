import { useState } from "react";

export default function Avatar({ src, name, className = "h-10 w-10" }) {
  const [failedSrc, setFailedSrc] = useState(null);

  const initial = name?.trim()?.[0]?.toUpperCase() || "O";
  const showImage = src && failedSrc !== src;

  return (
    <div
      className={`flex shrink-0 items-center justify-center overflow-hidden rounded-full bg-[#dae8fa] font-bold text-[#087cf5] @container-size dark:bg-slate-800 ${className}`}
    >
      {showImage ? (
        <img
          src={src}
          alt=""
          onError={() => setFailedSrc(src)}
          className="h-full w-full object-cover"
        />
      ) : (
        <span className="text-[45cqmin] leading-none">{initial}</span>
      )}
    </div>
  );
}
