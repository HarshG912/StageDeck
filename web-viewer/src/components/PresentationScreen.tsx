import { useCallback, useEffect, useRef, useState } from "react";
import { Maximize2, Minimize2, Shield, Zap } from "lucide-react";
import type { SessionRecord } from "../types";
import { useSlideDeck } from "../hooks/useSlideDeck";

interface PresentationScreenProps {
  session: SessionRecord;
  onSessionTerminated: () => void;
}

export function PresentationScreen({
  session,
  onSessionTerminated,
}: PresentationScreenProps) {
  const stageRef = useRef<HTMLDivElement | null>(null);
  const [isFullscreen, setIsFullscreen] = useState(false);

  const {
    currentSlide,
    currentBlobUrl,
    isSlideLoading,
    error,
    goNext,
    goPrev,
  } = useSlideDeck({
    session,
    onSessionTerminated,
  });

  const toggleFullscreen = useCallback(async () => {
    try {
      if (!document.fullscreenElement) {
        await stageRef.current?.requestFullscreen();
      } else {
        await document.exitFullscreen();
      }
    } catch {
      // Fullscreen may be blocked if not triggered by user gesture or unsupported
    }
  }, []);

  useEffect(() => {
    const handleFullscreenChange = () => {
      setIsFullscreen(Boolean(document.fullscreenElement));
    };
    document.addEventListener("fullscreenchange", handleFullscreenChange);
    return () => document.removeEventListener("fullscreenchange", handleFullscreenChange);
  }, []);

  useEffect(() => {
    const handleKeyDown = (e: KeyboardEvent) => {
      if (e.target instanceof HTMLInputElement || e.target instanceof HTMLTextAreaElement) {
        return;
      }

      if (e.key === "ArrowRight" || e.key === " " || e.key === "PageDown") {
        e.preventDefault();
        goNext();
      } else if (e.key === "ArrowLeft" || e.key === "PageUp") {
        e.preventDefault();
        goPrev();
      } else if (e.key === "f" || e.key === "F") {
        e.preventDefault();
        void toggleFullscreen();
      }
    };

    window.addEventListener("keydown", handleKeyDown);
    return () => window.removeEventListener("keydown", handleKeyDown);
  }, [goNext, goPrev, toggleFullscreen]);

  return (
    <div
      ref={stageRef}
      className="relative h-screen w-screen bg-black overflow-hidden select-none flex items-center justify-center"
    >
      {currentBlobUrl ? (
        <img
          src={currentBlobUrl}
          alt={`Slide ${currentSlide} of ${session.slide_count}`}
          draggable={false}
          className="h-full w-full object-contain"
        />
      ) : (
        <div className="flex flex-col items-center gap-3 text-zinc-400">
          {error ? (
            <p className="text-sm text-red-400">{error}</p>
          ) : (
            <>
              <div className="h-7 w-7 rounded-full border-2 border-zinc-700 border-t-emerald-400 animate-spin" />
              <p className="text-xs font-mono tracking-wider uppercase text-zinc-500">
                {isSlideLoading ? `Loading slide ${currentSlide}...` : "Preparing stage..."}
              </p>
            </>
          )}
        </div>
      )}

      {/* Subtle bottom-right overlay badge */}
      <div className="fixed bottom-4 right-4 flex items-center gap-2 rounded-full bg-zinc-900/75 backdrop-blur-md border border-zinc-800/80 px-3 py-1.5 text-xs text-zinc-300 shadow-lg opacity-60 hover:opacity-100 transition-opacity">
        <span className="font-mono font-medium text-white">
          {currentSlide} / {session.slide_count}
        </span>

        <span className="h-3 w-px bg-zinc-700" aria-hidden="true" />

        <span className="inline-flex items-center gap-1 text-zinc-300">
          {session.privacy_mode ? (
            <>
              <Shield className="h-3 w-3 text-emerald-400" />
              <span>Privacy</span>
            </>
          ) : (
            <>
              <Zap className="h-3 w-3 text-sky-400" />
              <span>Performance</span>
            </>
          )}
        </span>

        <span className="h-3 w-px bg-zinc-700" aria-hidden="true" />

        <button
          type="button"
          onClick={() => void toggleFullscreen()}
          title={isFullscreen ? "Exit fullscreen (F)" : "Enter fullscreen (F)"}
          aria-label={isFullscreen ? "Exit fullscreen" : "Enter fullscreen"}
          className="p-0.5 rounded text-zinc-300 hover:text-white transition"
        >
          {isFullscreen ? (
            <Minimize2 className="h-3.5 w-3.5" />
          ) : (
            <Maximize2 className="h-3.5 w-3.5" />
          )}
        </button>
      </div>
    </div>
  );
}
