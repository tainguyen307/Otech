import { useState } from "react";

export default function Avatar({ src, name, className = "h-10 w-10" }) {
  const [failedSrc, setFailedSrc] = useState(null);

  const initial = name?.trim()?.[0]?.toUpperCase() || "O";
  const showImage = src && failedSrc !== src;

  return (
    <div
      className={`flex shrink-0 items-center justify-center overflow-hidden rounded-full bg-[#eaf3ff] text-lg font-bold text-[#087cf5] dark:bg-slate-800 ${className}`}
    >
      {src && !imageError ? (
        <img
          src={src}
          alt=""
          onError={() => setFailedSrc(src)}
          className="h-full w-full object-cover"
        />
      ) : (
        initial
      )}
    </div>
  );
}
