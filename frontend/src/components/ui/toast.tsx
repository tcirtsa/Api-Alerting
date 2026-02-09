'use client';

import * as React from 'react';

export type ToastVariant = 'default' | 'success' | 'error' | 'warning' | 'info';

export type ToastItem = {
  id: string;
  title?: string;
  description?: string;
  variant?: ToastVariant;
  durationMs?: number;
};

type ToastContextValue = {
  toasts: ToastItem[];
  push: (t: Omit<ToastItem, 'id'> & { id?: string }) => string;
  update: (id: string, patch: Omit<Partial<ToastItem>, 'id'>) => void;
  dismiss: (id: string) => void;
  clear: () => void;
};

const ToastContext = React.createContext<ToastContextValue | null>(null);

function randomId() {
  return `${Date.now().toString(36)}_${Math.random().toString(36).slice(2, 9)}`;
}

export function ToastProvider({ children }: { children: React.ReactNode }) {
  const [toasts, setToasts] = React.useState<ToastItem[]>([]);

  const timersRef = React.useRef<Map<string, number>>(new Map());

  const clearTimer = React.useCallback((id: string) => {
    const t = timersRef.current.get(id);
    if (t != null) {
      window.clearTimeout(t);
      timersRef.current.delete(id);
    }
  }, []);

  const scheduleDismiss = React.useCallback(
    (id: string, durationMs: number) => {
      clearTimer(id);
      if (durationMs > 0) {
        const t = window.setTimeout(() => {
          timersRef.current.delete(id);
          setToasts((prev) => prev.filter((x) => x.id !== id));
        }, durationMs);
        timersRef.current.set(id, t);
      }
    },
    [clearTimer]
  );

  const dismiss = React.useCallback((id: string) => {
    clearTimer(id);
    setToasts((prev) => prev.filter((t) => t.id !== id));
  }, [clearTimer]);

  const update = React.useCallback(
    (id: string, patch: Omit<Partial<ToastItem>, 'id'>) => {
      setToasts((prev) => prev.map((t) => (t.id === id ? { ...t, ...patch, id } : t)));
      if (typeof patch.durationMs === 'number') {
        scheduleDismiss(id, patch.durationMs);
      }
    },
    [scheduleDismiss]
  );

  const clear = React.useCallback(() => {
    for (const id of timersRef.current.keys()) {
      clearTimer(id);
    }
    setToasts([]);
  }, [clearTimer]);

  const push = React.useCallback(
    (t: Omit<ToastItem, 'id'> & { id?: string }) => {
      const id = t.id ?? randomId();
      const durationMs = t.durationMs ?? 3200;
      const item: ToastItem = { ...t, id, durationMs };

      setToasts((prev) => [item, ...prev].slice(0, 5));

      scheduleDismiss(id, durationMs);

      return id;
    },
    [scheduleDismiss]
  );

  const value = React.useMemo(() => ({ toasts, push, update, dismiss, clear }), [toasts, push, update, dismiss, clear]);

  return <ToastContext.Provider value={value}>{children}</ToastContext.Provider>;
}

export function useToast() {
  const ctx = React.useContext(ToastContext);
  if (!ctx) {
    throw new Error('useToast must be used within ToastProvider');
  }
  return ctx;
}
