import { useEffect, useState } from "react";

export default function Avatar({ src, name, className = "h-10 w-10" }) {
  const [imageError, setImageError] = useState(false);

  useEffect(() => {
    setImageError(false);
  }, [src]);

  const initial = name?.trim()?.[0]?.toUpperCase() || "O";

  return (
    <div
      className={`flex shrink-0 items-center justify-center overflow-hidden rounded-full bg-[#eaf3ff] text-lg font-bold text-[#087cf5] dark:bg-slate-800 ${className}`}
    >
      {src && !imageError ? (
        <img
          src={src}
          alt=""
          onError={() => setImageError(true)}
          className="h-full w-full object-cover"
        />
      ) : (
        initial
      )}
    </div>
  );
}
