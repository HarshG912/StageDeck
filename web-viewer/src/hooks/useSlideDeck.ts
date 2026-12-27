import { useCallback, useEffect, useRef, useState } from "react";
import type { ControlAction, SessionRecord } from "../types";
import {
  evictOutsideWindow,
  fetchSlideAsBlobUrl,
  getPrivacyWindow,
  revokeAllSlides,
} from "../lib/slideMemory";
import { fetchSignedSlideUrls, getSupabaseClient } from "../lib/supabase";

interface UseSlideDeckOptions {
  session: SessionRecord | null;
  onSessionTerminated: () => void;
}

interface UseSlideDeckResult {
  currentSlide: number;
  currentBlobUrl: string | null;
  isSlideLoading: boolean;
  preloadCount: number;
  error: string | null;
  goNext: () => void;
  goPrev: () => void;
  goToSlide: (slide: number) => void;
  wipeAllMemory: () => void;
}

const PERFORMANCE_PREFETCH_CONCURRENCY = 4;

export function useSlideDeck({
  session,
  onSessionTerminated,
}: UseSlideDeckOptions): UseSlideDeckResult {
  const [currentSlide, setCurrentSlide] = useState(1);
  const [slideMap, setSlideMap] = useState<Map<number, string>>(() => new Map());
  const [isSlideLoading, setIsSlideLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const slideMapRef = useRef<Map<number, string>>(new Map());
  const currentSlideRef = useRef<number>(1);
  const inFlightControllersRef = useRef<Map<number, AbortController>>(new Map());
  const sessionGenerationRef = useRef<number>(0);

  const updateSlideMap = useCallback((nextMap: Map<number, string>) => {
    slideMapRef.current = nextMap;
    setSlideMap(nextMap);
  }, []);

  const abortAllInFlight = useCallback(() => {
    for (const controller of inFlightControllersRef.current.values()) {
      controller.abort();
    }
    inFlightControllersRef.current.clear();
  }, []);

  const abortOutsideWindow = useCallback((allowed: Set<number>) => {
    for (const [index, controller] of inFlightControllersRef.current.entries()) {
      if (!allowed.has(index)) {
        controller.abort();
        inFlightControllersRef.current.delete(index);
      }
    }
  }, []);

  const wipeAllMemory = useCallback(() => {
    sessionGenerationRef.current += 1;
    abortAllInFlight();
    const cleared = revokeAllSlides(slideMapRef.current);
    updateSlideMap(cleared);
    try {
      sessionStorage.clear();
    } catch {
      // Ignore storage access errors in private contexts
    }
  }, [abortAllInFlight, updateSlideMap]);

  const loadPrivacySlides = useCallback(
    async (activeSession: SessionRecord, targetSlide: number, generation: number) => {
      const allowed = getPrivacyWindow(targetSlide, activeSession.slide_count);
      const allowedSet = new Set(allowed);

      // Immediately evict anything outside [N, N+1] (e.g., N-1 on advance)
      abortOutsideWindow(allowedSet);
      const pruned = evictOutsideWindow(slideMapRef.current, allowed);
      if (pruned.size !== slideMapRef.current.size) {
        updateSlideMap(pruned);
      }

      const missing = allowed.filter(
        (idx) => !pruned.has(idx) && !inFlightControllersRef.current.has(idx),
      );

      if (missing.length === 0) {
        setIsSlideLoading(!pruned.has(targetSlide));
        return;
      }

      if (!pruned.has(targetSlide)) {
        setIsSlideLoading(true);
      }

      try {
        const { urls } = await fetchSignedSlideUrls(activeSession.code, missing);
        if (sessionGenerationRef.current !== generation) return;

        await Promise.all(
          missing.map(async (slideIdx) => {
            const signedUrl = urls[String(slideIdx)];
            if (!signedUrl) return;

            // Double-check still inside active window before starting fetch
            const latestWindow = new Set(
              getPrivacyWindow(currentSlideRef.current, activeSession.slide_count),
            );
            if (!latestWindow.has(slideIdx) || sessionGenerationRef.current !== generation) {
              return;
            }

            const controller = new AbortController();
            inFlightControllersRef.current.set(slideIdx, controller);

            try {
              const blobUrl = await fetchSlideAsBlobUrl(signedUrl, controller.signal);

              const postFetchWindow = new Set(
                getPrivacyWindow(currentSlideRef.current, activeSession.slide_count),
              );
              if (
                sessionGenerationRef.current !== generation ||
                !postFetchWindow.has(slideIdx)
              ) {
                URL.revokeObjectURL(blobUrl);
                return;
              }

              const next = new Map(slideMapRef.current);
              const existing = next.get(slideIdx);
              if (existing && existing !== blobUrl) {
                URL.revokeObjectURL(existing);
              }
              next.set(slideIdx, blobUrl);

              // Re-enforce max 2 slides in RAM strictly
              const enforced = evictOutsideWindow(
                next,
                Array.from(postFetchWindow),
              );
              updateSlideMap(enforced);
              setError(null);
            } catch (err) {
              if ((err as Error).name !== "AbortError") {
                console.error(`Failed loading slide ${slideIdx}:`, err);
                if (slideIdx === currentSlideRef.current) {
                  setError(`Unable to load slide ${slideIdx}.`);
                }
              }
            } finally {
              inFlightControllersRef.current.delete(slideIdx);
              if (slideIdx === currentSlideRef.current) {
                setIsSlideLoading(false);
              }
            }
          }),
        );
      } catch (err) {
        if (sessionGenerationRef.current === generation) {
          console.error("Signed URL request error:", err);
          setError((err as Error).message || "Failed to load slides.");
          setIsSlideLoading(false);
        }
      }
    },
    [abortOutsideWindow, updateSlideMap],
  );

  const preloadAllSlides = useCallback(
    async (activeSession: SessionRecord, generation: number) => {
      setIsSlideLoading(true);
      setError(null);

      try {
        const allIndexes = Array.from(
          { length: activeSession.slide_count },
          (_, i) => i + 1,
        );
        const { urls } = await fetchSignedSlideUrls(activeSession.code, allIndexes);
        if (sessionGenerationRef.current !== generation) return;

        // Prioritize slide 1 first for instant display, then queue remaining slides
        let cursor = 0;
        const worker = async () => {
          while (cursor < allIndexes.length) {
            if (sessionGenerationRef.current !== generation) return;
            const slideIdx = allIndexes[cursor++];
            const signedUrl = urls[String(slideIdx)];
            if (!signedUrl) continue;

            const controller = new AbortController();
            inFlightControllersRef.current.set(slideIdx, controller);

            try {
              const blobUrl = await fetchSlideAsBlobUrl(signedUrl, controller.signal);
              if (sessionGenerationRef.current !== generation) {
                URL.revokeObjectURL(blobUrl);
                return;
              }
              const next = new Map(slideMapRef.current);
              next.set(slideIdx, blobUrl);
              updateSlideMap(next);

              if (slideIdx === currentSlideRef.current) {
                setIsSlideLoading(false);
              }
            } catch (err) {
              if ((err as Error).name !== "AbortError") {
                console.error(`Failed preloading slide ${slideIdx}:`, err);
              }
            } finally {
              inFlightControllersRef.current.delete(slideIdx);
            }
          }
        };

        const workers = Array.from(
          { length: Math.min(PERFORMANCE_PREFETCH_CONCURRENCY, allIndexes.length) },
          () => worker(),
        );
        await Promise.all(workers);

        if (sessionGenerationRef.current === generation) {
          setIsSlideLoading(false);
        }
      } catch (err) {
        if (sessionGenerationRef.current === generation) {
          setError((err as Error).message || "Failed to preload presentation.");
          setIsSlideLoading(false);
        }
      }
    },
    [updateSlideMap],
  );

  const navigateTo = useCallback(
    (targetSlide: number) => {
      if (!session) return;
      const clamped = Math.max(1, Math.min(targetSlide, session.slide_count));
      currentSlideRef.current = clamped;
      setCurrentSlide(clamped);

      if (session.privacy_mode) {
        void loadPrivacySlides(session, clamped, sessionGenerationRef.current);
      }
    },
    [loadPrivacySlides, session],
  );

  const goNext = useCallback(() => {
    if (!session) return;
    navigateTo(currentSlideRef.current + 1);
  }, [navigateTo, session]);

  const goPrev = useCallback(() => {
    if (!session) return;
    navigateTo(currentSlideRef.current - 1);
  }, [navigateTo, session]);

  const goToSlide = useCallback(
    (slide: number) => {
      navigateTo(slide);
    },
    [navigateTo],
  );

  // Initialize slide loading + Supabase Realtime channel when a session starts
  useEffect(() => {
    if (!session) {
      wipeAllMemory();
      return;
    }

    const generation = sessionGenerationRef.current + 1;
    sessionGenerationRef.current = generation;
    currentSlideRef.current = 1;
    setCurrentSlide(1);
    setError(null);

    if (session.privacy_mode) {
      void loadPrivacySlides(session, 1, generation);
    } else {
      void preloadAllSlides(session, generation);
    }

    const supabase = getSupabaseClient();
    const channel = supabase.channel(`room:${session.code}`, {
      config: {
        broadcast: { self: false },
      },
    });

    channel.on("broadcast", { event: "control" }, ({ payload }) => {
      const msg = payload as ControlAction | undefined;
      if (!msg || typeof msg.action !== "string") return;

      switch (msg.action) {
        case "NEXT":
          navigateTo(currentSlideRef.current + 1);
          break;
        case "PREV":
          navigateTo(currentSlideRef.current - 1);
          break;
        case "GOTO":
          if (typeof msg.slide === "number" && Number.isFinite(msg.slide)) {
            navigateTo(msg.slide);
          }
          break;
        case "TERMINATE":
          wipeAllMemory();
          void supabase.removeChannel(channel);
          onSessionTerminated();
          break;
      }
    });

    channel.subscribe();

    const handleBeforeUnload = () => {
      wipeAllMemory();
    };
    window.addEventListener("beforeunload", handleBeforeUnload);

    return () => {
      window.removeEventListener("beforeunload", handleBeforeUnload);
      void supabase.removeChannel(channel);
      wipeAllMemory();
    };
  }, [
    loadPrivacySlides,
    navigateTo,
    onSessionTerminated,
    preloadAllSlides,
    session,
    wipeAllMemory,
  ]);

  return {
    currentSlide,
    currentBlobUrl: slideMap.get(currentSlide) ?? null,
    isSlideLoading: isSlideLoading && !slideMap.has(currentSlide),
    preloadCount: slideMap.size,
    error,
    goNext,
    goPrev,
    goToSlide,
    wipeAllMemory,
  };
}
