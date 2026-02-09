'use client';

import { useEffect, useRef, useState } from 'react';

type FeedbackKind = 'error' | 'success' | 'info' | 'warning';

type Props = {
  kind: FeedbackKind;
  message: string | null;
  onDismiss?: () => void;
  autoDismissMs?: number | null;
};

export default function Feedback({ kind, message, onDismiss, autoDismissMs }: Props) {
  const [dismissed, setDismissed] = useState(false);
  const onDismissRef = useRef<(() => void) | undefined>(onDismiss);

  useEffect(() => {
    onDismissRef.current = onDismiss;
  }, [onDismiss]);

  useEffect(() => {
    setDismissed(false);
  }, [message, kind]);

  const resolvedAutoDismissMs = autoDismissMs ?? (kind === 'success' ? 4000 : null);

  useEffect(() => {
    if (!message || dismissed) return;
    if (resolvedAutoDismissMs == null || resolvedAutoDismissMs <= 0) return;

    const timerId = window.setTimeout(() => {
      if (onDismissRef.current) {
        onDismissRef.current();
      } else {
        setDismissed(true);
      }
    }, resolvedAutoDismissMs);

    return () => window.clearTimeout(timerId);
  }, [message, dismissed, resolvedAutoDismissMs]);

  if (!message || dismissed) return null;

  const className = `banner banner${kind.charAt(0).toUpperCase()}${kind.slice(1)}`;
  const isAlert = kind === 'error' || kind === 'warning';
  const role = isAlert ? 'alert' : 'status';
  const ariaLive = isAlert ? 'assertive' : 'polite';

  return (
    <div className={className} role={role} aria-live={ariaLive} aria-atomic="true">
      <div className="bannerContent">{message}</div>
      {onDismiss ? (
        <button type="button" className="bannerClose" onClick={onDismiss} aria-label="关闭提示">
          ×
        </button>
      ) : null}
    </div>
  );
}
