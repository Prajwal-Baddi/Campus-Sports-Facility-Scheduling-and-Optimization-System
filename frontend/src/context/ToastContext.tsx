import { createContext, useContext, useState } from "react";
import type { ReactNode } from "react";
import { CheckCircle2, X } from "lucide-react";
const ToastContext = createContext<(message: string) => void>(() => {});
export function ToastProvider({ children }: { children: ReactNode }) {
  const [messages, setMessages] = useState<{ id: number; text: string }[]>([]);
  const notify = (text: string) => {
    const id = Date.now() + Math.random();
    setMessages((all) => [...all, { id, text }]);
    setTimeout(
      () => setMessages((all) => all.filter((m) => m.id !== id)),
      6000,
    );
  };
  return (
    <ToastContext.Provider value={notify}>
      {children}
      <div className="toast-stack" role="status" aria-live="polite">
        {messages.map((m) => (
          <div className="toast" key={m.id}>
            <CheckCircle2 size={20} />
            <span>{m.text}</span>
            <button
              className="icon-button"
              aria-label="Dismiss notification"
              onClick={() =>
                setMessages((all) => all.filter((x) => x.id !== m.id))
              }
            >
              <X size={16} />
            </button>
          </div>
        ))}
      </div>
    </ToastContext.Provider>
  );
}
export const useToast = () => useContext(ToastContext);
