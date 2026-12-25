import { cn } from "@/lib/utils";
import Image from "next/image";

export function CodeticsAttribution() {
  const url = "https://codetics.fr";
  return (
    <span className="flex flex-wrap items-center justify-center gap-x-2 gap-y-1">
      <span>EV Supervision Lite — built by Kevin Vavelin, Codetics</span>
      <a href={url} target="_blank" rel="noreferrer" className="underline">
        {url}
      </a>
    </span>
  );
}

export function CodeticsMark({ className }: { className?: string }) {
  return (
    <Image
      src="/codetics-logo.svg"
      alt=""
      width={35}
      height={28}
      className={cn("h-7 w-auto shrink-0", className)}
    />
  );
}
