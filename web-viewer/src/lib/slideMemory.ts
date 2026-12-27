/**
 * Returns the 1-indexed slide numbers allowed in memory in Privacy Mode
 * (at most 2 slides: current N and lookahead N + 1).
 */
export function getPrivacyWindow(currentSlide: number, slideCount: number): number[] {
  if (slideCount <= 0) return [];
  const clamped = Math.max(1, Math.min(currentSlide, slideCount));
  const windowSlides = [clamped];
  if (clamped + 1 <= slideCount) {
    windowSlides.push(clamped + 1);
  }
  return windowSlides;
}

/**
 * Revokes and removes any Blob URLs outside `allowedSlides` from a slide map.
 * Returns a new Map containing only allowed slides.
 */
export function evictOutsideWindow(
  currentMap: Map<number, string>,
  allowedSlides: number[],
  revokeUrl: (url: string) => void = (u) => URL.revokeObjectURL(u),
): Map<number, string> {
  const allowedSet = new Set(allowedSlides);
  const nextMap = new Map<number, string>();

  for (const [index, blobUrl] of currentMap.entries()) {
    if (allowedSet.has(index)) {
      nextMap.set(index, blobUrl);
    } else {
      revokeUrl(blobUrl);
    }
  }

  return nextMap;
}

/**
 * Immediately revokes all Blob URLs in the map and returns an empty Map.
 */
export function revokeAllSlides(
  currentMap: Map<number, string>,
  revokeUrl: (url: string) => void = (u) => URL.revokeObjectURL(u),
): Map<number, string> {
  for (const blobUrl of currentMap.values()) {
    revokeUrl(blobUrl);
  }
  return new Map<number, string>();
}

/**
 * Fetches a slide image bypassing all HTTP/browser caches and converts it to an in-memory Blob URL.
 */
export async function fetchSlideAsBlobUrl(
  signedUrl: string,
  signal?: AbortSignal,
): Promise<string> {
  const response = await fetch(signedUrl, {
    method: "GET",
    cache: "no-store",
    signal,
  });

  if (!response.ok) {
    throw new Error(`Failed to fetch slide (${response.status})`);
  }

  const blob = await response.blob();
  return URL.createObjectURL(blob);
}
