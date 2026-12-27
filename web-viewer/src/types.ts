export interface SessionRecord {
  id: string;
  code: string;
  slide_count: number;
  privacy_mode: boolean;
  status: "active" | "closed";
  expires_at: string;
}

export type ControlAction =
  | { action: "NEXT" }
  | { action: "PREV" }
  | { action: "GOTO"; slide: number }
  | { action: "TERMINATE" };

export type AppScreen = "landing" | "presenting" | "ended";
