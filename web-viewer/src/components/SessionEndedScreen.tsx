import { CheckCircle2 } from "lucide-react";

interface SessionEndedScreenProps {
  onEnterNewCode: () => void;
}

export function SessionEndedScreen({ onEnterNewCode }: SessionEndedScreenProps) {
  return (
    <main className="min-h-screen w-full bg-black text-zinc-100 flex flex-col items-center justify-center px-6">
      <div className="max-w-md text-center space-y-6">
        <div className="mx-auto h-12 w-12 rounded-2xl bg-zinc-900 border border-zinc-800 flex items-center justify-center">
          <CheckCircle2 className="h-6 w-6 text-emerald-400" />
        </div>

        <p className="text-base sm:text-lg text-zinc-200 font-medium leading-relaxed">
          Session ended. All slide data has been cleared from memory.
        </p>

        <button
          type="button"
          onClick={onEnterNewCode}
          className="inline-flex items-center justify-center rounded-xl bg-zinc-900 hover:bg-zinc-800 border border-zinc-700 px-5 py-2.5 text-sm font-medium text-white transition focus:outline-none focus:ring-2 focus:ring-emerald-500/40"
        >
          Enter New Code
        </button>
      </div>
    </main>
  );
}
