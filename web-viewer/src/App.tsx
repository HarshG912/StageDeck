import { useCallback, useState } from "react";
import type { AppScreen, SessionRecord } from "./types";
import { LandingScreen } from "./components/LandingScreen";
import { PresentationScreen } from "./components/PresentationScreen";
import { SessionEndedScreen } from "./components/SessionEndedScreen";

export function App() {
  const [screen, setScreen] = useState<AppScreen>("landing");
  const [activeSession, setActiveSession] = useState<SessionRecord | null>(null);

  const handleSessionJoined = useCallback((session: SessionRecord) => {
    setActiveSession(session);
    setScreen("presenting");
  }, []);

  const handleSessionTerminated = useCallback(() => {
    setActiveSession(null);
    setScreen("ended");
  }, []);

  const handleEnterNewCode = useCallback(() => {
    setActiveSession(null);
    setScreen("landing");
  }, []);

  if (screen === "presenting" && activeSession) {
    return (
      <PresentationScreen
        session={activeSession}
        onSessionTerminated={handleSessionTerminated}
      />
    );
  }

  if (screen === "ended") {
    return <SessionEndedScreen onEnterNewCode={handleEnterNewCode} />;
  }

  return <LandingScreen onSessionJoined={handleSessionJoined} />;
}

export default App;
