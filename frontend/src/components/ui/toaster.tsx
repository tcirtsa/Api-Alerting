'use client';

import * as React from 'react';

import { useToast, type ToastItem, type ToastVariant } from './toast';

function variantClasses(variant: ToastVariant) {
  switch (variant) {
    case 'success':
      return 'border-green-500/30 bg-green-500/10 text-foreground';
    case 'error':
      return 'border-red-500/30 bg-red-500/10 text-foreground';
    case 'warning':
      return 'border-amber-500/30 bg-amber-500/10 text-foreground';
    case 'info':
      return 'border-sky-500/30 bg-sky-500/10 text-foreground';
    default:
      return 'border-border bg-card text-card-foreground';
  }
}

function titleColor(variant: ToastVariant) {
  switch (variant) {
    case 'success':
      return 'text-green-700 dark:text-green-300';
    case 'error':
      return 'text-red-700 dark:text-red-300';
    case 'warning':
      return 'text-amber-700 dark:text-amber-300';
    case 'info':
      return 'text-sky-700 dark:text-sky-300';
    default:
      return 'text-foreground';
  }
}

function ToastCard({ t, onDismiss }: { t: ToastItem; onDismiss: () => void }) {
  const variant: ToastVariant = t.variant ?? 'default';
  return (
    <div
      className={`pointer-events-auto w-[360px] max-w-[calc(100vw-32px)] rounded-lg border px-4 py-3 shadow-lg backdrop-blur ${variantClasses(
        variant
      )}`}
    >
      <div className="flex items-start justify-between gap-3">
        <div className="min-w-0">
          {t.title ? <div className={`text-sm font-semibold ${titleColor(variant)}`}>{t.title}</div> : null}
          {t.description ? <div className="mt-1 text-sm text-muted-foreground whitespace-pre-wrap">{t.description}</div> : null}
        </div>
        <button type="button" className="text-muted-foreground hover:text-foreground" onClick={onDismiss} aria-label="关闭">
          ×
        </button>
      </div>
    </div>
  );
}

export function Toaster() {
  const { toasts, dismiss } = useToast();

  if (!toasts || toasts.length === 0) return null;

  return (
    <div className="pointer-events-none fixed right-4 top-20 z-50 flex flex-col gap-2">
      {toasts.map((t) => (
        <ToastCard key={t.id} t={t} onDismiss={() => dismiss(t.id)} />
      ))}
    </div>
  );
}
